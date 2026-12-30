package vn.nlu.bookstore.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Chạy trên H2 với dữ liệu mẫu từ V2__seed_sample_books.sql (12 sách, 6 danh mục). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookApiTests {

    @Autowired MockMvc mvc;

    @Test
    void danhSachMacDinhCoPhanTrang() throws Exception {
        mvc.perform(get("/api/v1/books"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.length()").value(12))
           .andExpect(jsonPath("$.meta.total").value(12))
           .andExpect(jsonPath("$.meta.page").value(1))
           .andExpect(jsonPath("$.data[0].id").value(12));   // newest: id lớn nhất trước
    }

    @Test
    void phanTrangTheoSize() throws Exception {
        mvc.perform(get("/api/v1/books?page=2&size=5"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.length()").value(5))
           .andExpect(jsonPath("$.meta.page").value(2))
           .andExpect(jsonPath("$.meta.total").value(12));
    }

    @Test
    void locTheoDanhMuc() throws Exception {
        mvc.perform(get("/api/v1/books?category=van-hoc"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.meta.total").value(3))
           .andExpect(jsonPath("$.data[0].category").value("Văn học"));
    }

    @Test
    void timTheoTenKhongPhanBietHoaThuong() throws Exception {
        mvc.perform(get("/api/v1/books?q=SAPIENS"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.meta.total").value(1))
           .andExpect(jsonPath("$.data[0].title").value("Sapiens"));
    }

    @Test
    void sapXepGiaTangDan() throws Exception {
        mvc.perform(get("/api/v1/books?sort=price_asc"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data[0].price").value(65000));
    }

    @Test
    void chiTietSach() throws Exception {
        mvc.perform(get("/api/v1/books/1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.title").value("Nhà giả kim"))
           .andExpect(jsonPath("$.data.categorySlug").value("van-hoc"));
    }

    @Test
    void sachKhongTonTaiTraLoi404() throws Exception {
        mvc.perform(get("/api/v1/books/9999"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.error.code").value("BOOK_NOT_FOUND"));
    }

    @Test
    void sachTuongTuLuonDuSoLuongVaKhongTrungChinNo() throws Exception {
        // Dữ liệu mẫu chưa có book_similarities nên đi đường bù: cùng danh mục rồi sách điểm cao nhất.
        mvc.perform(get("/api/v1/books/1/similar?limit=4"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.length()").value(4))
           .andExpect(jsonPath("$.data[?(@.id == 1)]").isEmpty());
        mvc.perform(get("/api/v1/books/9999/similar")).andExpect(status().isNotFound());
    }

    @Test
    void danhSachDanhMuc() throws Exception {
        mvc.perform(get("/api/v1/categories"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.length()").value(6));
    }
}
