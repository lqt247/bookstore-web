package vn.nlu.bookstore.service;

import jakarta.validation.constraints.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.dto.BookDto;
import vn.nlu.bookstore.entity.Book;
import vn.nlu.bookstore.entity.Category;
import vn.nlu.bookstore.repository.BookRepository;
import vn.nlu.bookstore.repository.CategoryRepository;

@Service
@Transactional
public class AdminBookService {
    public record BookRequest(
            @NotBlank(message = "Vui lòng nhập tên sách") @Size(max = 255) String title,
            @NotBlank(message = "Vui lòng nhập tác giả") @Size(max = 255) String author,
            @NotNull(message = "Vui lòng chọn danh mục") Long categoryId,
            @Size(max = 20) String isbn,
            String description,
            @Min(value = 0, message = "Giá không âm") int price,
            @Min(0) Integer oldPrice,
            @Min(value = 0, message = "Tồn kho không âm") int stock,
            @Size(max = 500) String coverUrl,
            @Size(max = 150) String publisher,
            @Min(1000) @Max(2100) Integer publishYear,
            @Min(1) @Max(10000) Integer pages) {}

    private final BookRepository books;
    private final CategoryRepository categories;

    public AdminBookService(BookRepository books, CategoryRepository categories) { this.books = books; this.categories = categories; }

    public BookDto create(BookRequest r) {
        Book b = new Book();
        apply(b, r);
        return BookDto.from(save(b));
    }

    public BookDto update(Long id, BookRequest r) {
        Book b = books.findById(id).orElseThrow(AdminBookService::notFound);
        apply(b, r);
        return BookDto.from(save(b));
    }

    public void delete(Long id) {
        if (!books.existsById(id)) throw notFound();
        try {
            books.deleteById(id);
            books.flush();
        } catch (DataIntegrityViolationException e) {   // sách đã có trong đơn hàng thì không xóa được
            throw new ApiException(HttpStatus.CONFLICT, "BOOK_IN_USE", "Sách đã có trong đơn hàng, hãy đặt tồn kho về 0 thay vì xóa");
        }
    }

    private Book save(Book b) {
        try {
            return books.saveAndFlush(b);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "ISBN_EXISTS", "ISBN đã tồn tại");
        }
    }

    private void apply(Book b, BookRequest r) {
        Category c = categories.findById(r.categoryId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "CATEGORY_NOT_FOUND", "Danh mục không tồn tại"));
        if (r.oldPrice() != null && r.oldPrice() < r.price()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Giá gốc phải lớn hơn hoặc bằng giá bán");
        }
        b.setTitle(r.title().trim());
        b.setAuthor(r.author().trim());
        b.setCategory(c);
        b.setIsbn(r.isbn() == null || r.isbn().isBlank() ? null : r.isbn().trim());
        b.setDescription(r.description());
        b.setPrice(r.price());
        b.setOldPrice(r.oldPrice());
        b.setStock(r.stock());
        b.setCoverUrl(r.coverUrl() == null || r.coverUrl().isBlank() ? null : r.coverUrl().trim());
        b.setPublisher(r.publisher() == null || r.publisher().isBlank() ? null : r.publisher().trim());
        b.setPublishYear(r.publishYear());
        b.setPages(r.pages());
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách");
    }
}
