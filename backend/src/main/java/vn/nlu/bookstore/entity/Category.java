package vn.nlu.bookstore.entity;

import jakarta.persistence.*;

/** Ánh xạ bảng categories. */
@Entity
@Table(name = "categories")
public class Category {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 100)
    private String name;
    @Column(nullable = false, unique = true, length = 120)
    private String slug;

    public Category() {}

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getSlug() { return slug; }
}
