package vn.nlu.bookstore.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.enums.DiscountType;

@Entity
@Table(name = "vouchers")
@Getter @Setter
public class Voucher {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String code;
    private String description;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private DiscountType discountType;
    @Column(nullable = false)
    private int discountValue;
    @Column(nullable = false)
    private int minOrder;
    private Integer maxDiscount;
    private Integer usageLimit;
    @Column(nullable = false)
    private int usedCount;
    private LocalDateTime startsAt;
    private LocalDateTime expiresAt;
    @Column(nullable = false)
    private boolean active = true;
    private LocalDateTime createdAt;

    @PrePersist void onCreate() { createdAt = Times.nowUtc(); }
}
