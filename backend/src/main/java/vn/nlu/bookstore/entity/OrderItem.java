package vn.nlu.bookstore.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "order_items")
@Getter @Setter
public class OrderItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private ShopOrder order;
    @Column(nullable = false)
    private Long bookId;
    @Column(nullable = false)
    private String title;        // chụp lại tên và giá lúc mua, sau này sách đổi giá cũng không ảnh hưởng đơn cũ
    @Column(nullable = false)
    private int unitPrice;
    @Column(nullable = false)
    private int quantity;
    @Column(nullable = false)
    private int lineTotal;
}
