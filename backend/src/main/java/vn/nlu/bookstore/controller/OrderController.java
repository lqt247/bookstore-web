package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.dto.AuthUser;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.dto.OrderDtos.*;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import vn.nlu.bookstore.enums.OrderStatus;
import vn.nlu.bookstore.enums.PaymentMethod;
import vn.nlu.bookstore.service.OrderService;
import vn.nlu.bookstore.service.VoucherService;

@RestController
@RequestMapping("/api/v1")
public class OrderController {
    private final OrderService orders;
    private final VoucherService vouchers;
    private final PaymentService payments;

    public OrderController(OrderService orders, VoucherService vouchers, PaymentService payments) {
        this.orders = orders; this.vouchers = vouchers; this.payments = payments;
    }

    // ---- khách hàng ----

    @PostMapping("/orders") @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OrderDto> create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CreateOrderRequest req,
                                        HttpServletRequest http) {
        boolean vnpay = req.paymentMethod() == PaymentMethod.VNPAY;
        if (vnpay && !payments.configured()) {   // báo sớm, đừng tạo đơn rồi mới phát hiện thiếu cấu hình
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "VNPAY_NOT_CONFIGURED", "Chưa cấu hình cổng thanh toán VNPay");
        }
        OrderDto created = orders.create(me.id(), req);
        if (!vnpay) return ApiResponse.ok(created);
        String fwd = http.getHeader("X-Forwarded-For");
        String ip = fwd != null && !fwd.isBlank() ? fwd.split(",")[0].trim() : http.getRemoteAddr();
        return ApiResponse.ok(created.withPaymentUrl(payments.startAttempt(me.id(), created.id(), ip)));   // frontend chuyển khách sang link này
    }

    @GetMapping("/orders/me")
    public ApiResponse<List<OrderDto>> mine(@AuthenticationPrincipal AuthUser me) { return ApiResponse.ok(orders.mine(me.id())); }

    @GetMapping("/orders/{id}")
    public ApiResponse<OrderDto> detail(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(orders.mineDetail(me.id(), id));
    }

    @PostMapping("/orders/{id}/cancel")
    public ApiResponse<OrderDto> cancel(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ApiResponse.ok(orders.cancelMine(me.id(), id));
    }

    /** Nút "Áp dụng" voucher ở giỏ hàng: báo số tiền giảm, chưa tiêu lượt dùng. */
    @PostMapping("/vouchers/validate")
    public ApiResponse<VoucherCheckResult> validate(@Valid @RequestBody VoucherCheckRequest req) {
        int discount = vouchers.preview(req.code(), req.subtotal());
        return ApiResponse.ok(new VoucherCheckResult(VoucherService.normalize(req.code()), vouchers.get(req.code()).getDescription(), discount));
    }

    // ---- quản trị ----

    @GetMapping("/admin/orders")
    public ApiResponse<List<OrderDto>> adminList(@RequestParam(required = false) OrderStatus status,
                                                 @RequestParam(required = false) String q,
                                                 @RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        Page<OrderDto> r = orders.adminSearch(status, q, page, size);
        return ApiResponse.ok(r.getContent(), new ApiResponse.Meta(Math.max(page, 1), r.getSize(), r.getTotalElements()));
    }

    @GetMapping("/admin/orders/{id}")
    public ApiResponse<OrderDto> adminDetail(@PathVariable Long id) { return ApiResponse.ok(orders.adminGet(id)); }

    @PatchMapping("/admin/orders/{id}/status")
    public ApiResponse<OrderDto> changeStatus(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                              @Valid @RequestBody StatusRequest req) {
        return ApiResponse.ok(orders.changeStatus(me.id(), id, req.status(), req.note()));
    }
}
