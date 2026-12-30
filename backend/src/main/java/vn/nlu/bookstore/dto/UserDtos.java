package vn.nlu.bookstore.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import vn.nlu.bookstore.entity.Address;

public final class UserDtos {
    private UserDtos() {}

    public record UpdateProfileRequest(
            @NotBlank(message = "Vui lòng nhập họ tên") @Size(max = 100) String name,
            @Pattern(regexp = "^(0|\\+84)\\d{9}$", message = "Số điện thoại chưa hợp lệ") String phone) {}

    public record ChangePasswordRequest(
            @NotBlank String oldPassword,
            @NotBlank @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự")
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "Mật khẩu cần có cả chữ và số") String newPassword) {}

    public record AddressRequest(
            @NotBlank(message = "Vui lòng nhập tên người nhận") @Size(max = 100) String receiverName,
            @NotBlank(message = "Vui lòng nhập số điện thoại")
            @Pattern(regexp = "^(0|\\+84)\\d{9}$", message = "Số điện thoại chưa hợp lệ") String phone,
            @NotBlank(message = "Vui lòng nhập địa chỉ") @Size(max = 255) String line1,
            @Size(max = 100) String ward,
            @Size(max = 100) String district,
            @NotBlank(message = "Vui lòng nhập tỉnh/thành phố") @Size(max = 100) String city,
            Boolean isDefault) {}

    public record AddressDto(Long id, String receiverName, String phone, String line1, String ward, String district,
                             String city, @com.fasterxml.jackson.annotation.JsonProperty("isDefault") boolean isDefault) {
        public static AddressDto from(Address a) {
            return new AddressDto(a.getId(), a.getReceiverName(), a.getPhone(), a.getLine1(), a.getWard(),
                    a.getDistrict(), a.getCity(), a.isDefaultAddress());
        }
    }
}
