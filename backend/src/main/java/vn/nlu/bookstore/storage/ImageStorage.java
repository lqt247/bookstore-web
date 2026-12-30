package vn.nlu.bookstore.storage;

import java.io.IOException;

/**
 * Nơi lưu ảnh tải lên. Đổi nơi lưu bằng cấu hình app.storage.provider (local | cloudinary), không phải sửa controller.
 * Muốn thêm nơi lưu khác (S3, Cloudflare R2...) chỉ cần viết thêm một class implements interface này.
 */
public interface ImageStorage {
    /** Lưu ảnh và trả về URL công khai để lưu vào books.cover_url. ext là jpg, png hoặc webp. */
    String store(byte[] data, String ext) throws IOException;
}
