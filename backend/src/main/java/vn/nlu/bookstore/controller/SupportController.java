package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.dto.AuthUser;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.util.Times;

/** Liên hệ hỗ trợ: khách gửi (công khai), admin xem và đánh dấu đã xử lý. */
@RestController
@RequestMapping("/api/v1")
public class SupportController {
    public record ContactRequest(
            @NotBlank(message = "Vui lòng nhập họ tên") @Size(max = 100) String name,
            @NotBlank(message = "Vui lòng nhập email") @Email(message = "Email chưa hợp lệ") @Size(max = 255) String email,
            @NotBlank(message = "Vui lòng nhập chủ đề") @Size(max = 150) String subject,
            @NotBlank(message = "Vui lòng nhập nội dung") @Size(max = 4000) String message) {}

    public record ContactDto(Long id, String name, String email, String subject, String message, String status, OffsetDateTime createdAt) {}

    public record StatusBody(@NotBlank String status) {}

    private final JdbcClient jdbc;

    public SupportController(JdbcClient jdbc) { this.jdbc = jdbc; }

    /** Công khai. Nếu người gửi đã đăng nhập thì lưu kèm user_id (không bắt buộc). */
    @PostMapping("/contact")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Map<String, Object>> send(@Valid @RequestBody ContactRequest r, @AuthenticationPrincipal AuthUser me) {
        jdbc.sql("insert into contact_messages (user_id, name, email, subject, message, created_at) values (:u, :n, :e, :s, :m, :t)")
                .param("u", me == null ? null : me.id()).param("n", r.name().trim()).param("e", r.email().trim())
                .param("s", r.subject().trim()).param("m", r.message().trim()).param("t", Times.nowUtc()).update();
        return ApiResponse.ok(Map.of("received", true));
    }

    /** GET /admin/contact?status=NEW */
    @GetMapping("/admin/contact")
    public ApiResponse<List<ContactDto>> list(@RequestParam(required = false) String status) {
        boolean filter = status != null && !status.isBlank();
        var q = jdbc.sql("select id, name, email, subject, message, status, created_at from contact_messages"
                + (filter ? " where status = :st" : "") + " order by created_at desc, id desc limit 100");
        if (filter) q = q.param("st", status.trim().toUpperCase());
        return ApiResponse.ok(q.query((rs, i) -> new ContactDto(rs.getLong("id"), rs.getString("name"), rs.getString("email"),
                rs.getString("subject"), rs.getString("message"), rs.getString("status"),
                Times.utc(rs.getTimestamp("created_at").toLocalDateTime()))).list());
    }

    @PatchMapping("/admin/contact/{id}/status")
    public ApiResponse<Map<String, Object>> setStatus(@PathVariable Long id, @Valid @RequestBody StatusBody b) {
        String st = b.status().trim().toUpperCase();
        if (!st.equals("NEW") && !st.equals("DONE")) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Trạng thái chỉ là NEW hoặc DONE");
        int n = jdbc.sql("update contact_messages set status = :s where id = :id").param("s", st).param("id", id).update();
        if (n == 0) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy tin nhắn");
        return ApiResponse.ok(Map.of("id", id, "status", st));
    }
}
