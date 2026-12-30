package vn.nlu.bookstore.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Mặc định: lưu vào thư mục app.upload-dir của máy chủ, phục vụ tại /uploads/**. */
@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalImageStorage implements ImageStorage {
    private final Path dir;

    public LocalImageStorage(@Value("${app.upload-dir:uploads}") String dir) {
        this.dir = Path.of(dir).toAbsolutePath().normalize();
    }

    @Override
    public String store(byte[] data, String ext) throws IOException {
        Files.createDirectories(dir);
        String name = UUID.randomUUID() + "." + ext;      // tên do máy chủ đặt, không dùng tên khách gửi (tránh ../)
        Files.write(dir.resolve(name), data);
        return ServletUriComponentsBuilder.fromCurrentContextPath().path("/uploads/").path(name).toUriString();
    }
}
