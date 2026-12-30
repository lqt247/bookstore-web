package vn.nlu.bookstore;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import vn.nlu.bookstore.service.MailService;

/** Kiểm tra gửi mail mà không cần máy chủ SMTP thật. */
class MailServiceTests {
    @SuppressWarnings("unchecked")
    private static ObjectProvider<JavaMailSender> provider(JavaMailSender s) {
        ObjectProvider<JavaMailSender> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(s);
        return p;
    }

    @Test
    void tatEmailThiKhongGui() {
        JavaMailSender s = mock(JavaMailSender.class);
        new MailService(provider(s), false, "a@b.vn").send("x@y.vn", "Chủ đề", "Nội dung");
        verify(s, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void batEmailThiGuiDungNguoiNhan() {
        JavaMailSender s = mock(JavaMailSender.class);
        new MailService(provider(s), true, "a@b.vn").send("x@y.vn", "Chủ đề", "Nội dung");
        verify(s).send(org.mockito.ArgumentMatchers.<SimpleMailMessage>argThat(m ->
                m.getTo() != null && "x@y.vn".equals(m.getTo()[0]) && "Chủ đề".equals(m.getSubject())));
    }

    @Test
    void guiLoiThiKhongNemNgoaiLe() {
        JavaMailSender s = mock(JavaMailSender.class);
        org.mockito.Mockito.doThrow(new RuntimeException("smtp down")).when(s).send(any(SimpleMailMessage.class));
        new MailService(provider(s), true, "a@b.vn").send("x@y.vn", "Chủ đề", "Nội dung");   // chỉ ghi log
    }
}
