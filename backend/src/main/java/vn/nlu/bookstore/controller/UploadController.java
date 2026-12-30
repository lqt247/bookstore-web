package vn.nlu.bookstore.controller;

import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.storage.ImageStorage;

/**
 * Tải ảnh bìa sách lên (chỉ admin, vì nằm dưới /api/v1/admin). Nơi lưu do ImageStorage quyết định (app.storage.provider: local hoặc cloudinary), API không đổi.
 */
@RestController
@RequestMapping("/api/v1/admin/uploads")
public class UploadController {
    private static final long MAX_BYTES = 2L * 1024 * 1024;

    private final ImageStorage storage;

    public UploadController(ImageStorage storage) { this.storage = storage; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Map<String, String>> upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) throw bad("EMPTY_FILE", "Chưa chọn tệp");
        if (file.getSize() > MAX_BYTES) throw bad("FILE_TOO_LARGE", "Ảnh tối đa 2 MB");
        byte[] head = file.getInputStream().readNBytes(12);
        String ext = detectExtension(head);
        if (ext == null) throw bad("UNSUPPORTED_TYPE", "Chỉ nhận ảnh JPG, PNG hoặc WEBP");

        return ApiResponse.ok(Map.of("url", storage.store(file.getBytes(), ext)));
    }

    /** Nhận dạng theo nội dung tệp (không tin đuôi tên tệp). */
    static String detectExtension(byte[] h) {
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) return "jpg";
        if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') return "png";
        if (h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F' && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') return "webp";
        return null;
    }

    private static ApiException bad(String code, String msg) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, msg);
    }
}
