package vn.nlu.bookstore.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import vn.nlu.bookstore.util.Times;

@Entity
@Table(name = "reviews")
@Getter @Setter
public class Review {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long userId;
    @Column(nullable = false)
    private Long bookId;
    @Column(nullable = false)
    private int rating;
    private String content;
    private String sentiment;            // POSITIVE / NEUTRAL / NEGATIVE, do dịch vụ AI điền sau
    private BigDecimal sentimentScore;
    private LocalDateTime createdAt;

    @PrePersist void onCreate() { createdAt = Times.nowUtc(); }
}
