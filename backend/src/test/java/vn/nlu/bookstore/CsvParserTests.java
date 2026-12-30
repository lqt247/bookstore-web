package vn.nlu.bookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import vn.nlu.bookstore.util.CsvParser;
import vn.nlu.bookstore.util.TextUtil;

/** Test thuần Java cho phần đọc CSV, không cần Spring. */
class CsvParserTests {
    @Test
    void docDauPhayVaNgoacKep() {
        var rows = CsvParser.parse("a,b,c\n1,\"x, y\",\"nói \"\"hay\"\"\"\n");
        assertEquals(List.of("a", "b", "c"), rows.get(0));
        assertEquals(List.of("1", "x, y", "nói \"hay\""), rows.get(1));
    }

    @Test
    void oCoXuongDongVaCRLF() {
        var rows = CsvParser.parse("t,m\r\nSách,\"dòng 1\ndòng 2\"\r\n\r\nSách 2,ok");
        assertEquals(3, rows.size());                         // dòng trống bị bỏ qua
        assertEquals("dòng 1\ndòng 2", rows.get(1).get(1));
        assertEquals("ok", rows.get(2).get(1));
    }

    @Test
    void tuNhanDauChamPhayCuaExcelTiengViet() {
        var rows = CsvParser.parse("\uFEFFtên sách;giá\nĐắc nhân tâm;86.000\n");
        assertEquals(List.of("tên sách", "giá"), rows.get(0));  // BOM đã được bỏ
        assertEquals("86.000", rows.get(1).get(1));
    }

    @Test
    void nhanDangTieuDeCotKhongDau() {
        assertEquals("tensach", TextUtil.key("Tên sách"));
        assertEquals("giagoc", TextUtil.key("Giá gốc"));
        assertEquals("coverurl", TextUtil.key("cover_url"));
        assertEquals("van-hoc-viet-nam", TextUtil.slugify("Văn học Việt Nam"));
    }
}
