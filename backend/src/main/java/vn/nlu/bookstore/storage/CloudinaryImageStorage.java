package vn.nlu.bookstore.storage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Lưu ảnh lên Cloudinary bằng REST API có chữ ký (không cần thêm thư viện).
 * Bật bằng app.storage.provider=cloudinary và điền cloud-name, api-key, api-secret (xem application-local.yml.example).
 * Tài liệu: cloudinary.com/documentation/image_upload_api_reference (upload có chữ ký).
 */
@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "cloudinary")
public class CloudinaryImageStorage implements ImageStorage {
    private final String cloudName, apiKey, apiSecret, folder;
    private final RestClient http;

    public CloudinaryImageStorage(@Value("${app.storage.cloudinary.cloud-name:}") String cloudName,
                                  @Value("${app.storage.cloudinary.api-key:}") String apiKey,
                                  @Value("${app.storage.cloudinary.api-secret:}") String apiSecret,
                                  @Value("${app.storage.cloudinary.folder:bookstore/covers}") String folder) {
        if (cloudName.isBlank() || apiKey.isBlank() || apiSecret.isBlank()) {
            throw new IllegalStateException("app.storage.provider=cloudinary nhưng thiếu cloud-name / api-key / api-secret");
        }
        this.cloudName = cloudName; this.apiKey = apiKey; this.apiSecret = apiSecret; this.folder = folder;
        this.http = RestClient.builder().baseUrl("https://api.cloudinary.com").build();
    }

    /** Chữ ký = SHA-1 của các tham số (trừ file, api_key) sắp theo thứ tự chữ cái, nối bằng &, cộng api_secret. */
    public static String sign(String folder, long timestamp, String apiSecret) {
        return sha1Hex("folder=" + folder + "&timestamp=" + timestamp + apiSecret);
    }

    public static String sha1Hex(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String store(byte[] data, String ext) throws IOException {
        long ts = System.currentTimeMillis() / 1000;
        String filename = UUID.randomUUID() + "." + ext;
        var body = new LinkedMultiValueMap<String, Object>();
        body.add("file", new ByteArrayResource(data) {
            @Override public String getFilename() { return filename; }
        });
        body.add("api_key", apiKey);
        body.add("timestamp", String.valueOf(ts));
        body.add("folder", folder);
        body.add("signature", sign(folder, ts, apiSecret));
        try {
            Map<String, Object> res = http.post().uri("/v1_1/{cloud}/image/upload", cloudName)
                    .contentType(MediaType.MULTIPART_FORM_DATA).body(body)
                    .retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {});
            Object url = res == null ? null : res.get("secure_url");
            if (url == null) throw new IOException("Cloudinary không trả về secure_url");
            return url.toString();
        } catch (RuntimeException e) {
            throw new IOException("Tải ảnh lên Cloudinary thất bại: " + e.getMessage(), e);
        }
    }
}
