package vn.nlu.bookstore.controller;

import java.time.Instant;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.nlu.bookstore.dto.ApiResponse;

/** Endpoint thử nghiệm để biết backend đang chạy. Xóa hoặc giữ làm health check đều được. */
@RestController
@RequestMapping("/api/v1")
public class PingController {

    @GetMapping("/ping")
    public ApiResponse<Map<String, Object>> ping() {
        return ApiResponse.ok(Map.of("status", "ok", "time", Instant.now().toString()));
    }
}
