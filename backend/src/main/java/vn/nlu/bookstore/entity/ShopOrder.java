package vn.nlu.bookstore.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.enums.OrderStatus;
import vn.nlu.bookstore.enums.PaymentMethod;
import vn.nlu.bookstore.enums.PaymentStatus;

/** Bảng orders. Đặt tên lớp là ShopOrder để không trùng từ khóa ORDER của SQL/JPQL. */
@Entity
@Table(name = "orders")
@Getter @Setter
public class ShopOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String code;
    @Column(nullable = false)
    private Long userId;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private OrderStatus status = OrderStatus.PENDING;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private PaymentMethod paymentMethod;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private PaymentStatus paymentStatus = PaymentStatus.UNPAID;
    @Column(nullable = false)
    private int subtotal;
    @Column(nullable = false)
    private int shippingFee;
    @Column(nullable = false)
    private int discount;
    @Column(nullable = false)
    private int total;
    private String voucherCode;
    @Column(nullable = false)
    private String receiverName;
    @Column(nullable = false)
    private String phone;
    @Column(nullable = false)
    private String address;
    private String note;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<OrderItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<OrderStatusHistory> history = new ArrayList<>();

    @PrePersist void onCreate() { createdAt = Times.nowUtc(); updatedAt = createdAt; }
    @PreUpdate void onUpdate() { updatedAt = Times.nowUtc(); }

    public void addHistory(OrderStatus status, String note, Long changedBy) {
        OrderStatusHistory h = new OrderStatusHistory();
        h.setOrder(this);
        h.setStatus(status);
        h.setNote(note);
        h.setChangedBy(changedBy);
        history.add(h);
    }
}
