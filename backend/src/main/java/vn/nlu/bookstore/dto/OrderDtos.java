package vn.nlu.bookstore.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.List;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.dto.UserDtos.AddressRequest;
import vn.nlu.bookstore.entity.ShopOrder;
import vn.nlu.bookstore.entity.Voucher;
import vn.nlu.bookstore.enums.DiscountType;
import vn.nlu.bookstore.enums.OrderStatus;
import vn.nlu.bookstore.enums.PaymentMethod;
import vn.nlu.bookstore.enums.PaymentStatus;

public final class OrderDtos {
    private OrderDtos() {}

    /** Server tự tính giá, giảm giá, phí ship từ DB. Không nhận bất kỳ số tiền nào từ trình duyệt. */
    public record CreateOrderRequest(
            @NotEmpty(message = "Giỏ hàng trống") @Valid List<Item> items,
            @Size(max = 30) String voucher,
            @NotNull(message = "Vui lòng chọn phương thức thanh toán") PaymentMethod paymentMethod,
            Long addressId,                 // chọn từ sổ địa chỉ, hoặc
            @Valid AddressRequest address,  // nhập địa chỉ mới ngay lúc đặt (một trong hai)
            @Size(max = 500) String note) {
        public record Item(@NotNull Long bookId, @Min(1) @Max(99) int qty) {}
    }

    public record StatusRequest(@NotNull OrderStatus status, @Size(max = 255) String note) {}

    public record ItemDto(Long bookId, String title, int unitPrice, int quantity, int lineTotal) {}

    public record HistoryDto(OrderStatus status, String note, OffsetDateTime createdAt) {}

    public record OrderDto(Long id, String code, OrderStatus status, PaymentMethod paymentMethod, PaymentStatus paymentStatus,
                           int subtotal, int shippingFee, int discount, int total, String voucherCode,
                           String receiverName, String phone, String address, String note, OffsetDateTime createdAt,
                           List<ItemDto> items, List<HistoryDto> history, String paymentUrl) {

        public OrderDto withPaymentUrl(String url) {
            return new OrderDto(id, code, status, paymentMethod, paymentStatus, subtotal, shippingFee, discount, total, voucherCode,
                    receiverName, phone, address, note, createdAt, items, history, url);
        }


        /** withItems/withHistory = false thì để null (JSON sẽ bỏ qua), dùng cho danh sách của admin cho nhẹ. */
        public static OrderDto from(ShopOrder o, boolean withItems, boolean withHistory) {
            return new OrderDto(o.getId(), o.getCode(), o.getStatus(), o.getPaymentMethod(), o.getPaymentStatus(),
                    o.getSubtotal(), o.getShippingFee(), o.getDiscount(), o.getTotal(), o.getVoucherCode(),
                    o.getReceiverName(), o.getPhone(), o.getAddress(), o.getNote(), Times.utc(o.getCreatedAt()),
                    withItems ? o.getItems().stream().map(i -> new ItemDto(i.getBookId(), i.getTitle(), i.getUnitPrice(), i.getQuantity(), i.getLineTotal())).toList() : null,
                    withHistory ? o.getHistory().stream().map(h -> new HistoryDto(h.getStatus(), h.getNote(), Times.utc(h.getCreatedAt()))).toList() : null,
                    null);   // paymentUrl chỉ có khi vừa tạo đơn VNPay
        }
    }

    // ---------- voucher ----------

    public record VoucherCheckRequest(@NotBlank String code, @Min(0) int subtotal) {}

    public record VoucherCheckResult(String code, String description, int discount) {}

    public record VoucherRequest(
            @NotBlank @Size(max = 30) String code,
            @Size(max = 255) String description,
            @NotNull DiscountType discountType,
            @Min(1) int discountValue,
            @Min(0) int minOrder,
            @Min(1) Integer maxDiscount,
            @Min(1) Integer usageLimit,
            OffsetDateTime startsAt,
            OffsetDateTime expiresAt,
            Boolean active) {}

    public record VoucherDto(Long id, String code, String description, DiscountType discountType, int discountValue,
                             int minOrder, Integer maxDiscount, Integer usageLimit, int usedCount,
                             OffsetDateTime startsAt, OffsetDateTime expiresAt, boolean active) {
        public static VoucherDto from(Voucher v) {
            return new VoucherDto(v.getId(), v.getCode(), v.getDescription(), v.getDiscountType(), v.getDiscountValue(),
                    v.getMinOrder(), v.getMaxDiscount(), v.getUsageLimit(), v.getUsedCount(),
                    Times.utc(v.getStartsAt()), Times.utc(v.getExpiresAt()), v.isActive());
        }
    }
}
