package vn.nlu.bookstore.service;

import jakarta.persistence.criteria.Predicate;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.entity.User;
import vn.nlu.bookstore.enums.Role;
import vn.nlu.bookstore.enums.UserStatus;
import vn.nlu.bookstore.repository.UserRepository;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.util.Times;

@Service
@Transactional
public class AdminService {
    public record DayStat(LocalDate date, long revenue, long orders) {}
    public record LowStock(Long id, String title, int stock) {}
    public record Stats(long books, long users, long orders, long revenue, Map<String, Long> ordersByStatus,
                        List<DayStat> last7Days, List<LowStock> lowStock, Map<String, Long> sentiment) {}
    public record UserRow(Long id, String name, String email, String phone, Role role, UserStatus status,
                          boolean emailVerified, java.time.OffsetDateTime createdAt, long orderCount) {}

    private final JdbcClient jdbc;
    private final UserRepository users;

    public AdminService(JdbcClient jdbc, UserRepository users) { this.jdbc = jdbc; this.users = users; }

    /** Số liệu cho trang tổng quan. Doanh thu chỉ tính đơn đã hoàn thành (COMPLETED). */
    @Transactional(readOnly = true)
    public Stats stats() {
        long books = count("select count(*) from books");
        long userCount = count("select count(*) from users where role = 'USER'");
        long orders = count("select count(*) from orders");
        long revenue = count("select coalesce(sum(total), 0) from orders where status = 'COMPLETED'");

        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (String s : List.of("PENDING", "CONFIRMED", "SHIPPING", "COMPLETED", "CANCELLED")) byStatus.put(s, 0L);
        jdbc.sql("select status, count(*) as n from orders group by status")
                .query((rs, i) -> Map.entry(rs.getString("status"), rs.getLong("n"))).list().forEach(e -> byStatus.put(e.getKey(), e.getValue()));

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate from = today.minusDays(6);
        Map<LocalDate, long[]> perDay = new TreeMap<>();
        for (int i = 0; i < 7; i++) perDay.put(from.plusDays(i), new long[2]);
        jdbc.sql("""
                select cast(created_at as date) as d, count(*) as n,
                       coalesce(sum(case when status = 'COMPLETED' then total else 0 end), 0) as revenue
                from orders where created_at >= :since group by cast(created_at as date)""")
                .param("since", from.atStartOfDay())
                .query((rs, i) -> new Object[]{rs.getObject("d", Date.class).toLocalDate(), rs.getLong("n"), rs.getLong("revenue")})
                .list().forEach(r -> {
                    long[] cell = perDay.get((LocalDate) r[0]);
                    if (cell != null) { cell[0] = (long) r[2]; cell[1] = (long) r[1]; }
                });
        List<DayStat> days = perDay.entrySet().stream().map(e -> new DayStat(e.getKey(), e.getValue()[0], e.getValue()[1])).toList();

        List<LowStock> low = jdbc.sql("select id, title, stock from books where stock <= 5 order by stock, id limit 10")
                .query((rs, i) -> new LowStock(rs.getLong("id"), rs.getString("title"), rs.getInt("stock"))).list();

        Map<String, Long> sentiment = new LinkedHashMap<>();
        for (String s : List.of("POSITIVE", "NEUTRAL", "NEGATIVE", "UNLABELED")) sentiment.put(s, 0L);
        jdbc.sql("select coalesce(sentiment, 'UNLABELED') as s, count(*) as n from reviews group by coalesce(sentiment, 'UNLABELED')")
                .query((rs, i) -> Map.entry(rs.getString("s"), rs.getLong("n"))).list().forEach(e -> sentiment.put(e.getKey(), e.getValue()));

        return new Stats(books, userCount, orders, revenue, byStatus, days, low, sentiment);
    }

    @Transactional(readOnly = true)
    public Page<UserRow> listUsers(String q, int page, int size) {
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase() + "%";
                ps.add(cb.or(cb.like(cb.lower(root.get("email")), like), cb.like(cb.lower(root.get("fullName")), like)));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Page<User> result = users.findAll(spec, PageRequest.of(Math.max(page, 1) - 1, Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        Map<Long, Long> counts = result.isEmpty() ? Map.of() :
                jdbc.sql("select user_id, count(*) as n from orders where user_id in (:ids) group by user_id")
                        .param("ids", result.stream().map(User::getId).toList())
                        .query((rs, i) -> Map.entry(rs.getLong("user_id"), rs.getLong("n"))).list().stream()
                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return result.map(u -> new UserRow(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole(), u.getStatus(),
                u.isEmailVerified(), Times.utc(u.getCreatedAt()), counts.getOrDefault(u.getId(), 0L)));
    }

    public UserRow setStatus(Long adminId, Long userId, UserStatus status) {
        if (adminId.equals(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_LOCK_SELF", "Không thể tự khóa tài khoản của chính mình");
        }
        User u = users.findById(userId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản"));
        if (u.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_LOCK_ADMIN", "Không thể khóa tài khoản quản trị");
        }
        u.setStatus(status);
        long n = count("select count(*) from orders where user_id = " + u.getId());   // id là Long từ DB, không phải dữ liệu người dùng nhập
        return new UserRow(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole(), u.getStatus(), u.isEmailVerified(), Times.utc(u.getCreatedAt()), n);
    }

    private long count(String sql) { return jdbc.sql(sql).query(Long.class).single(); }
}
