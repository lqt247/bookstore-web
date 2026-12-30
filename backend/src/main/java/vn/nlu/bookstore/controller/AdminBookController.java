package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.nlu.bookstore.dto.AuthUser;
import vn.nlu.bookstore.service.BookImportService;
import vn.nlu.bookstore.service.AdminBookService.BookRequest;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.dto.BookDto;
import vn.nlu.bookstore.service.AdminBookService;

@RestController
@RequestMapping("/api/v1/admin/books")
public class AdminBookController {
    private final AdminBookService service;
    private final BookImportService importer;

    public AdminBookController(AdminBookService service, BookImportService importer) { this.service = service; this.importer = importer; }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<BookDto> create(@Valid @RequestBody BookRequest req) { return ApiResponse.ok(service.create(req)); }

    @PutMapping("/{id}")
    public ApiResponse<BookDto> update(@PathVariable Long id, @Valid @RequestBody BookRequest req) { return ApiResponse.ok(service.update(id, req)); }

    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) { service.delete(id); }

    /** Nhập nhiều sách từ file CSV (cột: title, author, category, price, ... xem README). */
    @PostMapping("/import")
    public ApiResponse<BookImportService.ImportResult> importCsv(@AuthenticationPrincipal AuthUser admin, @RequestParam("file") MultipartFile file) throws java.io.IOException {
        if (file.isEmpty()) throw new vn.nlu.bookstore.exception.ApiException(HttpStatus.BAD_REQUEST, "EMPTY_FILE", "Chưa chọn file");
        String text = BookImportService.decodeUtf8(file.getBytes());
        return ApiResponse.ok(importer.importCsv(admin.id(), file.getOriginalFilename(), text));
    }

    /** 20 lần nhập gần nhất. */
    @GetMapping("/imports")
    public ApiResponse<List<BookImportService.ImportHistory>> imports() { return ApiResponse.ok(importer.history()); }
}
