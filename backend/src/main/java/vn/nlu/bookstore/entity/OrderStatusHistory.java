package vn.nlu.bookstore.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.enums.OrderStatus;

@Entity
@Table(name = "order_status_history")
@Getter @Setter
public class OrderStatusHistory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private ShopOrder order;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private OrderStatus status;
    private String note;
    private Long changedBy;
    private LocalDateTime createdAt;

    @PrePersist void onCreate() { createdAt = Times.nowUtc(); }
}
