package vn.nlu.bookstore.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import vn.nlu.bookstore.enums.OtpPurpose;

/** Mặc định (app.mail.enabled=false): chỉ ghi mã OTP ra log. */
@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "app.mail.enabled", havingValue = "false", matchIfMissing = true)
public class LogOtpSender implements OtpSender {
    private static final Logger log = LoggerFactory.getLogger(LogOtpSender.class);

    @Override
    public void send(String email, String code, OtpPurpose purpose) {
        log.info("[DEV] Mã OTP {} cho {} ({}). Xem mã này trong cửa sổ chạy ứng dụng.", code, email, purpose);
    }
}
