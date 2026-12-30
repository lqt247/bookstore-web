package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.dto.AuthDtos.*;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.service.AuthService;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService service;

    public AuthController(AuthService service) { this.service = service; }

    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Message> register(@Valid @RequestBody RegisterRequest req) { return ApiResponse.ok(service.register(req)); }

    @PostMapping("/verify")
    public ApiResponse<AuthResult> verify(@Valid @RequestBody VerifyRequest req) { return ApiResponse.ok(service.verifyRegister(req)); }

    @PostMapping("/resend-otp")
    public ApiResponse<Message> resend(@Valid @RequestBody EmailRequest req) { return ApiResponse.ok(service.resendRegisterOtp(req.email())); }

    @PostMapping("/login")
    public ApiResponse<AuthResult> login(@Valid @RequestBody LoginRequest req) { return ApiResponse.ok(service.login(req)); }

    @PostMapping("/forgot-password")
    public ApiResponse<Message> forgot(@Valid @RequestBody EmailRequest req) { return ApiResponse.ok(service.forgotPassword(req.email())); }

    @PostMapping("/reset-password")
    public ApiResponse<Message> reset(@Valid @RequestBody ResetRequest req) { return ApiResponse.ok(service.resetPassword(req)); }
}
