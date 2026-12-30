package vn.nlu.bookstore.controller;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.dto.BookDto;
import vn.nlu.bookstore.dto.CategoryDto;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import vn.nlu.bookstore.dto.AuthUser;
import vn.nlu.bookstore.service.BookService;
import vn.nlu.bookstore.service.EventService;

@RestController
@RequestMapping("/api/v1")
public class BookController {
    private final BookService service;
    private final EventService events;

    public BookController(BookService service, EventService events) {
        this.service = service;
        this.events = events;
    }

    /** GET /api/v1/books?q=&category=van-hoc&sort=price_asc|price_desc|rating|newest&page=1&size=12 */
    @GetMapping("/books")
    public ApiResponse<List<BookDto>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "12") int size) {
        Page<BookDto> result = service.search(q, category, sort, page, size);
        return ApiResponse.ok(result.getContent(),
                new ApiResponse.Meta(page < 1 ? 1 : page, result.getSize(), result.getTotalElements()));
    }

    @GetMapping("/books/{id}")
    public ApiResponse<BookDto> detail(@PathVariable Long id, @AuthenticationPrincipal AuthUser me) {
        BookDto dto = service.getById(id);
        events.record(me == null ? null : me.id(), id, EventService.VIEW);
        return ApiResponse.ok(dto);
    }

    /** Sách tương tự cho trang chi tiết. GET /api/v1/books/{id}/similar?limit=4 */
    @GetMapping("/books/{id}/similar")
    public ApiResponse<List<BookDto>> similar(@PathVariable Long id, @RequestParam(defaultValue = "4") int limit) {
        return ApiResponse.ok(service.similar(id, limit));
    }

    @GetMapping("/categories")
    public ApiResponse<List<CategoryDto>> categories() {
        return ApiResponse.ok(service.listCategories());
    }
}
