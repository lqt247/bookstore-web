package vn.nlu.bookstore.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.dto.AuthUser;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.service.PaymentService;

@RestController
@RequestMapping("/api/v1")
public class PaymentController {
    public record PayLink(String paymentUrl) {}

    private final PaymentService service;
    private final String frontendUrl;

    public PaymentController(PaymentService service, @Value("${app.frontend-url}") String frontendUrl) {
        this.service = service;
        this.frontendUrl = frontendUrl;
    }

    /** Thanh toán lại một đơn VNPay chưa trả tiền (khách đóng trang giữa chừng). */
    @PostMapping("/orders/{id}/pay")
    public ApiResponse<PayLink> pay(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, HttpServletRequest req) {
        return ApiResponse.ok(new PayLink(service.startAttempt(me.id(), id, clientIp(req))));
    }

    /** VNPay chuyển trình duyệt khách về đây sau khi thanh toán. Xử lý xong thì chuyển tiếp về trang đơn hàng của frontend. */
    @GetMapping("/payments/vnpay/return")
    public ResponseEntity<Void> back(HttpServletRequest req) {
        PaymentService.Outcome r = service.handleResult(flatten(req));
        String url = frontendUrl + "/don-hang?payment=" + (r.paid() ? "success" : "failed")
                + (r.orderCode() == null ? "" : "&order=" + r.orderCode());
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
    }

    /** VNPay gọi máy chủ-tới-máy chủ để báo kết quả (cần địa chỉ công khai, chạy local thì dựa vào /return). */
    @GetMapping("/payments/vnpay/ipn")
    public Map<String, String> ipn(HttpServletRequest req) {
        String code = service.handleResult(flatten(req)).rspCode();
        return Map.of("RspCode", code, "Message", switch (code) {
            case "00" -> "Confirm Success";
            case "01" -> "Order not found";
            case "02" -> "Order already confirmed";
            case "04" -> "Invalid amount";
            case "97" -> "Invalid signature";
            default -> "Unknown error";
        });
    }

    private static Map<String, String> flatten(HttpServletRequest req) {
        Map<String, String> m = new LinkedHashMap<>();
        req.getParameterMap().forEach((k, v) -> { if (v.length > 0 && k.startsWith("vnp_")) m.put(k, v[0]); });   // chỉ tham số của VNPay mới nằm trong chữ ký
        return m;
    }

    private static String clientIp(HttpServletRequest req) {
        String fwd = req.getHeader("X-Forwarded-For");
        return fwd != null && !fwd.isBlank() ? fwd.split(",")[0].trim() : req.getRemoteAddr();
    }
}
