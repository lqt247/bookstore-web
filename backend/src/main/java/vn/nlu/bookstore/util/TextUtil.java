package vn.nlu.bookstore.util;

import java.text.Normalizer;

/** Xử lý chữ tiếng Việt dùng chung. */
public final class TextUtil {
    private TextUtil() {}

    /** "Văn học Việt Nam" -> "van-hoc-viet-nam" */
    public static String slugify(String s) {
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D');
        t = t.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        return t.isEmpty() ? "danh-muc" : t;
    }

    /** Bỏ dấu, chữ thường, bỏ mọi ký tự không phải chữ/số: "Tên sách" -> "tensach". Dùng để nhận dạng tiêu đề cột. */
    public static String key(String s) {
        String t = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D');
        return t.toLowerCase().replaceAll("[^a-z0-9]", "");
    }
}
