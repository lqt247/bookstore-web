package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.dto.AuthUser;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.service.ReviewService.ReviewDto;
import vn.nlu.bookstore.service.ReviewService.ReviewRequest;
import vn.nlu.bookstore.service.ReviewService;

@RestController
@RequestMapping("/api/v1/books/{bookId}/reviews")
public class ReviewController {
    private final ReviewService service;

    public ReviewController(ReviewService service) { this.service = service; }

    @GetMapping   // công khai (SecurityConfig cho phép mọi GET /books/**)
    public ApiResponse<List<ReviewDto>> list(@PathVariable Long bookId, @RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "10") int size) {
        Page<ReviewDto> r = service.list(bookId, page, size);
        return ApiResponse.ok(r.getContent(), new ApiResponse.Meta(Math.max(page, 1), r.getSize(), r.getTotalElements()));
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReviewDto> create(@AuthenticationPrincipal AuthUser me, @PathVariable Long bookId, @Valid @RequestBody ReviewRequest req) {
        return ApiResponse.ok(service.create(me.id(), bookId, req));
    }
}
