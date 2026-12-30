package vn.nlu.bookstore.service;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.util.CsvParser;
import vn.nlu.bookstore.util.TextUtil;
import vn.nlu.bookstore.util.Times;

/**
 * Nhập nhiều sách một lần từ file CSV (xuất từ Excel: File > Save As > CSV UTF-8).
 * Cột bắt buộc: tên sách, tác giả, danh mục, giá. Các cột còn lại tùy chọn.
 * Mỗi dòng được kiểm tra riêng: dòng sai chỉ bị bỏ qua và báo lỗi, không làm hỏng cả file.
 */
@Service
public class BookImportService {
    public static final int MAX_ROWS = 2000;

    public record RowNote(int row, String message) {}
    public record ImportResult(Long importId, int total, int created, int skipped, int failed,
                               List<RowNote> skippedRows, List<RowNote> errors) {}
    public record ImportHistory(Long id, String fileName, int total, int created, int skipped, int failed, String adminName, OffsetDateTime createdAt) {}

    private final JdbcClient jdbc;

    public BookImportService(JdbcClient jdbc) { this.jdbc = jdbc; }

    /** Đổi byte của file thành chữ; báo lỗi rõ ràng nếu file không phải UTF-8 (hay gặp khi lưu CSV thường từ Excel). */
    public static String decodeUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_ENCODING",
                    "File không phải mã hóa UTF-8. Trong Excel hãy chọn Save As > \"CSV UTF-8 (Comma delimited)\"");
        }
    }

    public ImportResult importCsv(Long adminId, String fileName, String text) {
        List<List<String>> rows = CsvParser.parse(text);
        if (rows.size() < 2) throw bad("File trống hoặc chỉ có dòng tiêu đề");
        if (rows.size() - 1 > MAX_ROWS) throw bad("Mỗi lần chỉ nhập tối đa " + MAX_ROWS + " sách, hãy chia nhỏ file");

        Map<String, Integer> col = mapHeader(rows.get(0));
        for (String need : List.of("title", "author", "category", "price")) {
            if (!col.containsKey(need)) {
                throw bad("Thiếu cột bắt buộc: " + switch (need) {
                    case "title" -> "tên sách (title)"; case "author" -> "tác giả (author)";
                    case "category" -> "danh mục (category)"; default -> "giá (price)"; });
            }
        }

        Map<String, Long> categoryCache = new HashMap<>();
        List<RowNote> skipped = new ArrayList<>(), errors = new ArrayList<>();
        int created = 0;
        for (int i = 1; i < rows.size(); i++) {
            int line = i + 1;                       // số dòng như người dùng thấy trong Excel (dòng 1 là tiêu đề)
            List<String> r = rows.get(i);
            try {
                String reason = importRow(r, col, categoryCache);
                if (reason == null) created++; else skipped.add(new RowNote(line, reason));
            } catch (ApiException e) {
                errors.add(new RowNote(line, e.getMessage()));
            } catch (DataAccessException e) {
                errors.add(new RowNote(line, "Không lưu được dòng này (dữ liệu không hợp lệ)"));
            }
        }
        int total = rows.size() - 1;
        String name = fileName == null || fileName.isBlank() ? "import.csv" : fileName.strip();
        if (name.length() > 255) name = name.substring(0, 255);
        jdbc.sql("insert into book_imports (admin_id, file_name, total_rows, created_count, skipped_count, error_count) values (:a, :f, :t, :c, :s, :e)")
                .param("a", adminId).param("f", name).param("t", total).param("c", created).param("s", skipped.size()).param("e", errors.size()).update();
        Long id = jdbc.sql("select max(id) from book_imports where admin_id = :a").param("a", adminId).query(Long.class).single();
        return new ImportResult(id, total, created, skipped.size(), errors.size(), cap(skipped), cap(errors));
    }

    public List<ImportHistory> history() {
        return jdbc.sql("""
                select i.id, i.file_name, i.total_rows, i.created_count, i.skipped_count, i.error_count, u.full_name, i.created_at
                from book_imports i join users u on u.id = i.admin_id order by i.id desc limit 20""")
                .query((rs, n) -> new ImportHistory(rs.getLong("id"), rs.getString("file_name"), rs.getInt("total_rows"),
                        rs.getInt("created_count"), rs.getInt("skipped_count"), rs.getInt("error_count"), rs.getString("full_name"),
                        Times.utc(rs.getTimestamp("created_at").toLocalDateTime()))).list();
    }

    /** Trả về null nếu đã thêm sách, hoặc lý do bỏ qua (sách đã có). Ném ApiException nếu dòng sai. */
    private String importRow(List<String> r, Map<String, Integer> col, Map<String, Long> categoryCache) {
        String title = cell(r, col, "title");
        String author = cell(r, col, "author");
        String category = cell(r, col, "category");
        if (title.isEmpty()) throw bad("Thiếu tên sách");
        if (author.isEmpty()) throw bad("Thiếu tác giả");
        if (category.isEmpty()) throw bad("Thiếu danh mục");
        if (title.length() > 255) throw bad("Tên sách dài quá 255 ký tự");
        if (author.length() > 255) throw bad("Tên tác giả dài quá 255 ký tự");
        if (category.length() > 100) throw bad("Tên danh mục dài quá 100 ký tự");

        int price = number(cell(r, col, "price"), "Giá", 1000, 50_000_000, true);
        Integer oldPrice = optionalNumber(cell(r, col, "oldprice"), "Giá gốc", 0, 100_000_000);
        if (oldPrice != null && oldPrice < price) throw bad("Giá gốc phải lớn hơn hoặc bằng giá bán");
        Integer stockOrNull = optionalNumber(cell(r, col, "stock"), "Tồn kho", 0, 100_000);
        int stock = stockOrNull == null ? 0 : stockOrNull;
        Integer year = optionalNumber(cell(r, col, "publishyear"), "Năm xuất bản", 1000, 2100);
        Integer pages = optionalNumber(cell(r, col, "pages"), "Số trang", 1, 20_000);

        String isbn = cell(r, col, "isbn").replaceAll("[^0-9Xx]", "");
        if (isbn.length() > 20) throw bad("ISBN quá dài");
        String cover = cell(r, col, "coverurl");
        if (!cover.isEmpty() && !cover.matches("(?i)^https?://\\S+$")) throw bad("Link ảnh bìa phải bắt đầu bằng http:// hoặc https://");
        if (cover.length() > 500) throw bad("Link ảnh bìa dài quá 500 ký tự");
        String publisher = cell(r, col, "publisher");
        if (publisher.length() > 150) publisher = publisher.substring(0, 150);
        String description = cell(r, col, "description");
        if (description.length() > 5000) description = description.substring(0, 5000);

        if (!isbn.isEmpty() && count("select count(*) from books where isbn = :v", isbn) > 0) return "ISBN " + isbn + " đã có trong cửa hàng";
        if (jdbc.sql("select count(*) from books where lower(title) = lower(:t) and lower(author) = lower(:a)")
                .param("t", title).param("a", author).query(Long.class).single() > 0) return "Sách \"" + title + "\" của " + author + " đã có";

        Long categoryId = categoryId(category, categoryCache);
        jdbc.sql("""
                insert into books (title, author, category_id, isbn, description, price, old_price, stock, cover_url, publisher, publish_year, pages)
                values (:title, :author, :cat, :isbn, :desc, :price, :old, :stock, :cover, :pub, :year, :pages)""")
                .param("title", title).param("author", author).param("cat", categoryId)
                .param("isbn", isbn.isEmpty() ? null : isbn).param("desc", description.isEmpty() ? null : description)
                .param("price", price).param("old", oldPrice).param("stock", stock)
                .param("cover", cover.isEmpty() ? null : cover).param("pub", publisher.isEmpty() ? null : publisher)
                .param("year", year).param("pages", pages).update();
        return null;
    }

    private long count(String sql, String v) {
        return jdbc.sql(sql).param("v", v).query(Long.class).single();
    }

    /** Tìm danh mục theo tên (không phân biệt hoa thường), chưa có thì tạo mới. */
    private Long categoryId(String name, Map<String, Long> cache) {
        String key = name.toLowerCase();
        Long cached = cache.get(key);
        if (cached != null) return cached;
        Long id = find(name);
        if (id == null) {
            try {
                jdbc.sql("insert into categories (name, slug) values (:n, :s)").param("n", name).param("s", TextUtil.slugify(name)).update();
            } catch (DuplicateKeyException e) {
                // trùng đường dẫn với danh mục khác tên (ví dụ "Kinh tế" và "Kinh te"): thêm hậu tố để khác nhau
                jdbc.sql("insert into categories (name, slug) values (:n, :s)").param("n", name)
                        .param("s", TextUtil.slugify(name) + "-" + (System.nanoTime() % 100000)).update();
            }
            id = find(name);
        }
        cache.put(key, id);
        return id;
    }

    private Long find(String name) {
        return jdbc.sql("select id from categories where lower(name) = lower(:n)").param("n", name).query(Long.class).optional().orElse(null);
    }

    private static Map<String, Integer> mapHeader(List<String> header) {
        Map<String, String> alias = new HashMap<>();
        for (String s : List.of("title", "tensach", "ten", "tieude")) alias.put(s, "title");
        for (String s : List.of("author", "tacgia")) alias.put(s, "author");
        for (String s : List.of("category", "danhmuc", "theloai")) alias.put(s, "category");
        for (String s : List.of("isbn")) alias.put(s, "isbn");
        for (String s : List.of("description", "mota", "gioithieu", "noidung")) alias.put(s, "description");
        for (String s : List.of("price", "gia", "giaban")) alias.put(s, "price");
        for (String s : List.of("oldprice", "giagoc", "giacu")) alias.put(s, "oldprice");
        for (String s : List.of("stock", "tonkho", "soluong")) alias.put(s, "stock");
        for (String s : List.of("coverurl", "cover", "anhbia", "image", "hinhanh", "anh")) alias.put(s, "coverurl");
        for (String s : List.of("publisher", "nhaxuatban", "nxb")) alias.put(s, "publisher");
        for (String s : List.of("publishyear", "namxuatban", "year", "nam")) alias.put(s, "publishyear");
        for (String s : List.of("pages", "sotrang", "pagecount")) alias.put(s, "pages");
        Map<String, Integer> col = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String k = alias.get(TextUtil.key(header.get(i)));
            if (k != null) col.putIfAbsent(k, i);
        }
        return col;
    }

    private static String cell(List<String> r, Map<String, Integer> col, String key) {
        Integer i = col.get(key);
        return i == null || i >= r.size() ? "" : r.get(i).strip();
    }

    /** "79.000", "79,000đ", "79000" đều là 79000. */
    private static Integer parseDigits(String raw, String label) {
        String d = raw.replaceAll("[^0-9]", "");
        if (d.isEmpty() || d.length() > 9) throw bad(label + " không hợp lệ: \"" + raw + "\"");
        return Integer.parseInt(d);
    }

    private static int number(String raw, String label, int min, int max, boolean required) {
        if (raw.isEmpty()) throw bad("Thiếu " + label.toLowerCase());
        int v = parseDigits(raw, label);
        if (v < min || v > max) throw bad(label + " phải từ " + min + " đến " + max);
        return v;
    }

    private static Integer optionalNumber(String raw, String label, int min, int max) {
        if (raw.isEmpty()) return null;
        return number(raw, label, min, max, false);
    }

    private static <T> List<T> cap(List<T> l) { return l.size() > 50 ? new ArrayList<>(l.subList(0, 50)) : l; }

    private static ApiException bad(String msg) { return new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_ROW_INVALID", msg); }
}
