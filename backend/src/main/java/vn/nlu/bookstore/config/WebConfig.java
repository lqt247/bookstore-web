package vn.nlu.bookstore.config;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Phục vụ ảnh đã tải lên tại /uploads/** (công khai, chỉ đọc). */
@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final String dir;

    public WebConfig(@Value("${app.upload-dir:uploads}") String dir) { this.dir = dir; }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Path.of(dir).toAbsolutePath().normalize().toUri().toString();   // file:/.../uploads/
        registry.addResourceHandler("/uploads/**").addResourceLocations(location);
    }
}
