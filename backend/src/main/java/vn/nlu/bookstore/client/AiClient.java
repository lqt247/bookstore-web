package vn.nlu.bookstore.client;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Gọi các endpoint tìm kiếm / gợi ý / dự báo của dịch vụ AI. Cũng như SentimentClient: dịch vụ AI tắt hay lỗi thì trả Optional.empty()
 * để nơi gọi dùng cách dự phòng, không bao giờ làm hỏng chức năng chính.
 */
@Component
public class AiClient {
    private static final Logger log = LoggerFactory.getLogger(AiClient.class);

    public record Hit(long id, double score) {}
    public record Book(long id, String title, String author, String category, String description) {}
    public record Day(String date, long revenue) {}

    private final boolean enabled;
    private final RestClient http;

    public AiClient(@Value("${app.ai.enabled}") boolean enabled,
                    @Value("${app.ai.url}") String url,
                    @Value("${app.ai.timeout-ms}") int timeoutMs) {
        this.enabled = enabled;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(timeoutMs);
        f.setReadTimeout(Math.max(timeoutMs, 5000));   // dựng chỉ mục lần đầu có thể lâu hơn một chút
        this.http = RestClient.builder().baseUrl(url).requestFactory(f).build();
    }

    public Optional<List<Hit>> search(String query, List<Book> books, int topK) {
        return hits("/search", Map.of("query", query, "books", books, "top_k", topK));
    }

    public Optional<List<Hit>> recommend(List<Long> likedIds, List<Book> books, int topK) {
        return hits("/recommend", Map.of("liked_ids", likedIds, "books", books, "top_k", topK));
    }

    /** Trả nguyên JSON của dịch vụ AI (forecast, metrics, method, warning) để chuyển thẳng cho frontend. */
    public Optional<Map<String, Object>> forecast(List<Day> daily, int horizon) {
        if (!enabled) return Optional.empty();
        try {
            Map<String, Object> out = http.post().uri("/forecast").body(Map.of("daily", daily, "horizon", horizon))
                    .retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {});
            return Optional.ofNullable(out);
        } catch (Exception e) {
            log.warn("Không gọi được dịch vụ AI (forecast): {}", e.getMessage());
            return Optional.empty();
        }
    }

    /** Hỏi chatbot: trả JSON {intent, confidence, answer, action}. */
    public Optional<Map<String, Object>> chat(String message) {
        if (!enabled) return Optional.empty();
        try {
            Map<String, Object> out = http.post().uri("/chat").body(Map.of("message", message))
                    .retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {});
            return Optional.ofNullable(out);
        } catch (Exception e) {
            log.warn("Không gọi được dịch vụ AI (chat): {}", e.getMessage());
            return Optional.empty();
        }
    }

    public record Customer(long user_id, int recency_days, int frequency, long monetary, int views, int cart_adds) {}

    /** Phân khúc khách hàng (K-Means trên RFM). Trả nguyên JSON của dịch vụ AI. */
    public Optional<Map<String, Object>> segment(List<Customer> customers) {
        if (!enabled) return Optional.empty();
        try {
            Map<String, Object> out = http.post().uri("/segment").body(Map.of("customers", customers))
                    .retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {});
            return Optional.ofNullable(out);
        } catch (Exception e) {
            log.warn("Không gọi được dịch vụ AI (segment): {}", e.getMessage());
            return Optional.empty();
        }
    }

    /** Trạng thái dịch vụ AI cho trang quản trị: online hay không, kèm thông tin mô hình cảm xúc nếu có. */
    public Map<String, Object> status() {
        if (!enabled) return Map.of("online", false, "reason", "Đã tắt bằng app.ai.enabled=false");
        try {
            Map<String, Object> info = http.get().uri("/model-info").retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {});
            return Map.of("online", true, "model", info == null ? Map.of() : info);
        } catch (Exception e) {
            return Map.of("online", false, "reason", "Không kết nối được dịch vụ AI: " + e.getMessage());
        }
    }

    private Optional<List<Hit>> hits(String path, Object body) {
        if (!enabled) return Optional.empty();
        try {
            List<Hit> out = http.post().uri(path).body(body).retrieve().body(new ParameterizedTypeReference<List<Hit>>() {});
            return Optional.ofNullable(out);
        } catch (Exception e) {
            log.warn("Không gọi được dịch vụ AI ({}): {}", path, e.getMessage());
            return Optional.empty();
        }
    }
}
