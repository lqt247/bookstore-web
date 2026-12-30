package vn.nlu.bookstore.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import vn.nlu.bookstore.entity.User;
import vn.nlu.bookstore.enums.Role;

/** Gom các DTO của đăng ký/đăng nhập vào một file cho gọn. */
public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank(message = "Vui lòng nhập họ tên") @Size(max = 100) String name,
            @NotBlank(message = "Vui lòng nhập email") @Email(message = "Email chưa hợp lệ") String email,
            @Pattern(regexp = "^(0|\\+84)\\d{9}$", message = "Số điện thoại chưa hợp lệ") String phone,
            @NotBlank(message = "Vui lòng nhập mật khẩu")
            @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự")
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "Mật khẩu cần có cả chữ và số") String password) {}

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}

    public record VerifyRequest(@NotBlank @Email String email,
                                @NotBlank @Pattern(regexp = "^\\d{6}$", message = "Mã gồm 6 chữ số") String code) {}

    public record EmailRequest(@NotBlank @Email String email) {}

    public record ResetRequest(@NotBlank @Email String email,
                               @NotBlank @Pattern(regexp = "^\\d{6}$", message = "Mã gồm 6 chữ số") String code,
                               @NotBlank @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự")
                               @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "Mật khẩu cần có cả chữ và số") String newPassword) {}

    public record UserDto(Long id, String name, String email, String phone, Role role) {
        public static UserDto from(User u) {
            return new UserDto(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole());
        }
    }

    public record AuthResult(String token, UserDto user) {}

    public record Message(String message) {}
}
