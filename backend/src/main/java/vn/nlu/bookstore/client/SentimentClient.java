package vn.nlu.bookstore.client;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Gọi dịch vụ AI (FastAPI) để phân loại cảm xúc một đánh giá.
 * Nguyên tắc: AI chỉ là "phụ". Dịch vụ AI tắt, chậm hay lỗi thì trả rỗng và đánh giá vẫn được lưu bình thường.
 */
@Component
public class SentimentClient {
    private static final Logger log = LoggerFactory.getLogger(SentimentClient.class);

    public record Result(String label, BigDecimal score) {}

    private final boolean enabled;
    private final RestClient http;

    public SentimentClient(@Value("${app.ai.enabled}") boolean enabled,
                           @Value("${app.ai.url}") String url,
                           @Value("${app.ai.timeout-ms}") int timeoutMs) {
        this.enabled = enabled;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(timeoutMs);
        f.setReadTimeout(timeoutMs);
        this.http = RestClient.builder().baseUrl(url).requestFactory(f).build();
    }

    @SuppressWarnings("unchecked")
    public Optional<Result> classify(String text) {
        if (!enabled || text == null || text.isBlank()) return Optional.empty();
        try {
            Map<String, Object> body = http.post().uri("/sentiment").body(Map.of("text", text)).retrieve().body(Map.class);
            if (body == null || body.get("label") == null) return Optional.empty();
            String label = String.valueOf(body.get("label")).trim().toUpperCase();
            if (!label.equals("POSITIVE") && !label.equals("NEUTRAL") && !label.equals("NEGATIVE")) return Optional.empty();   // khớp ràng buộc CHECK của bảng reviews
            BigDecimal score = new BigDecimal(String.valueOf(body.get("score"))).setScale(3, RoundingMode.HALF_UP);
            return Optional.of(new Result(label, score));
        } catch (Exception e) {
            log.warn("Không gọi được dịch vụ AI, bỏ qua phân loại cảm xúc: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
