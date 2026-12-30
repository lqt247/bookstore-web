package vn.nlu.bookstore.service;

import java.util.Collection;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.repository.BookRepository;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.util.Times;

/** Giỏ hàng lưu trên server (bảng cart_items, khóa chính user_id + book_id) để đồng bộ giữa các thiết bị. */
@Service
@Transactional
public class CartService {
    public record CartItemDto(Long bookId, int quantity, String title, String author, int price, int stock, String coverUrl) {}

    private final JdbcClient jdbc;
    private final BookRepository books;

    private final EventService events;

    public CartService(JdbcClient jdbc, BookRepository books, EventService events) { this.jdbc = jdbc; this.books = books; this.events = events; }

    @Transactional(readOnly = true)
    public List<CartItemDto> list(Long userId) {
        return jdbc.sql("""
                select b.id as book_id, ci.quantity, b.title, b.author, b.price, b.stock, b.cover_url
                from cart_items ci join books b on b.id = ci.book_id
                where ci.user_id = :u order by ci.updated_at desc, b.id""")
                .param("u", userId)
                .query((rs, i) -> new CartItemDto(rs.getLong("book_id"), rs.getInt("quantity"), rs.getString("title"),
                        rs.getString("author"), rs.getInt("price"), rs.getInt("stock"), rs.getString("cover_url")))
                .list();
    }

    /** Đặt số lượng một sách trong giỏ (chưa có thì thêm mới). */
    public List<CartItemDto> setQuantity(Long userId, Long bookId, int quantity) {
        int updated = jdbc.sql("update cart_items set quantity = :q, updated_at = :t where user_id = :u and book_id = :b")
                .param("q", quantity).param("t", Times.nowUtc()).param("u", userId).param("b", bookId).update();
        if (updated == 0) {
            if (!books.existsById(bookId)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách");
            }
            jdbc.sql("insert into cart_items (user_id, book_id, quantity, updated_at) values (:u, :b, :q, :t)")
                    .param("u", userId).param("b", bookId).param("q", quantity).param("t", Times.nowUtc()).update();
            events.record(userId, bookId, EventService.ADD_TO_CART);
        }
        return list(userId);
    }

    public List<CartItemDto> remove(Long userId, Long bookId) {
        jdbc.sql("delete from cart_items where user_id = :u and book_id = :b").param("u", userId).param("b", bookId).update();
        return list(userId);
    }

    public void clear(Long userId) {
        jdbc.sql("delete from cart_items where user_id = :u").param("u", userId).update();
    }

    /** Dùng sau khi đặt hàng: bỏ các sách đã mua khỏi giỏ. */
    public void removeBooks(Long userId, Collection<Long> bookIds) {
        if (bookIds.isEmpty()) return;
        jdbc.sql("delete from cart_items where user_id = :u and book_id in (:ids)").param("u", userId).param("ids", bookIds).update();
    }
}
