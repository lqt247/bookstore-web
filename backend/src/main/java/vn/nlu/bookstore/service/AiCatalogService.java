package vn.nlu.bookstore.service;

import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.entity.Book;
import vn.nlu.bookstore.dto.BookDto;
import vn.nlu.bookstore.repository.BookRepository;
import vn.nlu.bookstore.service.BookService;
import vn.nlu.bookstore.client.AiClient;

/** Ghép dữ liệu cửa hàng với dịch vụ AI, mỗi chức năng có cách dự phòng khi AI không sẵn sàng. */
@Service
@Transactional(readOnly = true)
public class AiCatalogService {
    private final AiClient ai;
    private final BookRepository books;
    private final BookService bookService;
    private final JdbcClient jdbc;

    public AiCatalogService(AiClient ai, BookRepository books, BookService bookService, JdbcClient jdbc) {
        this.ai = ai;
        this.books = books;
        this.bookService = bookService;
        this.jdbc = jdbc;
    }

    private List<Book> allBooks() { return books.findAll(); }

    private static List<AiClient.Book> payload(List<Book> all) {
        return all.stream().map(b -> new AiClient.Book(b.getId(), b.getTitle(), nz(b.getAuthor()), nz(b.getCategory().getName()), nz(b.getDescription()))).toList();
    }

    private static String nz(String s) { return s == null ? "" : s; }

    private static List<BookDto> inOrder(List<AiClient.Hit> hits, List<Book> all) {
        Map<Long, Book> byId = new HashMap<>();
        all.forEach(b -> byId.put(b.getId(), b));
        return hits.stream().map(h -> byId.get(h.id())).filter(Objects::nonNull).map(BookDto::from).toList();
    }

    /** Tìm theo ý nghĩa. AI không sẵn sàng hoặc không có kết quả thì quay về tìm theo chữ như thường. */
    public List<BookDto> semanticSearch(String q, int limit) {
        int n = Math.min(Math.max(limit, 1), 30);
        List<Book> all = allBooks();
        var hits = ai.search(q, payload(all), n);
        if (hits.isPresent() && !hits.get().isEmpty()) return inOrder(hits.get(), all);
        return bookService.search(q, null, "rating", 1, n).getContent();
    }

    /** Gợi ý cho riêng một người: dựa trên sách đã yêu thích và đã đặt. Chưa có lịch sử thì trả sách điểm cao nhất. */
    public List<BookDto> recommendFor(Long userId, int limit) {
        int n = Math.min(Math.max(limit, 1), 20);
        List<Long> liked = new ArrayList<>(jdbc.sql("select book_id from favorites where user_id = :u").param("u", userId).query(Long.class).list());
        liked.addAll(jdbc.sql("""
                select oi.book_id from order_items oi join orders o on o.id = oi.order_id
                where o.user_id = :u and o.status <> 'CANCELLED'""").param("u", userId).query(Long.class).list());
        List<Long> distinct = liked.stream().distinct().toList();
        if (!distinct.isEmpty()) {
            List<Book> all = allBooks();
            var hits = ai.recommend(distinct, payload(all), n);
            if (hits.isPresent() && !hits.get().isEmpty()) return inOrder(hits.get(), all);
        }
        return bookService.search(null, null, "rating", 1, n).getContent();
    }

    /** Dự báo doanh thu (đơn COMPLETED) cho `horizon` ngày tới, dựa trên tối đa 120 ngày gần nhất. */
    public Optional<Map<String, Object>> forecast(int horizon) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Map<LocalDate, Long> perDay = new TreeMap<>();
        jdbc.sql("""
                select cast(created_at as date) as d, coalesce(sum(total), 0) as revenue
                from orders where status = 'COMPLETED' and created_at >= :since group by cast(created_at as date)""")
                .param("since", today.minusDays(120).atStartOfDay())
                .query((rs, i) -> Map.entry(rs.getObject("d", Date.class).toLocalDate(), rs.getLong("revenue")))
                .list().forEach(e -> perDay.put(e.getKey(), e.getValue()));
        if (perDay.size() < 7) return Optional.empty();   // dịch vụ AI cần ít nhất 7 ngày có dữ liệu
        List<AiClient.Day> days = perDay.entrySet().stream().map(e -> new AiClient.Day(e.getKey().toString(), e.getValue())).toList();
        return ai.forecast(days, Math.min(Math.max(horizon, 1), 60));
    }

    private record Rfm(long id, String name, String email, java.time.LocalDateTime registered, java.time.LocalDateTime lastOrder,
                       int orders, long spent, int views, int carts) {}

    /**
     * Phân khúc khách hàng cho admin. Mỗi khách (role USER, đang ACTIVE) có: số ngày từ lần mua cuối (hoặc từ lúc đăng ký),
     * số đơn không bị hủy, tổng tiền, số lượt xem và thêm giỏ lấy từ user_events. Dịch vụ AI phân nhóm, ở đây ghép tên/email vào kết quả.
     */
    public Optional<Map<String, Object>> customerSegments() {
        List<Rfm> rows = jdbc.sql("""
                select u.id, u.full_name, u.email, u.created_at,
                  (select max(o.created_at) from orders o where o.user_id = u.id and o.status <> 'CANCELLED') as last_order,
                  (select count(*) from orders o where o.user_id = u.id and o.status <> 'CANCELLED') as orders,
                  (select coalesce(sum(o.total), 0) from orders o where o.user_id = u.id and o.status <> 'CANCELLED') as spent,
                  (select count(*) from user_events e where e.user_id = u.id and e.event_type = 'VIEW') as views,
                  (select count(*) from user_events e where e.user_id = u.id and e.event_type = 'ADD_TO_CART') as carts
                from users u where u.role = 'USER' and u.status = 'ACTIVE' order by u.id""")
                .query((rs, i) -> new Rfm(rs.getLong("id"), rs.getString("full_name"), rs.getString("email"),
                        rs.getTimestamp("created_at").toLocalDateTime(),
                        rs.getTimestamp("last_order") == null ? null : rs.getTimestamp("last_order").toLocalDateTime(),
                        rs.getInt("orders"), rs.getLong("spent"), rs.getInt("views"), rs.getInt("carts"))).list();
        java.time.LocalDateTime now = java.time.LocalDateTime.now(ZoneOffset.UTC);
        List<AiClient.Customer> payload = rows.stream().map(r -> new AiClient.Customer(r.id(),
                (int) Math.max(0, java.time.Duration.between(r.lastOrder() != null ? r.lastOrder() : r.registered(), now).toDays()),
                r.orders(), r.spent(), r.views(), r.carts())).toList();
        return ai.segment(payload).map(res -> {
            Map<Long, Rfm> byId = new HashMap<>();
            rows.forEach(r -> byId.put(r.id(), r));
            List<Map<String, Object>> customers = new ArrayList<>();
            for (Object o : (List<?>) res.get("customers")) {
                Map<?, ?> c = (Map<?, ?>) o;
                Rfm r = byId.get(((Number) c.get("user_id")).longValue());
                if (r == null) continue;
                Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("userId", r.id()); m.put("fullName", r.name()); m.put("email", r.email());
                m.put("segment", c.get("segment")); m.put("orders", r.orders()); m.put("spent", r.spent());
                customers.add(m);
            }
            Map<String, Object> out = new java.util.LinkedHashMap<>();
            out.put("method", res.get("method")); out.put("warning", res.get("warning"));
            out.put("summary", res.get("summary")); out.put("customers", customers);
            return out;
        });
    }
}
