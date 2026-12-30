package vn.nlu.bookstore.service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.dto.AuthDtos.*;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.entity.OtpCode;
import vn.nlu.bookstore.entity.User;
import vn.nlu.bookstore.enums.OtpPurpose;
import vn.nlu.bookstore.enums.UserStatus;
import vn.nlu.bookstore.repository.OtpRepository;
import vn.nlu.bookstore.repository.UserRepository;
import vn.nlu.bookstore.security.JwtService;

@Service
public class AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final OtpRepository otps;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final OtpSender sender;
    private final long otpTtlMinutes;
    private final int maxAttempts;
    private final long resendSeconds;

    public AuthService(UserRepository users, OtpRepository otps, PasswordEncoder encoder, JwtService jwt, OtpSender sender,
                       @Value("${app.otp.ttl-minutes}") long otpTtlMinutes,
                       @Value("${app.otp.max-attempts}") int maxAttempts,
                       @Value("${app.otp.resend-seconds}") long resendSeconds) {
        this.users = users; this.otps = otps; this.encoder = encoder; this.jwt = jwt; this.sender = sender;
        this.otpTtlMinutes = otpTtlMinutes; this.maxAttempts = maxAttempts; this.resendSeconds = resendSeconds;
    }

    public static String normalize(String email) { return email.trim().toLowerCase(); }

    /** Đăng ký: tạo tài khoản CHƯA xác minh và gửi OTP. Email đã xác minh rồi thì báo trùng. */
    @Transactional
    public Message register(RegisterRequest req) {
        String email = normalize(req.email());
        User user = users.findByEmail(email).orElse(null);
        if (user != null && user.isEmailVerified()) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Email này đã được dùng");
        }
        if (user == null) user = new User();   // đăng ký dở dang (chưa nhập OTP) thì cho đăng ký lại, ghi đè thông tin
        user.setEmail(email);
        user.setFullName(req.name().trim());
        user.setPhone(req.phone());
        user.setPasswordHash(encoder.encode(req.password()));
        users.save(user);
        issueOtp(email, OtpPurpose.REGISTER);
        return new Message("Đã gửi mã xác minh tới " + email);
    }

    /** Nhập OTP đăng ký: xác minh email rồi đăng nhập luôn. */
    @Transactional(noRollbackFor = ApiException.class)   // giữ lại số lần nhập sai dù ném lỗi
    public AuthResult verifyRegister(VerifyRequest req) {
        String email = normalize(req.email());
        consumeOtp(email, OtpPurpose.REGISTER, req.code());
        User user = users.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản"));
        user.setEmailVerified(true);
        return new AuthResult(jwt.create(user), UserDto.from(user));
    }

    @Transactional
    public Message resendRegisterOtp(String rawEmail) {
        String email = normalize(rawEmail);
        User user = users.findByEmail(email).orElse(null);
        if (user == null || user.isEmailVerified()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NOTHING_TO_VERIFY", "Email này không cần xác minh");
        }
        issueOtp(email, OtpPurpose.REGISTER);
        return new Message("Đã gửi lại mã xác minh");
    }

    @Transactional(readOnly = true)
    public AuthResult login(LoginRequest req) {
        User user = users.findByEmail(normalize(req.email())).orElse(null);
        // Sai email hay sai mật khẩu đều báo chung một câu để người lạ không dò được email nào đã đăng ký.
        if (user == null || !encoder.matches(req.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email hoặc mật khẩu chưa đúng");
        }
        if (!user.isEmailVerified()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", "Tài khoản chưa xác minh email");
        }
        if (user.getStatus() == UserStatus.LOCKED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED", "Tài khoản đã bị khóa");
        }
        return new AuthResult(jwt.create(user), UserDto.from(user));
    }

    /** Quên mật khẩu: luôn trả cùng một câu, dù email có tồn tại hay không. */
    @Transactional
    public Message forgotPassword(String rawEmail) {
        String email = normalize(rawEmail);
        users.findByEmail(email).filter(User::isEmailVerified).ifPresent(u -> issueOtp(email, OtpPurpose.RESET_PASSWORD));
        return new Message("Nếu email đã đăng ký, mã xác minh đã được gửi");
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Message resetPassword(ResetRequest req) {
        String email = normalize(req.email());
        consumeOtp(email, OtpPurpose.RESET_PASSWORD, req.code());
        User user = users.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản"));
        user.setPasswordHash(encoder.encode(req.newPassword()));
        return new Message("Đã đổi mật khẩu, hãy đăng nhập lại");
    }

    // ---------- OTP ----------

    private void issueOtp(String email, OtpPurpose purpose) {
        otps.findFirstByEmailAndPurposeOrderByIdDesc(email, purpose).ifPresent(last -> {
            if (Duration.between(last.getCreatedAt(), Times.nowUtc()).getSeconds() < resendSeconds) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "OTP_TOO_SOON",
                        "Vui lòng đợi " + resendSeconds + " giây rồi gửi lại mã");
            }
        });
        otps.invalidateOld(email, purpose);
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        OtpCode otp = new OtpCode();
        otp.setEmail(email);
        otp.setPurpose(purpose);
        otp.setCodeHash(encoder.encode(code));   // chỉ lưu bản băm, không lưu mã gốc
        otp.setExpiresAt(Times.nowUtc().plusMinutes(otpTtlMinutes));
        otps.save(otp);
        sender.send(email, code, purpose);
    }

    private void consumeOtp(String email, OtpPurpose purpose, String code) {
        OtpCode otp = otps.findFirstByEmailAndPurposeAndConsumedFalseOrderByIdDesc(email, purpose)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "OTP_INVALID", "Mã chưa đúng hoặc đã hết hạn"));
        LocalDateTime now = Times.nowUtc();
        if (otp.getExpiresAt().isBefore(now)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_EXPIRED", "Mã đã hết hạn, vui lòng gửi lại mã");
        }
        if (otp.getAttempts() >= maxAttempts) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "OTP_LOCKED", "Nhập sai quá nhiều lần, vui lòng gửi lại mã");
        }
        if (!encoder.matches(code, otp.getCodeHash())) {
            otp.setAttempts(otp.getAttempts() + 1);
            throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_INVALID", "Mã chưa đúng, thử lại hoặc gửi lại mã");
        }
        otp.setConsumed(true);
    }
}
