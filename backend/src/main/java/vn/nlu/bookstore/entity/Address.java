package vn.nlu.bookstore.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import vn.nlu.bookstore.util.Times;

@Entity
@Table(name = "addresses")
@Getter @Setter
public class Address {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long userId;
    @Column(nullable = false)
    private String receiverName;
    @Column(nullable = false)
    private String phone;
    @Column(nullable = false)
    private String line1;
    private String ward;
    private String district;
    @Column(nullable = false)
    private String city;
    @Column(name = "is_default", nullable = false)
    private boolean defaultAddress;
    private LocalDateTime createdAt;

    @PrePersist void onCreate() { createdAt = Times.nowUtc(); }

    /** Địa chỉ ghép thành một dòng, dùng để chụp vào đơn hàng. */
    public String oneLine() { return join(line1, ward, district, city); }

    public static String join(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.isBlank()) { if (sb.length() > 0) sb.append(", "); sb.append(p.trim()); }
        }
        return sb.toString();
    }
}
