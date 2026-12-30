package vn.nlu.bookstore.service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.entity.Book;
import vn.nlu.bookstore.dto.BookDto;
import vn.nlu.bookstore.repository.BookRepository;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.util.Times;

@Service
@Transactional
public class FavoriteService {
    private final JdbcClient jdbc;
    private final BookRepository books;

    private final EventService events;

    public FavoriteService(JdbcClient jdbc, BookRepository books, EventService events) { this.jdbc = jdbc; this.books = books; this.events = events; }

    @Transactional(readOnly = true)
    public List<BookDto> list(Long userId) {
        List<Long> ids = jdbc.sql("select book_id from favorites where user_id = :u order by created_at desc, book_id desc")
                .param("u", userId).query(Long.class).list();
        Map<Long, Book> byId = books.findAllById(ids).stream().collect(Collectors.toMap(Book::getId, Function.identity()));
        return ids.stream().map(byId::get).filter(b -> b != null).map(BookDto::from).toList();   // giữ thứ tự mới thêm trước
    }

    /** Thêm yêu thích. Thêm lần hai không báo lỗi (idempotent). */
    public void add(Long userId, Long bookId) {
        if (!books.existsById(bookId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách");
        }
        int exists = jdbc.sql("select count(*) from favorites where user_id = :u and book_id = :b")
                .param("u", userId).param("b", bookId).query(Integer.class).single();
        if (exists == 0) {
            jdbc.sql("insert into favorites (user_id, book_id, created_at) values (:u, :b, :t)")
                    .param("u", userId).param("b", bookId).param("t", Times.nowUtc()).update();
            events.record(userId, bookId, EventService.FAVORITE);
        }
    }

    public void remove(Long userId, Long bookId) {
        jdbc.sql("delete from favorites where user_id = :u and book_id = :b").param("u", userId).param("b", bookId).update();
    }
}
