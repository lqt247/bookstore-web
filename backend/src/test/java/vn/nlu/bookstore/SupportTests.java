package vn.nlu.bookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import vn.nlu.bookstore.enums.OtpPurpose;
import vn.nlu.bookstore.service.OtpSender;

/** Liên hệ hỗ trợ, quản trị đánh giá, và các endpoint AI chạy ở chế độ dự phòng (dịch vụ AI tắt trong test). */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:support;MODE=MySQL;DB_CLOSE_DELAY=-1", "app.upload-dir=target/test-uploads"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SupportTests.CaptureConfig.class)
class SupportTests {

    static class CapturingOtpSender implements OtpSender {
        volatile String last;
        @Override public void send(String email, String code, OtpPurpose purpose) { last = code; }
    }

    @TestConfiguration
    static class CaptureConfig {
        @Bean @Primary CapturingOtpSender capturingOtpSender() { return new CapturingOtpSender(); }
    }

    @Autowired MockMvc mvc;
    @Autowired CapturingOtpSender otp;

    private String call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder b, String token, String json, int expected) throws Exception {
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (json != null) b.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(b).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
    }

    private String userToken() throws Exception {
        String mail = "u" + UUID.randomUUID().toString().substring(0, 8) + "@test.vn";
        call(post("/api/v1/auth/register"), null, """
                {"name":"Người Thử","email":"%s","password":"Abcd1234"}""".formatted(mail), 201);
        String res = call(post("/api/v1/auth/verify"), null, """
                {"email":"%s","code":"%s"}""".formatted(mail, otp.last), 200);
        return JsonPath.read(res, "$.data.token");
    }

    private String adminToken() throws Exception {
        String res = call(post("/api/v1/auth/login"), null, """
                {"email":"admin@bookstore.local","password":"Admin1234"}""", 200);
        return JsonPath.read(res, "$.data.token");
    }

    @Test
    void khachGuiLienHeKhongCanDangNhapVaAdminXemDuoc() throws Exception {
        String subject = "Hỏi về đơn " + UUID.randomUUID().toString().substring(0, 6);
        call(post("/api/v1/contact"), null, """
                {"name":"Khách","email":"khach@example.com","subject":"%s","message":"Đơn của tôi bao giờ giao?"}""".formatted(subject), 201);

        call(get("/api/v1/admin/contact"), null, null, 401);
        call(get("/api/v1/admin/contact"), userToken(), null, 403);

        String admin = adminToken();
        String list = call(get("/api/v1/admin/contact?status=NEW"), admin, null, 200);
        assertTrue(list.contains(subject));
        java.util.List<Integer> ids = JsonPath.read(list, "$.data[?(@.subject=='" + subject + "')].id");
        int id = ids.get(0);
        call(patch("/api/v1/admin/contact/" + id + "/status"), admin, "{\"status\":\"DONE\"}", 200);
        assertTrue(!call(get("/api/v1/admin/contact?status=NEW"), admin, null, 200).contains(subject));
    }

    @Test
    void lienHeSaiDinhDangBiTuChoi() throws Exception {
        call(post("/api/v1/contact"), null, """
                {"name":"A","email":"khong-phai-email","subject":"x","message":"y"}""", 400);
    }

    @Test
    void adminXemDanhSachDanhGiaCoPhanTrang() throws Exception {
        call(get("/api/v1/admin/reviews"), userToken(), null, 403);
        String res = call(get("/api/v1/admin/reviews?sentiment=NEGATIVE&page=1&size=5"), adminToken(), null, 200);
        assertEquals(0, ((java.util.List<?>) JsonPath.read(res, "$.data")).size());
        assertEquals(1, (int) JsonPath.read(res, "$.meta.page"));
        call(delete("/api/v1/admin/reviews/999999"), adminToken(), null, 404);
    }

    @Test
    void timTheoYNghiaQuayVeTimTheoChuKhiAiTat() throws Exception {
        String res = call(get("/api/v1/books/semantic?q=sapiens"), null, null, 200);
        assertTrue(((java.util.List<?>) JsonPath.read(res, "$.data")).size() >= 1);
        call(get("/api/v1/books/semantic"), null, null, 400);          // thiếu q
        call(get("/api/v1/books/semantic").param("q", "   "), null, null, 400);    // q toàn dấu cách
    }

    @Test
    void goiYChoToiCanDangNhapVaCoDuPhong() throws Exception {
        call(get("/api/v1/me/recommendations"), null, null, 401);
        String res = call(get("/api/v1/me/recommendations?limit=3"), userToken(), null, 200);
        assertEquals(3, ((java.util.List<?>) JsonPath.read(res, "$.data")).size());   // chưa có lịch sử: sách điểm cao nhất
    }

    @Test
    void trangThaiAiVaDuBaoChiDanhChoAdmin() throws Exception {
        call(get("/api/v1/admin/ai/status"), userToken(), null, 403);
        String st = call(get("/api/v1/admin/ai/status"), adminToken(), null, 200);
        assertEquals(false, JsonPath.read(st, "$.data.online"));
        call(get("/api/v1/admin/forecast"), adminToken(), null, 503);   // AI tắt, chưa có đơn hoàn thành
        call(get("/api/v1/admin/ai/customers"), userToken(), null, 403);
        call(get("/api/v1/admin/ai/customers"), adminToken(), null, 503);   // AI tắt: câu SQL RFM vẫn chạy được trên H2, chỉ bước gọi AI trả 503
    }

    @Test
    void adminQuanLyDanhMucVaXemBaoCaoNhanh() throws Exception {
        String admin = adminToken();
        call(get("/api/v1/admin/categories"), userToken(), null, 403);

        String name = "Danh mục thử " + UUID.randomUUID().toString().substring(0, 6);
        String created = call(post("/api/v1/admin/categories"), admin, "{\"name\":\"" + name + "\"}", 201);
        long id = ((Number) JsonPath.read(created, "$.data.id")).longValue();
        assertTrue(((String) JsonPath.read(created, "$.data.slug")).startsWith("danh-muc-thu-"));
        call(post("/api/v1/admin/categories"), admin, "{\"name\":\"" + name + "\"}", 409);   // trùng tên
        call(post("/api/v1/admin/categories"), admin, "{\"name\":\" \"}", 400);              // tên trống
        call(put("/api/v1/admin/categories/" + id), admin, "{\"name\":\"" + name + " (đổi)\"}", 200);
        call(delete("/api/v1/admin/categories/" + id), admin, null, 200);
        call(delete("/api/v1/admin/categories/" + id), admin, null, 404);

        // danh mục đang có sách thì không xóa được
        String list = call(get("/api/v1/admin/categories"), admin, null, 200);
        java.util.List<Integer> counts = JsonPath.read(list, "$.data[*].bookCount");
        java.util.List<Integer> ids = JsonPath.read(list, "$.data[*].id");
        long used = ids.get(counts.indexOf(counts.stream().filter(c -> c > 0).findFirst().orElseThrow()));
        call(delete("/api/v1/admin/categories/" + used), admin, null, 409);

        call(get("/api/v1/admin/books/low-stock?threshold=100000"), admin, null, 200);
        String top = call(get("/api/v1/admin/stats/top-books?limit=3"), admin, null, 200);
        assertTrue(((java.util.List<?>) JsonPath.read(top, "$.data")).size() <= 3);
    }

    @Test
    void adminXuatDonHangRaCsv() throws Exception {
        var res = mvc.perform(get("/api/v1/admin/orders/export").header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertTrue(res.getContentType().startsWith("text/csv"));
        assertTrue(res.getContentAsString(java.nio.charset.StandardCharsets.UTF_8).contains("Ma don"));
        call(get("/api/v1/admin/orders/export"), userToken(), null, 403);
    }

    @Test
    void adminXemBieuDoThangChiTietNguoiDungVaChinhTonKho() throws Exception {
        String admin = adminToken();
        String m = call(get("/api/v1/admin/stats/monthly?months=3"), admin, null, 200);
        assertEquals(3, ((java.util.List<?>) JsonPath.read(m, "$.data")).size());           // tháng trống vẫn có dòng với 0
        call(get("/api/v1/admin/stats/by-category"), admin, null, 200);
        call(get("/api/v1/admin/stats/monthly"), userToken(), null, 403);

        String users = call(get("/api/v1/admin/users"), admin, null, 200);
        long uid = ((Number) JsonPath.read(users, "$.data[0].id")).longValue();
        String d = call(get("/api/v1/admin/users/" + uid), admin, null, 200);
        assertTrue(((Number) JsonPath.read(d, "$.data.orderCount")).longValue() >= 0);
        call(get("/api/v1/admin/users/999999"), admin, null, 404);

        String books = call(get("/api/v1/books?size=1"), null, null, 200);
        long bid = ((Number) JsonPath.read(books, "$.data[0].id")).longValue();
        int before = JsonPath.read(books, "$.data[0].stock");
        String r = call(patch("/api/v1/admin/books/" + bid + "/stock"), admin, "{\"delta\":5}", 200);
        assertEquals(before + 5, (int) JsonPath.read(r, "$.data.stock"));
        call(patch("/api/v1/admin/books/" + bid + "/stock"), admin, "{\"delta\":-100000}", 400);   // không cho âm
        call(patch("/api/v1/admin/books/999999/stock"), admin, "{\"delta\":1}", 404);
    }

    @Test
    void adminTaiAnhBiaLenVaAnhPhucVuCongKhai() throws Exception {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        var file = new org.springframework.mock.web.MockMultipartFile("file", "bia.png", "image/png", png);
        call(multipart("/api/v1/admin/uploads").file(file), null, null, 401);
        call(multipart("/api/v1/admin/uploads").file(file), userToken(), null, 403);

        var req = multipart("/api/v1/admin/uploads").file(file).header("Authorization", "Bearer " + adminToken());
        String res = mvc.perform(req).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(res, "$.data.url");
        assertTrue(url.endsWith(".png"));
        mvc.perform(get(url.substring(url.indexOf("/uploads/")))).andExpect(status().isOk());   // ai cũng xem được, không cần đăng nhập

        var txt = new org.springframework.mock.web.MockMultipartFile("file", "x.png", "image/png", "khong phai anh".getBytes());
        mvc.perform(multipart("/api/v1/admin/uploads").file(txt).header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest());                                              // đuôi .png nhưng nội dung không phải ảnh
    }

    private String importCsv(String token, String csv, int expected) throws Exception {
        var file = new org.springframework.mock.web.MockMultipartFile("file", "sach.csv", "text/csv", csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var b = multipart("/api/v1/admin/books/import").file(file);
        if (token != null) b.header("Authorization", "Bearer " + token);
        return mvc.perform(b).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
    }

    @Test
    void adminNhapSachTuFileCsv() throws Exception {
        String admin = adminToken();
        String tag = UUID.randomUUID().toString().substring(0, 6);
        String isbn = "978" + (1000000000L + Math.abs(tag.hashCode()) % 1000000000L);
        String csv = "tên sách;tác giả;danh mục;giá;giá gốc;tồn kho;isbn;nhà xuất bản;năm xuất bản;số trang;mô tả\n"
                + "Sách thử A " + tag + ";Tác giả A;Danh mục nhập " + tag + ";79.000;99.000;20;" + isbn + ";NXB Thử;2020;250;Mô tả A\n"
                + "Sách thử B " + tag + ";Tác giả B;danh mục nhập " + tag + ";120000;;5;;;;;\n"      // danh mục khác hoa thường: dùng lại, không tạo thêm
                + "Sách lỗi giá " + tag + ";Tác giả C;Danh mục nhập " + tag + ";abc;;;;;;;\n"
                + ";Thiếu tên;Danh mục nhập " + tag + ";50000;;;;;;;\n"
                + "Sách thử A " + tag + ";Tác giả A;Danh mục nhập " + tag + ";79000;;;;;;;\n";   // trùng tên và tác giả

        importCsv(null, csv, 401);
        importCsv(userToken(), csv, 403);
        String res = importCsv(admin, csv, 200);
        assertEquals(5, (int) JsonPath.read(res, "$.data.total"));
        assertEquals(2, (int) JsonPath.read(res, "$.data.created"));
        assertEquals(1, (int) JsonPath.read(res, "$.data.skipped"));
        assertEquals(2, (int) JsonPath.read(res, "$.data.failed"));
        assertEquals(4, (int) JsonPath.read(res, "$.data.errors[0].row"));   // "abc" nằm ở dòng 4 của file (dòng 1 là tiêu đề)

        // nhập lại đúng file đó: tất cả sách hợp lệ bị bỏ qua vì đã có (và ISBN trùng)
        String again = importCsv(admin, csv, 200);
        assertEquals(0, (int) JsonPath.read(again, "$.data.created"));
        assertEquals(3, (int) JsonPath.read(again, "$.data.skipped"));

        String cats = call(get("/api/v1/admin/categories"), admin, null, 200);
        java.util.List<String> names = JsonPath.read(cats, "$.data[*].name");
        assertEquals(1, names.stream().filter(n -> n.equalsIgnoreCase("Danh mục nhập " + tag)).count());

        String book = call(get("/api/v1/books?q=Sách thử A " + tag), null, null, 200);
        assertEquals("NXB Thử", JsonPath.read(book, "$.data[0].publisher"));
        assertEquals(250, (int) JsonPath.read(book, "$.data[0].pages"));
        assertEquals(79000, (int) JsonPath.read(book, "$.data[0].price"));

        String hist = call(get("/api/v1/admin/books/imports"), admin, null, 200);
        assertTrue(((java.util.List<?>) JsonPath.read(hist, "$.data")).size() >= 2);
    }

    @Test
    void nhapSachTuChoiFileSaiDinhDang() throws Exception {
        String admin = adminToken();
        importCsv(admin, "tên sách;tác giả\nA;B\n", 400);                              // thiếu cột danh mục và giá
        importCsv(admin, "tên sách,tác giả,danh mục,giá\n", 400);                       // chỉ có tiêu đề
        var latin1 = new org.springframework.mock.web.MockMultipartFile("file", "x.csv", "text/csv",
                "tên sách,tác giả,danh mục,giá\nĐắc nhân tâm,A,B,5000\n".getBytes(java.nio.charset.Charset.forName("windows-1252")));
        mvc.perform(multipart("/api/v1/admin/books/import").file(latin1).header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest());                                    // không phải UTF-8
    }

    @Test
    void xemSachGhiSuKienVaAdminXemDuocThongKe() throws Exception {
        String admin = adminToken();
        call(get("/api/v1/books/1"), null, null, 200);
        call(get("/api/v1/books/1"), userToken(), null, 200);
        call(get("/api/v1/admin/stats/events"), userToken(), null, 403);
        String res = call(get("/api/v1/admin/stats/events"), admin, null, 200);
        java.util.List<Integer> views = JsonPath.read(res, "$.data.byType[?(@.type=='VIEW')].total");
        assertTrue(views.get(0) >= 2);
        assertEquals(1, ((java.util.List<?>) JsonPath.read(res, "$.data.topViewed[?(@.id==1)]")).size());
    }

    @Test
    void adminXemThanhToanVaLocTheoTrangThai() throws Exception {
        call(get("/api/v1/admin/payments"), userToken(), null, 403);
        String res = call(get("/api/v1/admin/payments?size=5"), adminToken(), null, 200);
        assertEquals(1, (int) JsonPath.read(res, "$.meta.page"));
        call(get("/api/v1/admin/payments?status=SUCCESS"), adminToken(), null, 200);
        call(get("/api/v1/admin/payments?status=BAD"), adminToken(), null, 400);
    }

    @Test
    void adminXoaVoucherVaSuaThongTinXuatBan() throws Exception {
        String admin = adminToken();
        String code = "XOA" + UUID.randomUUID().toString().substring(0, 5).toUpperCase();
        String v = call(post("/api/v1/admin/vouchers"), admin, """
                {"code":"%s","description":"t","discountType":"PERCENT","discountValue":10,"minOrder":0}""".formatted(code), 201);
        int id = JsonPath.read(v, "$.data.id");
        call(delete("/api/v1/admin/vouchers/" + id), admin, null, 204);
        call(delete("/api/v1/admin/vouchers/" + id), admin, null, 404);

        String b = call(post("/api/v1/admin/books"), admin, """
                {"title":"Sách NXB %s","author":"Tác giả","categoryId":1,"price":50000,"stock":3,
                 "publisher":"NXB Trẻ","publishYear":2020,"pages":250}""".formatted(code), 201);
        assertEquals("NXB Trẻ", JsonPath.read(b, "$.data.publisher"));
        assertEquals(250, (int) JsonPath.read(b, "$.data.pages"));
        call(post("/api/v1/admin/books"), admin, """
                {"title":"Sai năm","author":"A","categoryId":1,"price":1,"stock":1,"publishYear":5}""", 400);
    }

    @Test
    void chatbotCongKhaiVaKhiAiTatThiBaoTamNghi() throws Exception {
        String res = call(post("/api/v1/chat"), null, "{\"message\":\"phí ship bao nhiêu\"}", 200);
        assertEquals("offline", JsonPath.read(res, "$.data.intent"));   // test chạy với app.ai.enabled=false
        call(post("/api/v1/chat"), null, "{\"message\":\"   \"}", 400);
    }
}
