package vn.nlu.bookstore.service;

import java.text.NumberFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import vn.nlu.bookstore.client.AiClient;
import vn.nlu.bookstore.dto.BookDto;

/** Chatbot hỏi đáp cho khách. Dịch vụ AI nhận diện ý định; ở đây điền số liệu thật của shop và tìm sách khi khách hỏi về sách. */
@Service
public class ChatService {
    public static final String OFFLINE = "Trợ lý tự động đang tạm nghỉ. Bạn có thể xem mục Sách, Đơn hàng hoặc gửi tin ở trang Liên hệ nhé.";

    private final AiClient ai;
    private final AiCatalogService catalog;
    private final int shippingFee;

    public ChatService(AiClient ai, AiCatalogService catalog, @Value("${app.shipping-fee}") int shippingFee) {
        this.ai = ai; this.catalog = catalog; this.shippingFee = shippingFee;
    }

    public Map<String, Object> ask(String message) {
        Map<String, Object> out = new LinkedHashMap<>();
        var res = ai.chat(message.trim());
        if (res.isEmpty()) {
            out.put("intent", "offline"); out.put("confidence", 0); out.put("answer", OFFLINE); out.put("books", List.of());
            return out;
        }
        Map<String, Object> r = res.get();
        String answer = String.valueOf(r.get("answer"))
                .replace("{shipping_fee}", NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(shippingFee) + "đ");
        List<BookDto> books = List.of();
        if ("search".equals(r.get("action"))) {
            books = catalog.semanticSearch(message, 4);
            answer = books.isEmpty() ? "Mình chưa tìm thấy sách phù hợp, bạn thử mô tả khác hoặc dùng ô tìm kiếm nhé."
                    : "Mình tìm được vài cuốn có thể hợp với bạn:";
        }
        out.put("intent", r.get("intent")); out.put("confidence", r.get("confidence")); out.put("answer", answer); out.put("books", books);
        return out;
    }
}
