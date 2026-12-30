package vn.nlu.bookstore.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/** Gửi email văn bản. Tắt (app.mail.enabled=false) hoặc gửi lỗi thì chỉ ghi log, không làm hỏng nghiệp vụ chính. */
@Service
public class MailService {
    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final ObjectProvider<JavaMailSender> sender;
    private final boolean enabled;
    private final String from;

    public MailService(ObjectProvider<JavaMailSender> sender, @Value("${app.mail.enabled:false}") boolean enabled,
                       @Value("${app.mail.from:no-reply@bookstore.local}") String from) {
        this.sender = sender; this.enabled = enabled; this.from = from;
    }

    public void send(String to, String subject, String text) {
        JavaMailSender s = enabled ? sender.getIfAvailable() : null;
        if (s == null) {
            log.info("[DEV] (chưa bật email) Gửi tới {}: {}", to, subject);
            return;
        }
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from);
            m.setTo(to);
            m.setSubject(subject);
            m.setText(text);
            s.send(m);
        } catch (Exception e) {
            log.warn("Không gửi được email tới {}: {}", to, e.getMessage());
        }
    }
}
