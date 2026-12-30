package vn.nlu.bookstore.controller;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.util.Times;

/** Quản trị đánh giá: lọc theo cảm xúc do AI gắn (ví dụ NEGATIVE) và xóa đánh giá vi phạm. */
@RestController
@RequestMapping("/api/v1/admin/reviews")
public class AdminReviewController {
    public record AdminReviewDto(Long id, Long bookId, String bookTitle, String userName, int rating, String content,
                                 String sentiment, Double sentimentScore, OffsetDateTime createdAt) {}

    private final JdbcClient jdbc;

    public AdminReviewController(JdbcClient jdbc) { this.jdbc = jdbc; }

    /** GET /admin/reviews?sentiment=NEGATIVE&page=1&size=20 (bỏ trống sentiment = tất cả; NONE = chưa có nhãn) */
    @GetMapping
    public ApiResponse<List<AdminReviewDto>> list(@RequestParam(required = false) String sentiment,
                                                  @RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        int sz = Math.min(Math.max(size, 1), 100), pg = Math.max(page, 1);
        String s = sentiment == null ? "" : sentiment.trim().toUpperCase();
        boolean byLabel = !s.isEmpty() && !s.equals("NONE");
        String where = s.isEmpty() ? "" : s.equals("NONE") ? " where r.sentiment is null" : " where r.sentiment = :s";

        var count = jdbc.sql("select count(*) from reviews r" + where);
        if (byLabel) count = count.param("s", s);
        long total = count.query(Long.class).single();

        var list = jdbc.sql("""
                select r.id, r.book_id, b.title, u.full_name, r.rating, r.content, r.sentiment, r.sentiment_score, r.created_at
                from reviews r join books b on b.id = r.book_id join users u on u.id = r.user_id""" + where
                + " order by r.created_at desc, r.id desc limit :lim offset :off");
        if (byLabel) list = list.param("s", s);
        var rows = list.param("lim", sz).param("off", (pg - 1) * sz)
                .query((rs, i) -> new AdminReviewDto(rs.getLong("id"), rs.getLong("book_id"), rs.getString("title"),
                        rs.getString("full_name"), rs.getInt("rating"), rs.getString("content"), rs.getString("sentiment"),
                        rs.getBigDecimal("sentiment_score") == null ? null : rs.getBigDecimal("sentiment_score").doubleValue(),
                        Times.utc(rs.getTimestamp("created_at").toLocalDateTime()))).list();
        return ApiResponse.ok(rows, new ApiResponse.Meta(pg, sz, total));
    }

    /** Xóa đánh giá rồi trừ nó khỏi điểm trung bình của sách. */
    @DeleteMapping("/{id}")
    @Transactional
    public ApiResponse<Map<String, Object>> delete(@PathVariable Long id) {
        var row = jdbc.sql("select book_id, rating from reviews where id = :id").param("id", id)
                .query((rs, i) -> new long[]{rs.getLong("book_id"), rs.getInt("rating")}).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đánh giá"));
        jdbc.sql("delete from reviews where id = :id").param("id", id).update();
        // Cột rating_avg đứng trước rating_count vì MySQL tính các cột theo thứ tự trái sang phải
        jdbc.sql("""
                update books set
                  rating_avg = case when rating_count <= 1 then 0 else round((rating_avg * rating_count - :stars) / (rating_count - 1), 1) end,
                  rating_count = case when rating_count <= 1 then 0 else rating_count - 1 end
                where id = :b""").param("stars", (int) row[1]).param("b", row[0]).update();
        return ApiResponse.ok(Map.of("deleted", id));
    }
}
