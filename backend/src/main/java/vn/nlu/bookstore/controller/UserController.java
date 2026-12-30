package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.dto.AuthDtos.Message;
import vn.nlu.bookstore.dto.AuthDtos.UserDto;
import vn.nlu.bookstore.dto.AuthUser;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.dto.UserDtos.*;
import vn.nlu.bookstore.service.UserService;

@RestController
@RequestMapping("/api/v1/users/me")
public class UserController {
    private final UserService service;

    public UserController(UserService service) { this.service = service; }

    @GetMapping
    public ApiResponse<UserDto> me(@AuthenticationPrincipal AuthUser me) { return ApiResponse.ok(service.me(me.id())); }

    @PutMapping
    public ApiResponse<UserDto> update(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody UpdateProfileRequest req) {
        return ApiResponse.ok(service.updateProfile(me.id(), req));
    }

    @PutMapping("/password")
    public ApiResponse<Message> changePassword(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody ChangePasswordRequest req) {
        service.changePassword(me.id(), req);
        return ApiResponse.ok(new Message("Đã đổi mật khẩu"));
    }

    @GetMapping("/addresses")
    public ApiResponse<List<AddressDto>> addresses(@AuthenticationPrincipal AuthUser me) { return ApiResponse.ok(service.listAddresses(me.id())); }

    @PostMapping("/addresses") @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AddressDto> addAddress(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody AddressRequest req) {
        return ApiResponse.ok(service.createAddress(me.id(), req));
    }

    @PutMapping("/addresses/{id}")
    public ApiResponse<AddressDto> updateAddress(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody AddressRequest req) {
        return ApiResponse.ok(service.updateAddress(me.id(), id, req));
    }

    @DeleteMapping("/addresses/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) { service.deleteAddress(me.id(), id); }
}
