package vn.nlu.bookstore.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import vn.nlu.bookstore.entity.ShopOrder;
import vn.nlu.bookstore.enums.OrderStatus;
import vn.nlu.bookstore.enums.PaymentMethod;
import vn.nlu.bookstore.enums.PaymentStatus;

public interface ShopOrderRepository extends JpaRepository<ShopOrder, Long>, JpaSpecificationExecutor<ShopOrder> {
    @EntityGraph(attributePaths = "items")
    List<ShopOrder> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    List<ShopOrder> findByPaymentMethodAndPaymentStatusAndStatusAndCreatedAtBefore(
            PaymentMethod method, PaymentStatus paymentStatus, OrderStatus status, java.time.LocalDateTime before);

    Optional<ShopOrder> findByIdAndUserId(Long id, Long userId);
}
