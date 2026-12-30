package vn.nlu.bookstore.service;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.dto.BookDto;
import vn.nlu.bookstore.dto.CategoryDto;
import vn.nlu.bookstore.entity.Book;
import vn.nlu.bookstore.repository.BookRepository;
import vn.nlu.bookstore.repository.CategoryRepository;

@Service
@Transactional(readOnly = true)
public class BookService {
    private static final int MAX_SIZE = 50;

    private final BookRepository books;
    private final CategoryRepository categories;
    private final JdbcClient jdbc;

    public BookService(BookRepository books, CategoryRepository categories, JdbcClient jdbc) {
        this.books = books;
        this.categories = categories;
        this.jdbc = jdbc;
    }

    /** page bắt đầu từ 1 (cho dễ hiểu phía frontend); Spring Data bắt đầu từ 0 nên trừ 1 ở đây. */
    public Page<BookDto> search(String q, String categorySlug, String sort, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 1) - 1, safeSize, toSort(sort));
        return books.findAll(filter(q, categorySlug), pageable).map(BookDto::from);
    }

    public BookDto getById(Long id) {
        return books.findById(id).map(BookDto::from)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách"));
    }

    /**
     * Sách tương tự. Ưu tiên bảng book_similarities (AI tính từ nhãn người đọc), thiếu thì bù bằng sách cùng danh mục
     * điểm cao, vẫn thiếu thì bù bằng sách điểm cao nhất cửa hàng. Luôn trả đủ `limit` cuốn nếu kho có đủ.
     */
    public List<BookDto> similar(Long id, int limit) {
        Book self = books.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách"));
        int n = Math.min(Math.max(limit, 1), 12);
        Set<Long> chosen = new LinkedHashSet<>(jdbc.sql(
                "select similar_book_id from book_similarities where book_id = :id order by score desc limit :n")
                .param("id", id).param("n", n).query(Long.class).list());
        if (chosen.size() < n) {   // bù cùng danh mục
            Long catId = self.getCategory().getId();
            fill(chosen, id, n, (root, cb) -> cb.equal(root.get("category").get("id"), catId));
        }
        if (chosen.size() < n) {   // vẫn thiếu: bù sách điểm cao nhất
            fill(chosen, id, n, (root, cb) -> cb.conjunction());
        }
        java.util.Map<Long, Book> byId = new java.util.HashMap<>();
        books.findAllById(chosen).forEach(b -> byId.put(b.getId(), b));
        return chosen.stream().map(byId::get).filter(java.util.Objects::nonNull).map(BookDto::from).toList();
    }

    private interface Extra { jakarta.persistence.criteria.Predicate build(jakarta.persistence.criteria.Root<Book> root, jakarta.persistence.criteria.CriteriaBuilder cb); }

    private void fill(Set<Long> chosen, Long selfId, int n, Extra extra) {
        Specification<Book> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.notEqual(root.get("id"), selfId));
            if (!chosen.isEmpty()) ps.add(cb.not(root.get("id").in(chosen)));
            ps.add(extra.build(root, cb));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        books.findAll(spec, PageRequest.of(0, n - chosen.size(), Sort.by(Sort.Order.desc("ratingAvg"), Sort.Order.desc("ratingCount"), Sort.Order.asc("id"))))
                .forEach(b -> chosen.add(b.getId()));
    }

    public List<CategoryDto> listCategories() {
        return categories.findAllByOrderByNameAsc().stream().map(CategoryDto::from).toList();
    }

    private static Specification<Book> filter(String q, String categorySlug) {
        return (root, query, cb) -> {
            // Query đếm tổng (count) không được fetch join; query lấy dữ liệu thì nạp luôn category (tránh N+1).
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                root.fetch("category");
            }
            List<Predicate> ps = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase() + "%";
                ps.add(cb.or(cb.like(cb.lower(root.get("title")), like),
                             cb.like(cb.lower(root.get("author")), like)));
            }
            if (categorySlug != null && !categorySlug.isBlank()) {
                ps.add(cb.equal(root.get("category").get("slug"), categorySlug));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    private static Sort toSort(String sort) {
        String s = sort == null ? "newest" : sort;
        Sort base = switch (s) {
            case "price_asc" -> Sort.by("price").ascending();
            case "price_desc" -> Sort.by("price").descending();
            case "rating" -> Sort.by("ratingAvg").descending();
            default -> Sort.by("id").descending();   // newest
        };
        return base.and(Sort.by("id").ascending());  // thêm id để thứ tự ổn định khi bằng nhau
    }
}
