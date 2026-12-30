package vn.nlu.bookstore.util;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Chữ ký VNPay (phiên bản 2.1.0): sắp tham số theo tên, nối thành chuỗi "tên=giá trị&..." (mã hóa URL),
 * rồi ký HMAC-SHA512 bằng khóa bí mật (vnp_HashSecret). Hàm thuần Java, không phụ thuộc Spring nên test dễ.
 */
public final class VnpayUtil {
    private VnpayUtil() {}

    public static String hmacSha512(String key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            StringBuilder sb = new StringBuilder();
            for (byte b : mac.doFinal(data.getBytes(StandardCharsets.UTF_8))) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Không tạo được chữ ký VNPay", e);
        }
    }

    /** Chuỗi tham số đã sắp xếp theo tên và mã hóa. Bỏ qua tham số rỗng và hai trường chữ ký. */
    public static String buildQuery(Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : new TreeMap<>(params).entrySet()) {
            String k = e.getKey(), v = e.getValue();
            if (v == null || v.isEmpty() || k.equals("vnp_SecureHash") || k.equals("vnp_SecureHashType")) continue;
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(k, StandardCharsets.US_ASCII)).append('=').append(URLEncoder.encode(v, StandardCharsets.US_ASCII));
        }
        return sb.toString();
    }

    /** Link chuyển khách sang cổng VNPay để thanh toán. */
    public static String paymentUrl(String payUrl, String hashSecret, Map<String, String> params) {
        String query = buildQuery(params);
        return payUrl + "?" + query + "&vnp_SecureHash=" + hmacSha512(hashSecret, query);
    }

    /** Kiểm tra dữ liệu VNPay trả về (return hoặc IPN) có đúng chữ ký không. So sánh thời gian cố định để chống dò. */
    public static boolean verify(Map<String, String> params, String hashSecret) {
        String received = params.get("vnp_SecureHash");
        if (received == null || received.isEmpty()) return false;
        String expected = hmacSha512(hashSecret, buildQuery(params));
        return MessageDigest.isEqual(expected.toLowerCase().getBytes(StandardCharsets.UTF_8), received.toLowerCase().getBytes(StandardCharsets.UTF_8));
    }
}
