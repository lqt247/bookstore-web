package vn.nlu.bookstore.service;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.entity.Book;
import vn.nlu.bookstore.repository.BookRepository;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.dto.OrderDtos.*;
import vn.nlu.bookstore.service.CartService;
import vn.nlu.bookstore.entity.Address;
import vn.nlu.bookstore.repository.AddressRepository;
import vn.nlu.bookstore.dto.UserDtos.AddressRequest;
import vn.nlu.bookstore.entity.OrderItem;
import vn.nlu.bookstore.entity.Payment;
import vn.nlu.bookstore.entity.ShopOrder;
import vn.nlu.bookstore.enums.OrderStatus;
import vn.nlu.bookstore.enums.PaymentMethod;
import vn.nlu.bookstore.enums.PaymentStatus;
import vn.nlu.bookstore.enums.TxnStatus;
import vn.nlu.bookstore.event.OrderMailEvent;
import vn.nlu.bookstore.repository.PaymentRepository;
import vn.nlu.bookstore.repository.ShopOrderRepository;

@Service
@Transactional
public class OrderService {
    private final ShopOrderRepository orders;
    private final PaymentRepository payments;
    private final BookRepository books;
    private final AddressRepository addresses;
    private final VoucherService vouchers;
    private final CartService cart;
    private final int shippingFee;
    private final org.springframework.context.ApplicationEventPublisher events;

    private final EventService userEvents;

    public OrderService(ShopOrderRepository orders, PaymentRepository payments, BookRepository books, AddressRepository addresses,
                        VoucherService vouchers, CartService cart, @Value("${app.shipping-fee}") int shippingFee,
                        org.springframework.context.ApplicationEventPublisher events, EventService userEvents) {
        this.events = events;
        this.userEvents = userEvents;
        this.orders = orders; this.payments = payments; this.books = books; this.addresses = addresses;
        this.vouchers = vouchers; this.cart = cart; this.shippingFee = shippingFee;
    }

    // ================= Khách hàng =================

    /**
     * Đặt hàng. Toàn bộ chạy trong MỘT transaction: bất kỳ lỗi nào (hết hàng, voucher sai...) đều hoàn tác hết,
     * kể cả những cuốn đã trừ kho trước đó.
     */
    public OrderDto create(Long userId, CreateOrderRequest req) {
        Recipient to = resolveRecipient(userId, req);

        // 1. Gộp các dòng trùng sách. TreeMap sắp theo id để mọi giao dịch khóa kho theo cùng một thứ tự (tránh deadlock).
        Map<Long, Integer> wanted = new TreeMap<>();
        for (CreateOrderRequest.Item it : req.items()) wanted.merge(it.bookId(), it.qty(), Integer::sum);

        ShopOrder order = new ShopOrder();
        order.setCode("TMP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 15));   // tạm, có id rồi mới đặt mã thật
        order.setUserId(userId);
        order.setPaymentMethod(req.paymentMethod());
        order.setReceiverName(to.name);
        order.setPhone(to.phone);
        order.setAddress(to.address);
        order.setNote(req.note());

        // 2. Với từng sách: lấy giá từ DB, trừ kho nguyên tử, chụp lại tên và giá vào dòng đơn hàng.
        int subtotal = 0;
        for (Map.Entry<Long, Integer> e : wanted.entrySet()) {
            Book b = books.findById(e.getKey()).orElseThrow(() ->
                    new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Có sách trong giỏ không còn tồn tại"));
            int qty = e.getValue();
            if (qty > 99) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "QUANTITY_TOO_LARGE", "Mỗi sách tối đa 99 cuốn mỗi đơn");
            }
            if (books.decreaseStock(b.getId(), qty) == 0) {
                throw new ApiException(HttpStatus.CONFLICT, "OUT_OF_STOCK", "Sách \"" + b.getTitle() + "\" không đủ số lượng trong kho");
            }
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setBookId(b.getId());
            item.setTitle(b.getTitle());
            item.setUnitPrice(b.getPrice());
            item.setQuantity(qty);
            item.setLineTotal(b.getPrice() * qty);
            order.getItems().add(item);
            subtotal += item.getLineTotal();
        }

        // 3. Voucher kiểm tra lại ở server.
        int discount = 0;
        if (req.voucher() != null && !req.voucher().isBlank()) {
            discount = vouchers.consume(req.voucher(), subtotal);
            order.setVoucherCode(VoucherService.normalize(req.voucher()));
        }

        order.setSubtotal(subtotal);
        order.setShippingFee(shippingFee);
        order.setDiscount(discount);
        order.setTotal(subtotal + shippingFee - discount);
        order.addHistory(OrderStatus.PENDING, "Đặt hàng thành công", userId);

        orders.saveAndFlush(order);
        notifyStatus(order);
        order.setCode("DH-" + (1000 + order.getId()));

        if (order.getPaymentMethod() == PaymentMethod.COD) {   // đơn VNPay tạo bản ghi thanh toán lúc bắt đầu trả tiền (PaymentService)
            Payment p = new Payment();
            p.setOrderId(order.getId());
            p.setProvider(PaymentMethod.COD);
            p.setTxnRef(order.getCode() + "-" + System.currentTimeMillis());
            p.setAmount(order.getTotal());
            payments.save(p);
        }

        wanted.keySet().forEach(bookId -> userEvents.record(userId, bookId, EventService.PURCHASE));
        cart.removeBooks(userId, wanted.keySet());   // sách đã đặt thì bỏ khỏi giỏ
        return OrderDto.from(order, true, true);
    }

