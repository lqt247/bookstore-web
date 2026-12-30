package vn.nlu.bookstore.service;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.entity.Payment;
import vn.nlu.bookstore.entity.ShopOrder;
import vn.nlu.bookstore.enums.OrderStatus;
import vn.nlu.bookstore.enums.PaymentMethod;
import vn.nlu.bookstore.enums.PaymentStatus;
import vn.nlu.bookstore.enums.TxnStatus;
import vn.nlu.bookstore.repository.PaymentRepository;
import vn.nlu.bookstore.repository.ShopOrderRepository;
import vn.nlu.bookstore.util.VnpayUtil;

/** Thanh toán VNPay (môi trường sandbox). Đăng ký tài khoản thử tại sandbox.vnpayment.vn để lấy TmnCode và HashSecret. */
@Service
@Transactional
public class PaymentService {
    private static final DateTimeFormatter VNP_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    /** rspCode theo quy ước phản hồi IPN của VNPay; paid = giao dịch thành công thật sự. */
    public record Outcome(String rspCode, boolean paid, String orderCode) {}

    private final ShopOrderRepository orders;
    private final PaymentRepository payments;
    private final String tmnCode, hashSecret, payUrl, returnUrl;

    public PaymentService(ShopOrderRepository orders, PaymentRepository payments,
                          @Value("${app.vnpay.tmn-code}") String tmnCode, @Value("${app.vnpay.hash-secret}") String hashSecret,
                          @Value("${app.vnpay.pay-url}") String payUrl, @Value("${app.vnpay.return-url}") String returnUrl) {
        this.orders = orders; this.payments = payments;
        this.tmnCode = tmnCode; this.hashSecret = hashSecret; this.payUrl = payUrl; this.returnUrl = returnUrl;
    }

    public boolean configured() { return !tmnCode.isBlank() && !hashSecret.isBlank(); }

    /** Tạo một lượt thanh toán mới cho đơn và trả link VNPay. Mỗi lượt có mã giao dịch riêng vì VNPay không cho dùng lại mã. */
    public String startAttempt(Long userId, Long orderId, String clientIp) {
        if (!configured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "VNPAY_NOT_CONFIGURED", "Chưa cấu hình cổng thanh toán VNPay");
        }
        ShopOrder o = orders.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Không tìm thấy đơn hàng"));
        if (o.getPaymentMethod() != PaymentMethod.VNPAY || o.getPaymentStatus() != PaymentStatus.UNPAID || o.getStatus() != OrderStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_PAYABLE", "Đơn này không cần hoặc không thể thanh toán lúc này");
        }
        payments.findFirstByOrderIdOrderByIdDesc(o.getId()).ifPresent(old -> {
            if (old.getStatus() == TxnStatus.PENDING) old.setStatus(TxnStatus.FAILED);   // lượt cũ bỏ dở
        });
        Payment p = new Payment();
        p.setOrderId(o.getId());
        p.setProvider(PaymentMethod.VNPAY);
        p.setTxnRef(o.getCode() + "-" + System.currentTimeMillis());
        p.setAmount(o.getTotal());
        payments.save(p);

        Map<String, String> q = new HashMap<>();
        q.put("vnp_Version", "2.1.0");
        q.put("vnp_Command", "pay");
        q.put("vnp_TmnCode", tmnCode);
        q.put("vnp_Amount", String.valueOf((long) o.getTotal() * 100));   // VNPay tính theo đơn vị nhỏ nhất: nhân 100
        q.put("vnp_CurrCode", "VND");
        q.put("vnp_TxnRef", p.getTxnRef());
        q.put("vnp_OrderInfo", "Thanh toan don hang " + o.getCode());      // không dấu vì chữ ký mã hóa ASCII
        q.put("vnp_OrderType", "other");
        q.put("vnp_Locale", "vn");
        q.put("vnp_ReturnUrl", returnUrl);
        q.put("vnp_IpAddr", clientIp == null || clientIp.isBlank() ? "127.0.0.1" : clientIp);
        ZonedDateTime now = ZonedDateTime.now(VN);
        q.put("vnp_CreateDate", now.format(VNP_TIME));
        q.put("vnp_ExpireDate", now.plusMinutes(15).format(VNP_TIME));
        return VnpayUtil.paymentUrl(payUrl, hashSecret, q);
    }

    /**
     * Xử lý kết quả VNPay gửi về (cả IPN lẫn trang return). Có chữ ký hợp lệ mới tin, đối chiếu số tiền với DB,
     * chạy lại nhiều lần vẫn an toàn (không cộng tiền hai lần).
     */
    public Outcome handleResult(Map<String, String> params) {
        if (!configured() || !VnpayUtil.verify(params, hashSecret)) return new Outcome("97", false, null);   // sai chữ ký
        Payment p = payments.findByTxnRef(String.valueOf(params.get("vnp_TxnRef"))).orElse(null);
        ShopOrder o = p == null ? null : orders.findById(p.getOrderId()).orElse(null);
        if (p == null || o == null) return new Outcome("01", false, null);                                    // không thấy đơn
        long amount;
        try { amount = Long.parseLong(params.get("vnp_Amount")); } catch (NumberFormatException e) { return new Outcome("04", false, o.getCode()); }
        if (amount != (long) p.getAmount() * 100) return new Outcome("04", false, o.getCode());               // sai số tiền
        boolean ok = "00".equals(params.get("vnp_ResponseCode")) && "00".equals(params.get("vnp_TransactionStatus"));
        if (p.getStatus() == TxnStatus.SUCCESS) return new Outcome("02", true, o.getCode());                  // đã xác nhận trước đó

        p.setRawResponse(VnpayUtil.buildQuery(params));
        p.setProviderTxnNo(params.get("vnp_TransactionNo"));
        if (ok) {
            p.setStatus(TxnStatus.SUCCESS);
            p.setPaidAt(Times.nowUtc());
            o.setPaymentStatus(PaymentStatus.PAID);
            o.addHistory(o.getStatus(), o.getStatus() == OrderStatus.CANCELLED
                    ? "Nhận thanh toán VNPay cho đơn đã hủy, cần hoàn tiền thủ công" : "Thanh toán VNPay thành công", null);
        } else {
            p.setStatus(TxnStatus.FAILED);
        }
        return new Outcome("00", ok, o.getCode());
    }
}
