package vn.nlu.bookstore.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.nlu.bookstore.util.Times;

/** Ghi hành vi người dùng vào bảng user_events (VIEW, ADD_TO_CART, FAVORITE, PURCHASE) làm dữ liệu cho gợi ý AI. */
@Service
public class EventService {
    public static final String VIEW = "VIEW", ADD_TO_CART = "ADD_TO_CART", FAVORITE = "FAVORITE", PURCHASE = "PURCHASE";
    private final JdbcClient jdbc;

    public EventService(JdbcClient jdbc) { this.jdbc = jdbc; }

    /** Không bao giờ ném lỗi: ghi sự kiện thất bại không được làm hỏng thao tác chính. userId có thể null (khách). */
    public void record(Long userId, Long bookId, String type) {
        try {
            jdbc.sql("insert into user_events (user_id, book_id, event_type, created_at) values (:u, :b, :t, :c)")
                    .param("u", userId).param("b", bookId).param("t", type).param("c", Times.nowUtc()).update();
        } catch (RuntimeException ignored) {
            // bỏ qua, ví dụ sách vừa bị xóa
        }
    }

    // Tên khóa đặt cố định (H2 trả tên cột viết hoa, MySQL viết thường) nên không dùng listOfRows().
    public List<Map<String, Object>> countByType() {
        return jdbc.sql("select event_type, count(*) as total from user_events group by event_type order by total desc")
                .query((rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("type", rs.getString("event_type"));
                    m.put("total", rs.getLong("total"));
                    return m;
                }).list();
    }

    public List<Map<String, Object>> topViewed(int limit) {
        return jdbc.sql("""
                select b.id, b.title, count(*) as views from user_events e join books b on b.id = e.book_id
                where e.event_type = 'VIEW' group by b.id, b.title order by views desc, b.id limit :n""")
                .param("n", limit)
                .query((rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("title", rs.getString("title"));
                    m.put("views", rs.getLong("views"));
                    return m;
                }).list();
    }
}
