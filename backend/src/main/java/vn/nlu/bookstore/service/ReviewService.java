package vn.nlu.bookstore.service;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.client.SentimentClient;
import vn.nlu.bookstore.entity.User;
import vn.nlu.bookstore.repository.UserRepository;
import vn.nlu.bookstore.entity.Book;
import vn.nlu.bookstore.repository.BookRepository;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.repository.OrderItemRepository;
import vn.nlu.bookstore.enums.OrderStatus;
import vn.nlu.bookstore.entity.Review;
import vn.nlu.bookstore.repository.ReviewRepository;

@Service
@Transactional
public class ReviewService {
    public record ReviewRequest(@Min(value = 1, message = "Chọn từ 1 đến 5 sao") @Max(value = 5, message = "Chọn từ 1 đến 5 sao") int rating,
                                @Size(max = 2000, message = "Tối đa 2000 ký tự") String content) {}

    /** Tên field khớp frontend: name, stars, text, sentiment. */
    public record ReviewDto(Long id, String name, int stars, String text, String sentiment, OffsetDateTime createdAt) {}

    private final ReviewRepository reviews;
    private final BookRepository books;
    private final UserRepository users;
    private final OrderItemRepository orderItems;
    private final SentimentClient sentiment;

    public ReviewService(ReviewRepository reviews, BookRepository books, UserRepository users, OrderItemRepository orderItems,
                         SentimentClient sentiment) {
        this.reviews = reviews; this.books = books; this.users = users; this.orderItems = orderItems; this.sentiment = sentiment;
    }

    @Transactional(readOnly = true)
    public Page<ReviewDto> list(Long bookId, int page, int size) {
        if (!books.existsById(bookId)) throw bookNotFound();
        Page<Review> rs = reviews.findByBookId(bookId,
                PageRequest.of(Math.max(page, 1) - 1, Math.min(Math.max(size, 1), 50), Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        Map<Long, String> names = users.findAllById(rs.stream().map(Review::getUserId).toList()).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName, (a, b) -> a));
        return rs.map(r -> new ReviewDto(r.getId(), names.getOrDefault(r.getUserId(), "Ẩn danh"), r.getRating(),
                r.getContent(), r.getSentiment(), Times.utc(r.getCreatedAt())));
    }

    /** Chỉ người đã nhận hàng (đơn COMPLETED có sách này) mới được đánh giá, mỗi người một lần cho mỗi sách. */
    public ReviewDto create(Long userId, Long bookId, ReviewRequest req) {
        books.findById(bookId).orElseThrow(ReviewService::bookNotFound);
        if (!orderItems.hasPurchased(userId, bookId, OrderStatus.COMPLETED)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_PURCHASED", "Bạn cần mua và nhận sách này trước khi đánh giá");
        }
        if (reviews.existsByUserIdAndBookId(userId, bookId)) {
            throw new ApiException(HttpStatus.CONFLICT, "REVIEW_EXISTS", "Bạn đã đánh giá sách này rồi");
        }
        Review r = new Review();
        r.setUserId(userId);
        r.setBookId(bookId);
        r.setRating(req.rating());
        r.setContent(req.content() == null || req.content().isBlank() ? null : req.content().trim());
        // Nhờ dịch vụ AI gắn nhãn cảm xúc cho nội dung chữ. AI lỗi thì để trống, không ảnh hưởng việc lưu đánh giá.
        if (r.getContent() != null) {
            sentiment.classify(r.getContent()).ifPresent(res -> { r.setSentiment(res.label()); r.setSentimentScore(res.score()); });
        }
        reviews.save(r);

        // Cộng vào điểm trung bình bằng một câu UPDATE nguyên tử, không bị ghi đè khi có nhiều đánh giá cùng lúc.
        books.addRating(bookId, req.rating());

        String name = users.findById(userId).map(User::getFullName).orElse("Ẩn danh");
        return new ReviewDto(r.getId(), name, r.getRating(), r.getContent(), r.getSentiment(), Times.utc(r.getCreatedAt()));
    }

    private static ApiException bookNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách");
    }
}