    @Transactional(readOnly = true)
    public List<OrderDto> mine(Long userId) {
        return orders.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream().map(o -> OrderDto.from(o, true, false)).toList();
    }

    @Transactional(readOnly = true)
    public OrderDto mineDetail(Long userId, Long id) {
        // Đơn của người khác cũng báo "không tìm thấy" để không lộ việc đơn đó có tồn tại.
        ShopOrder o = orders.findByIdAndUserId(id, userId).orElseThrow(OrderService::notFound);
        return OrderDto.from(o, true, true);
    }

    public OrderDto cancelMine(Long userId, Long id) {
        ShopOrder o = orders.findByIdAndUserId(id, userId).orElseThrow(OrderService::notFound);
        if (o.getStatus() != OrderStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_CANCELLABLE", "Chỉ hủy được đơn đang chờ xác nhận");
        }
        cancel(o, userId, "Khách hàng hủy đơn");
        return OrderDto.from(o, true, true);
    }

    // ================= Quản trị =================

    @Transactional(readOnly = true)
    public Page<OrderDto> adminSearch(OrderStatus status, String q, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 1) - 1, Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Specification<ShopOrder> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (status != null) ps.add(cb.equal(root.get("status"), status));
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase() + "%";
                ps.add(cb.or(cb.like(cb.lower(root.get("code")), like),
                             cb.like(cb.lower(root.get("receiverName")), like),
                             cb.like(root.get("phone"), like)));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return orders.findAll(spec, pageable).map(o -> OrderDto.from(o, false, false));
    }

    @Transactional(readOnly = true)
    public OrderDto adminGet(Long id) {
        return OrderDto.from(orders.findById(id).orElseThrow(OrderService::notFound), true, true);
    }

    /** Đổi trạng thái theo đúng luồng. Hủy thì cộng lại kho và hoàn lượt voucher. */
    public OrderDto changeStatus(Long adminId, Long id, OrderStatus next, String note) {
        ShopOrder o = orders.findById(id).orElseThrow(OrderService::notFound);
        OrderStatus cur = o.getStatus();
        if (!cur.canMoveTo(next)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION",
                    "Không thể chuyển đơn từ " + cur + " sang " + next);
        }
        if (next == OrderStatus.CANCELLED) {
            cancel(o, adminId, note == null || note.isBlank() ? "Quản trị viên hủy đơn" : note);
            return OrderDto.from(o, true, true);
        }
        // Đơn VNPay chỉ được xác nhận sau khi đã thanh toán (IPN hợp lệ sẽ đặt paymentStatus = PAID).
        if (next == OrderStatus.CONFIRMED && o.getPaymentMethod() == PaymentMethod.VNPAY && o.getPaymentStatus() != PaymentStatus.PAID) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_REQUIRED", "Đơn VNPay chưa thanh toán nên chưa thể xác nhận");
        }
        o.setStatus(next);
        o.addHistory(next, note, adminId);
        notifyStatus(o);
        if (next == OrderStatus.COMPLETED && o.getPaymentMethod() == PaymentMethod.COD) {   // giao xong là thu được tiền mặt
            o.setPaymentStatus(PaymentStatus.PAID);
            payments.findFirstByOrderIdOrderByIdDesc(o.getId()).ifPresent(p -> {
                p.setStatus(TxnStatus.SUCCESS);
                p.setPaidAt(Times.nowUtc());
            });
        }
        return OrderDto.from(o, true, true);
    }

    /** Hủy đơn VNPAY chưa thanh toán sau `minutes` phút để trả lại tồn kho và lượt voucher. Trả về số đơn đã hủy. */
    public int cancelAbandonedOnlineOrders(int minutes) {
        var cutoff = vn.nlu.bookstore.util.Times.nowUtc().minusMinutes(minutes);
        var stale = orders.findByPaymentMethodAndPaymentStatusAndStatusAndCreatedAtBefore(
                PaymentMethod.VNPAY, PaymentStatus.UNPAID, OrderStatus.PENDING, cutoff);
        stale.forEach(o -> cancel(o, null, "Hệ thống tự hủy: quá " + minutes + " phút chưa thanh toán"));
        return stale.size();
    }

    // ================= nội bộ =================

    private void cancel(ShopOrder o, Long actorId, String note) {
        for (OrderItem i : o.getItems()) books.increaseStock(i.getBookId(), i.getQuantity());
        vouchers.release(o.getVoucherCode());
        o.setStatus(OrderStatus.CANCELLED);
        if (o.getPaymentStatus() == PaymentStatus.PAID) o.setPaymentStatus(PaymentStatus.REFUNDED);
        o.addHistory(OrderStatus.CANCELLED, note, actorId);
        notifyStatus(o);
    }

    private void notifyStatus(ShopOrder o) {
        events.publishEvent(new OrderMailEvent(o.getUserId(), o.getCode(), o.getStatus(), o.getTotal()));
    }

    private record Recipient(String name, String phone, String address) {}

    private Recipient resolveRecipient(Long userId, CreateOrderRequest req) {
        if (req.addressId() != null) {
            Address a = addresses.findByIdAndUserId(req.addressId(), userId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "Không tìm thấy địa chỉ"));
            return new Recipient(a.getReceiverName(), a.getPhone(), a.oneLine());
        }
        AddressRequest a = req.address();
        if (a == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ADDRESS_REQUIRED", "Vui lòng chọn hoặc nhập địa chỉ giao hàng");
        }
        return new Recipient(a.receiverName().trim(), a.phone(), Address.join(a.line1(), a.ward(), a.district(), a.city()));
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Không tìm thấy đơn hàng");
    }
}
