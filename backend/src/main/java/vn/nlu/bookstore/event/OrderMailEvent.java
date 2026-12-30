package vn.nlu.bookstore.event;

import vn.nlu.bookstore.enums.OrderStatus;

/** Sự kiện "đơn hàng đổi trạng thái", phát trong transaction và xử lý sau khi commit để gửi email. */
public record OrderMailEvent(Long userId, String code, OrderStatus status, long total) {}
