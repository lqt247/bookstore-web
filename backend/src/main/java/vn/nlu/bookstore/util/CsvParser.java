package vn.nlu.bookstore.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Đọc file CSV (RFC 4180): ô đặt trong dấu ngoặc kép có thể chứa dấu phẩy, xuống dòng và "" (một dấu ngoặc kép).
 * Tự nhận dấu phân cách "," hoặc ";" (Excel bản tiếng Việt lưu CSV bằng dấu chấm phẩy) và bỏ BOM đầu file.
 */
public final class CsvParser {
    private CsvParser() {}

    public static List<List<String>> parse(String text) {
        if (text == null) return List.of();
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') text = text.substring(1);
        char sep = detectSeparator(text);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') { cell.append('"'); i++; }
                    else quoted = false;
                } else cell.append(c);
            } else if (c == '"' && cell.length() == 0) {
                quoted = true;
            } else if (c == sep) {
                row.add(cell.toString()); cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString()); cell.setLength(0);
                addIfNotBlank(rows, row);
                row = new ArrayList<>();
            } else cell.append(c);
        }
        if (cell.length() > 0 || !row.isEmpty()) { row.add(cell.toString()); addIfNotBlank(rows, row); }
        return rows;
    }

    private static void addIfNotBlank(List<List<String>> rows, List<String> row) {
        if (row.stream().anyMatch(v -> !v.isBlank())) rows.add(row);
    }

    /** Đếm dấu phẩy và chấm phẩy ở dòng đầu (ngoài ngoặc kép): dấu nào nhiều hơn là dấu phân cách. */
    private static char detectSeparator(String text) {
        int commas = 0, semis = 0;
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') quoted = !quoted;
            else if (!quoted) {
                if (c == '\n' || c == '\r') break;
                if (c == ',') commas++;
                else if (c == ';') semis++;
            }
        }
        return semis > commas ? ';' : ',';
    }
}
