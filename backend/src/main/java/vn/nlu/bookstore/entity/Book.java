package vn.nlu.bookstore.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Setter;

/** Ánh xạ bảng books. Tên cột snake_case tự khớp với field camelCase (Spring Boot đã cấu hình sẵn). */
@Entity
@Table(name = "books")
@Setter
public class Book {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String title;
    @Column(nullable = false)
    private String author;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id")
    private Category category;
    private String isbn;
    @Column(columnDefinition = "TEXT")
    private String description;
    @Column(nullable = false)
    private int price;
    private Integer oldPrice;
    @Column(nullable = false)
    private int stock;
    private String coverUrl;
    @Column(nullable = false, precision = 2, scale = 1)
    private BigDecimal ratingAvg = BigDecimal.ZERO;
    @Column(nullable = false)
    private int ratingCount;
    private String publisher;
    private Integer publishYear;
    private Integer pages;

    public Book() {}

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getAuthor() { return author; }
    public Category getCategory() { return category; }
    public String getIsbn() { return isbn; }
    public String getDescription() { return description; }
    public int getPrice() { return price; }
    public Integer getOldPrice() { return oldPrice; }
    public int getStock() { return stock; }
    public String getCoverUrl() { return coverUrl; }
    public BigDecimal getRatingAvg() { return ratingAvg; }
    public int getRatingCount() { return ratingCount; }
    public String getPublisher() { return publisher; }
    public Integer getPublishYear() { return publishYear; }
    public Integer getPages() { return pages; }
}
