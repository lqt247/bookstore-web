package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.service.AdminService.*;
import vn.nlu.bookstore.dto.AuthUser;
import vn.nlu.bookstore.enums.UserStatus;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.service.AdminService;

/** Chỉ ROLE_ADMIN vào được (SecurityConfig khóa toàn bộ /api/v1/admin/**). */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    public record StatusBody(@NotNull UserStatus status) {}

    private final AdminService service;

    public AdminController(AdminService service) { this.service = service; }

    @GetMapping("/stats")
    public ApiResponse<Stats> stats() { return ApiResponse.ok(service.stats()); }

    @GetMapping("/users")
    public ApiResponse<List<UserRow>> users(@RequestParam(required = false) String q, @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        Page<UserRow> r = service.listUsers(q, page, size);
        return ApiResponse.ok(r.getContent(), new ApiResponse.Meta(Math.max(page, 1), r.getSize(), r.getTotalElements()));
    }

    @PatchMapping("/users/{id}/status")
    public ApiResponse<UserRow> setStatus(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody StatusBody body) {
        return ApiResponse.ok(service.setStatus(me.id(), id, body.status()));
    }
}
