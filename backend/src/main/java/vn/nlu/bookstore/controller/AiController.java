package vn.nlu.bookstore.controller;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.nlu.bookstore.dto.AuthUser;
import vn.nlu.bookstore.dto.BookDto;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.client.AiClient;
import vn.nlu.bookstore.service.AiCatalogService;

@RestController
@RequestMapping("/api/v1")
public class AiController {
    private final AiCatalogService service;
    private final AiClient client;

    public AiController(AiCatalogService service, AiClient client) { this.service = service; this.client = client; }

    /** Công khai (GET /books/** đã permitAll). GET /api/v1/books/semantic?q=cach+dau+tu&limit=10 */
    @GetMapping("/books/semantic")
    public ApiResponse<List<BookDto>> semantic(@RequestParam String q, @RequestParam(defaultValue = "10") int limit) {
        if (q.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Vui lòng nhập nội dung cần tìm");
        return ApiResponse.ok(service.semanticSearch(q.trim(), limit));
    }

    /** Cần đăng nhập. GET /api/v1/me/recommendations?limit=8 */
    @GetMapping("/me/recommendations")
    public ApiResponse<List<BookDto>> recommendations(@AuthenticationPrincipal AuthUser me, @RequestParam(defaultValue = "8") int limit) {
        return ApiResponse.ok(service.recommendFor(me.id(), limit));
    }

    /** Chỉ ADMIN (đường dẫn /admin/** đã khóa). GET /api/v1/admin/forecast?days=14 */
    @GetMapping("/admin/forecast")
    public ApiResponse<Map<String, Object>> forecast(@RequestParam(defaultValue = "14") int days) {
        return ApiResponse.ok(service.forecast(days).orElseThrow(() ->
                new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FORECAST_UNAVAILABLE",
                        "Chưa dự báo được: cần dịch vụ AI đang chạy và ít nhất 7 ngày có đơn hoàn thành")));
    }

    /** Chỉ ADMIN. GET /api/v1/admin/ai/customers : phân khúc khách hàng (K-Means trên RFM) kèm gợi ý hành động. */
    @GetMapping("/admin/ai/customers")
    public ApiResponse<Map<String, Object>> customers() {
        return ApiResponse.ok(service.customerSegments().orElseThrow(() ->
                new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SEGMENT_UNAVAILABLE", "Chưa phân khúc được: cần dịch vụ AI đang chạy")));
    }

    /** Chỉ ADMIN. GET /api/v1/admin/ai/status: dịch vụ AI có đang chạy không, mô hình nào đang dùng. */
    @GetMapping("/admin/ai/status")
    public ApiResponse<Map<String, Object>> status() {
        return ApiResponse.ok(client.status());
    }
}
