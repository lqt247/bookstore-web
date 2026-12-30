package vn.nlu.bookstore;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookstoreApplicationTests {

    @Autowired MockMvc mvc;

    @Test
    void ungDungKhoiDongVaFlywayTaoBang() {
        // Nếu V1__init.sql sai cú pháp hoặc entity không khớp bảng, test này sẽ lỗi ngay khi khởi động.
    }

    @Test
    void pingTraVeDungDangChuan() throws Exception {
        mvc.perform(get("/api/v1/ping"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.status").value("ok"));
    }

    @Test
    void duongDanKhacCongKhaiBatBuocDangNhap() throws Exception {
        // Chưa đăng nhập thì mọi đường dẫn không công khai đều trả 401 dạng JSON chuẩn.
        mvc.perform(get("/api/v1/khong-co"))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }
}
