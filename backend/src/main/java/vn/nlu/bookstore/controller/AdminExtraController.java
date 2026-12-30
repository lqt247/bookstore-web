package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.util.TextUtil;

/**
 * Chức năng quản trị bổ sung: quản lý danh mục, sách sắp hết hàng, sách bán chạy, xuất đơn hàng ra CSV.
 * Dùng JdbcClient (SQL trực tiếp) cho gọn; quyền ADMIN đã được SecurityConfig chặn ở /api/v1/admin/**.
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminExtraController {
    public record CategoryRequest(@NotBlank(message = "Nhập tên danh mục") @Size(max = 100, message = "Tên tối đa 100 ký tự") String name) {}
    public record CategoryRow(Long id, String name, String slug, long bookCount) {}
    public record LowStockRow(Long id, String title, String author, int stock) {}
    public record TopBookRow(Long id, String title, long sold, long revenue) {}
    public record MonthStat(String month, long revenue, long orders) {}
    public record CategoryStat(String category, long sold, long revenue) {}
    public record StockBody(@Min(value = -100000, message = "Số lượng không hợp lệ") @Max(value = 100000, message = "Số lượng không hợp lệ") int delta) {}
    public record UserOrderRow(String code, String status, int total, java.time.OffsetDateTime createdAt) {}
    public record UserDetail(Long id, String name, String email, String phone, String role, String status, boolean emailVerified,
                             java.time.OffsetDateTime createdAt, long orderCount, long completedOrders, long totalSpent,
                             List<UserOrderRow> recentOrders) {}

    private final JdbcClient jdbc;

    private final vn.nlu.bookstore.service.EventService events;

    public AdminExtraController(JdbcClient jdbc, vn.nlu.bookstore.service.EventService events) { this.jdbc = jdbc; this.events = events; }

    // ---------- Danh mục ----------

    @GetMapping("/categories")
    public ApiResponse<List<CategoryRow>> categories() {
        return ApiResponse.ok(jdbc.sql("""
                select c.id, c.name, c.slug, count(b.id) as n
                from categories c left join books b on b.category_id = c.id
                group by c.id, c.name, c.slug order by c.name""")
                .query((rs, i) -> new CategoryRow(rs.getLong("id"), rs.getString("name"), rs.getString("slug"), rs.getLong("n"))).list());
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CategoryRow> createCategory(@Valid @RequestBody CategoryRequest req) {
        String name = req.name().trim();
        try {
            jdbc.sql("insert into categories (name, slug) values (:n, :s)").param("n", name).param("s", TextUtil.slugify(name)).update();
        } catch (DuplicateKeyException e) {
            throw duplicate();
        }
        return ApiResponse.ok(find(jdbc.sql("select id from categories where name = :n").param("n", name).query(Long.class).single()));
    }

    @PutMapping("/categories/{id}")
    public ApiResponse<CategoryRow> renameCategory(@PathVariable Long id, @Valid @RequestBody CategoryRequest req) {
        find(id);
        String name = req.name().trim();
        try {
            jdbc.sql("update categories set name = :n, slug = :s where id = :id").param("n", name).param("s", TextUtil.slugify(name)).param("id", id).update();
        } catch (DuplicateKeyException e) {
            throw duplicate();
        }
        return ApiResponse.ok(find(id));
    }

    @DeleteMapping("/categories/{id}")
    public ApiResponse<Map<String, Object>> deleteCategory(@PathVariable Long id) {
        CategoryRow c = find(id);
        if (c.bookCount() > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CATEGORY_IN_USE", "Danh mục đang có " + c.bookCount() + " sách, hãy chuyển sách sang danh mục khác trước");
        }
        jdbc.sql("delete from categories where id = :id").param("id", id).update();
        return ApiResponse.ok(Map.of("deleted", id));
    }

    private CategoryRow find(Long id) {
        return jdbc.sql("""
                select c.id, c.name, c.slug, (select count(*) from books b where b.category_id = c.id) as n
                from categories c where c.id = :id""").param("id", id)
                .query((rs, i) -> new CategoryRow(rs.getLong("id"), rs.getString("name"), rs.getString("slug"), rs.getLong("n")))
                .optional().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy danh mục"));
    }

    private static ApiException duplicate() {
        return new ApiException(HttpStatus.CONFLICT, "CATEGORY_EXISTS", "Tên danh mục này đã tồn tại");
    }

    // ---------- Báo cáo nhanh ----------

    /** GET /admin/books/low-stock?threshold=5 : sách có tồn kho <= ngưỡng, ít nhất lên trước. */
    @GetMapping("/books/low-stock")
    public ApiResponse<List<LowStockRow>> lowStock(@RequestParam(defaultValue = "5") int threshold) {
        int t = Math.min(Math.max(threshold, 0), 1000);
        return ApiResponse.ok(jdbc.sql("select id, title, author, stock from books where stock <= :t order by stock, title limit 100")
                .param("t", t)
                .query((rs, i) -> new LowStockRow(rs.getLong("id"), rs.getString("title"), rs.getString("author"), rs.getInt("stock"))).list());
    }

    /** GET /admin/stats/top-books?limit=5 : sách bán chạy (không tính đơn đã hủy). */
    @GetMapping("/stats/top-books")
    public ApiResponse<List<TopBookRow>> topBooks(@RequestParam(defaultValue = "5") int limit) {
        int n = Math.min(Math.max(limit, 1), 50);
        return ApiResponse.ok(jdbc.sql("""
                select i.book_id, max(i.title) as title, sum(i.quantity) as sold, sum(i.line_total) as revenue
                from order_items i join orders o on o.id = i.order_id
                where o.status <> 'CANCELLED'
                group by i.book_id order by sold desc, revenue desc limit :n""").param("n", n)
                .query((rs, i) -> new TopBookRow(rs.getLong("book_id"), rs.getString("title"), rs.getLong("sold"), rs.getLong("revenue"))).list());
    }

    /** GET /admin/stats/monthly?months=6 : doanh thu (đơn COMPLETED) theo tháng, tháng không có đơn vẫn hiện 0. */
    @GetMapping("/stats/monthly")
    public ApiResponse<List<MonthStat>> monthly(@RequestParam(defaultValue = "6") int months) {
        int n = Math.min(Math.max(months, 1), 24);
        YearMonth first = YearMonth.now().minusMonths(n - 1L);
        var rows = jdbc.sql("select created_at, total from orders where status = 'COMPLETED' and created_at >= :from")
                .param("from", java.sql.Timestamp.valueOf(first.atDay(1).atStartOfDay()))
                .query((rs, i) -> new Object[]{YearMonth.from(rs.getTimestamp("created_at").toLocalDateTime()), rs.getLong("total")}).list();
        var map = new LinkedHashMap<YearMonth, long[]>();
        for (int k = 0; k < n; k++) map.put(first.plusMonths(k), new long[]{0, 0});
        for (Object[] r : rows) {
            long[] v = map.get((YearMonth) r[0]);
            if (v != null) { v[0] += (Long) r[1]; v[1]++; }
        }
        List<MonthStat> out = new ArrayList<>();
        map.forEach((m, v) -> out.add(new MonthStat(m.toString(), v[0], v[1])));
        return ApiResponse.ok(out);
    }

    /** GET /admin/stats/by-category : doanh thu và số sách bán ra theo danh mục (đơn COMPLETED). */
    @GetMapping("/stats/by-category")
    public ApiResponse<List<CategoryStat>> byCategory() {
        return ApiResponse.ok(jdbc.sql("""
                select c.name, sum(i.quantity) as sold, sum(i.line_total) as revenue
                from order_items i join orders o on o.id = i.order_id
                join books b on b.id = i.book_id join categories c on c.id = b.category_id
                where o.status = 'COMPLETED'
                group by c.id, c.name order by revenue desc""")
                .query((rs, i) -> new CategoryStat(rs.getString("name"), rs.getLong("sold"), rs.getLong("revenue"))).list());
    }

    // ---------- Thanh toán & hành vi người dùng ----------

    public record PaymentRow(Long id, String orderCode, String provider, String status, int amount, String txnRef,
                             String providerTxnNo, java.time.LocalDateTime createdAt, java.time.LocalDateTime paidAt) {}

    /** GET /admin/payments?status=&page=1&size=30 : lịch sử giao dịch thanh toán (COD + VNPay). */
    @GetMapping("/payments")
    public ApiResponse<List<PaymentRow>> payments(@RequestParam(required = false) String status,
                                                   @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "30") int size) {
        int s = Math.min(Math.max(size, 1), 100);
        int off = (Math.max(page, 1) - 1) * s;
        boolean filter = status != null && !status.isBlank();
        if (filter && !List.of("PENDING", "SUCCESS", "FAILED").contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Trạng thái không hợp lệ");
        }
        String where = filter ? "where p.status = :st" : "";
        var q = jdbc.sql("select p.id, o.code, p.provider, p.status, p.amount, p.txn_ref, p.provider_txn_no, p.created_at, p.paid_at "
                + "from payments p join orders o on o.id = p.order_id " + where + " order by p.id desc limit :n offset :o");
        if (filter) q = q.param("st", status);
        List<PaymentRow> rows = q.param("n", s).param("o", off).query((rs, i) -> new PaymentRow(rs.getLong("id"), rs.getString("code"),
                rs.getString("provider"), rs.getString("status"), rs.getInt("amount"), rs.getString("txn_ref"), rs.getString("provider_txn_no"),
                rs.getTimestamp("created_at") == null ? null : rs.getTimestamp("created_at").toLocalDateTime(),
                rs.getTimestamp("paid_at") == null ? null : rs.getTimestamp("paid_at").toLocalDateTime())).list();
        long total = (filter ? jdbc.sql("select count(*) from payments where status = :st").param("st", status)
                : jdbc.sql("select count(*) from payments")).query(Long.class).single();
        return ApiResponse.ok(rows, new ApiResponse.Meta(Math.max(page, 1), s, total));
    }

    /** GET /admin/stats/events : số sự kiện theo loại và sách được xem nhiều nhất (dữ liệu cho gợi ý AI). */
    @GetMapping("/stats/events")
    public ApiResponse<Map<String, Object>> events() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("byType", events.countByType());
        m.put("topViewed", events.topViewed(10));
        return ApiResponse.ok(m);
    }

    // ---------- Người dùng & tồn kho ----------

    /** GET /admin/users/{id} : hồ sơ, tổng chi tiêu và 10 đơn gần nhất của một khách. */
    @GetMapping("/users/{id}")
    public ApiResponse<UserDetail> userDetail(@PathVariable Long id) {
        var u = jdbc.sql("select id, full_name, email, phone, role, status, email_verified, created_at from users where id = :id")
                .param("id", id).query((rs, i) -> new Object[]{rs.getLong("id"), rs.getString("full_name"), rs.getString("email"),
                        rs.getString("phone"), rs.getString("role"), rs.getString("status"), rs.getBoolean("email_verified"),
                        vn.nlu.bookstore.util.Times.utc(rs.getTimestamp("created_at").toLocalDateTime())}).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản"));
        long orders = jdbc.sql("select count(*) from orders where user_id = :id").param("id", id).query(Long.class).single();
        long done = jdbc.sql("select count(*) from orders where user_id = :id and status = 'COMPLETED'").param("id", id).query(Long.class).single();
        long spent = jdbc.sql("select coalesce(sum(total), 0) from orders where user_id = :id and status = 'COMPLETED'").param("id", id).query(Long.class).single();
        var recent = jdbc.sql("select code, status, total, created_at from orders where user_id = :id order by created_at desc, id desc limit 10")
                .param("id", id).query((rs, i) -> new UserOrderRow(rs.getString("code"), rs.getString("status"), rs.getInt("total"),
                        vn.nlu.bookstore.util.Times.utc(rs.getTimestamp("created_at").toLocalDateTime()))).list();
        return ApiResponse.ok(new UserDetail((Long) u[0], (String) u[1], (String) u[2], (String) u[3], (String) u[4], (String) u[5],
                (Boolean) u[6], (java.time.OffsetDateTime) u[7], orders, done, spent, recent));
    }

    /** PATCH /admin/books/{id}/stock {"delta": 20} nhập thêm, {"delta": -3} điều chỉnh giảm. Không cho tồn kho âm. */
    @PatchMapping("/books/{id}/stock")
    public ApiResponse<Map<String, Object>> adjustStock(@PathVariable Long id, @Valid @RequestBody StockBody body) {
        int changed = jdbc.sql("update books set stock = stock + :d where id = :id and stock + :d >= 0")
                .param("d", body.delta()).param("id", id).update();
        if (changed == 0) {
            boolean exists = jdbc.sql("select count(*) from books where id = :id").param("id", id).query(Long.class).single() > 0;
            if (!exists) throw new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách");
            throw new ApiException(HttpStatus.BAD_REQUEST, "STOCK_NEGATIVE", "Tồn kho không thể nhỏ hơn 0");
        }
        int stock = jdbc.sql("select stock from books where id = :id").param("id", id).query(Integer.class).single();
        return ApiResponse.ok(Map.of("id", id, "stock", stock));
    }

    // ---------- Xuất CSV ----------

    /** GET /admin/orders/export?status=COMPLETED : tải đơn hàng dạng CSV (mở được bằng Excel, có BOM UTF-8). */
    @GetMapping("/orders/export")
    public ResponseEntity<byte[]> exportOrders(@RequestParam(required = false) String status) {
        String s = status == null ? "" : status.trim().toUpperCase();
        var q = jdbc.sql("""
                select o.code, o.created_at, u.email, o.receiver_name, o.phone, o.address, o.status,
                       o.payment_method, o.payment_status, o.subtotal, o.shipping_fee, o.discount, o.total
                from orders o join users u on u.id = o.user_id""" + (s.isEmpty() ? "" : " where o.status = :s") + " order by o.created_at desc limit 10000");
        if (!s.isEmpty()) q = q.param("s", s);
        StringBuilder sb = new StringBuilder("\uFEFFMa don,Ngay dat,Email,Nguoi nhan,SDT,Dia chi,Trang thai,Thanh toan,Tinh trang TT,Tien hang,Phi ship,Giam gia,Tong\n");
        q.query((rs, i) -> {
            String[] f = {rs.getString("code"), String.valueOf(rs.getTimestamp("created_at").toLocalDateTime()), rs.getString("email"),
                    rs.getString("receiver_name"), rs.getString("phone"), rs.getString("address"), rs.getString("status"),
                    rs.getString("payment_method"), rs.getString("payment_status"), String.valueOf(rs.getInt("subtotal")),
                    String.valueOf(rs.getInt("shipping_fee")), String.valueOf(rs.getInt("discount")), String.valueOf(rs.getInt("total"))};
            for (int k = 0; k < f.length; k++) sb.append(k > 0 ? "," : "").append(csv(f[k]));
            sb.append('\n');
            return null;
        }).list();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"don-hang.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Bọc dấu ngoặc kép và chặn công thức Excel (=,+,-,@) để tránh CSV injection. */
    static String csv(String v) {
        if (v == null) return "";
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
