package vn.nlu.bookstore.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.nlu.bookstore.enums.OtpPurpose;
import vn.nlu.bookstore.service.OtpSender;

/** Gửi mã OTP qua email thật khi app.mail.enabled=true. */
@Component
@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "true")
public class MailOtpSender implements OtpSender {
    private final MailService mail;

    public MailOtpSender(MailService mail) { this.mail = mail; }

    @Override
    public void send(String email, String code, OtpPurpose purpose) {
        String what = purpose == OtpPurpose.RESET_PASSWORD ? "đặt lại mật khẩu" : "xác minh tài khoản";
        mail.send(email, "Mã " + what + " của bạn: " + code,
                "Mã " + what + ": " + code + "\nMã có hiệu lực trong 10 phút. Nếu không phải bạn yêu cầu, hãy bỏ qua email này.");
    }
}
