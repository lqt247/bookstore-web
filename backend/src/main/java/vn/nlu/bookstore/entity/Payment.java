package vn.nlu.bookstore.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.enums.PaymentMethod;
import vn.nlu.bookstore.enums.TxnStatus;

@Entity
@Table(name = "payments")
@Getter @Setter
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long orderId;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private PaymentMethod provider;
    @Column(nullable = false)
    private String txnRef;
    @Column(nullable = false)
    private int amount;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private TxnStatus status = TxnStatus.PENDING;
    private String providerTxnNo;
    @Column(columnDefinition = "TEXT")
    private String rawResponse;
    private LocalDateTime createdAt;
    private LocalDateTime paidAt;

    @PrePersist void onCreate() { createdAt = Times.nowUtc(); }
}
