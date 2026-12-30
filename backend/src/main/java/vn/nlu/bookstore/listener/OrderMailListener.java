package vn.nlu.bookstore.listener;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.nlu.bookstore.repository.UserRepository;
import vn.nlu.bookstore.event.OrderMailEvent;
import vn.nlu.bookstore.service.MailService;

/** Gửi email báo khách khi đơn được đặt, xác nhận, giao, hoàn thành hoặc hủy. Chạy nền, sau khi transaction đã commit. */
@Component
public class OrderMailListener {
    private final UserRepository users;
    private final MailService mail;

    public OrderMailListener(UserRepository users, MailService mail) { this.users = users; this.mail = mail; }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrder(OrderMailEvent e) {
        users.findById(e.userId()).ifPresent(u -> {
            String label = switch (e.status()) {
                case PENDING -> "đã được ghi nhận";
                case CONFIRMED -> "đã được xác nhận";
                case SHIPPING -> "đang được giao";
                case COMPLETED -> "đã hoàn thành";
                case CANCELLED -> "đã bị hủy";
            };
            mail.send(u.getEmail(), "Đơn " + e.code() + " " + label,
                    "Xin chào " + u.getFullName() + ",\n\nĐơn hàng " + e.code() + " (tổng " + String.format("%,d", e.total()).replace(',', '.')
                            + "đ) " + label + ".\nBạn có thể xem chi tiết trong mục Đơn hàng trên website.\n\nCảm ơn bạn đã mua sách!");
        });
    }
}
