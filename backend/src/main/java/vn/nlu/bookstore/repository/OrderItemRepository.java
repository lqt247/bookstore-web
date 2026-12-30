package vn.nlu.bookstore.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.nlu.bookstore.entity.OrderItem;
import vn.nlu.bookstore.enums.OrderStatus;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    /** Người dùng đã nhận (COMPLETED) đơn có cuốn sách này chưa. Dùng để cho phép đánh giá. */
    @Query("select count(i) > 0 from OrderItem i where i.bookId = :bookId and i.order.userId = :userId and i.order.status = :status")
    boolean hasPurchased(@Param("userId") Long userId, @Param("bookId") Long bookId, @Param("status") OrderStatus status);
}
