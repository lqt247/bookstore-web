package vn.nlu.bookstore.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.enums.Role;
import vn.nlu.bookstore.enums.UserStatus;

@Entity
@Table(name = "users")
@Getter @Setter
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String email;
    @Column(nullable = false)
    private String passwordHash;
    @Column(nullable = false)
    private String fullName;
    private String phone;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private Role role = Role.USER;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private UserStatus status = UserStatus.ACTIVE;
    @Column(nullable = false)
    private boolean emailVerified;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist void onCreate() { createdAt = Times.nowUtc(); updatedAt = createdAt; }
    @PreUpdate void onUpdate() { updatedAt = Times.nowUtc(); }
}
