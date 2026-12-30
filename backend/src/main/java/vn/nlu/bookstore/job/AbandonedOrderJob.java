package vn.nlu.bookstore.job;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.nlu.bookstore.service.OrderService;

/** Cứ 5 phút quét một lần, hủy các đơn VNPAY bỏ dở để không giữ kho vô thời hạn. */
@Component
public class AbandonedOrderJob {
    private static final Logger log = LoggerFactory.getLogger(AbandonedOrderJob.class);
    private final OrderService orders;
    private final int minutes;

    public AbandonedOrderJob(OrderService orders, @Value("${app.order.online-payment-timeout-minutes:30}") int minutes) {
        this.orders = orders;
        this.minutes = minutes;
    }

    @Scheduled(initialDelay = 300_000, fixedDelay = 300_000)
    public void run() {
        try {
            int n = orders.cancelAbandonedOnlineOrders(minutes);
            if (n > 0) log.info("Đã tự hủy {} đơn VNPAY quá {} phút chưa thanh toán", n, minutes);
        } catch (Exception e) {
            log.warn("Không dọn được đơn bỏ dở: {}", e.getMessage());
        }
    }
}
