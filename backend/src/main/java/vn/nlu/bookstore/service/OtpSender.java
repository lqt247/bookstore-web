package vn.nlu.bookstore.service;

import vn.nlu.bookstore.enums.OtpPurpose;

/** Nơi gửi mã OTP. Hiện chỉ ghi ra log (môi trường dev). Khi cần gửi mail thật, viết thêm một bean gửi qua SMTP/dịch vụ email. */
public interface OtpSender {
    void send(String email, String code, OtpPurpose purpose);
}
