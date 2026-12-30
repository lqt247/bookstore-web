package vn.nlu.bookstore.dto;

import vn.nlu.bookstore.enums.Role;

/** Người đang đăng nhập, lấy từ JWT. Trong controller dùng: @AuthenticationPrincipal AuthUser me. */
public record AuthUser(Long id, String email, Role role) {}
