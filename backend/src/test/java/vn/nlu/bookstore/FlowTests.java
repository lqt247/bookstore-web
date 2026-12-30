package vn.nlu.bookstore;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

/**
 * Chạy các luồng nghiệp vụ từ đầu đến cuối qua HTTP giả (MockMvc), trên H2 với dữ liệu mẫu V2 và V6.
 * Mỗi test tự tạo người dùng riêng (email ngẫu nhiên) và tự hoàn trả kho, nên chạy thứ tự nào cũng được.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:flow;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(FlowTests.CaptureConfig.class)
class FlowTests {

    /** Thay bộ gửi OTP bằng bộ ghi nhớ mã gần nhất, để test "đọc" được mã như người dùng đọc email. */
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

    // ---------- tiện ích ----------

    private String call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder b, String token, String json, int expected) throws Exception {
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (json != null) b.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(b).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
    }

    private String registerAndLogin(String email) throws Exception {
        call(post("/api/v1/auth/register"), null, """
                {"name":"Người Thử","email":"%s","phone":"0901234567","password":"Abcd1234"}""".formatted(email), 201);
        String res = call(post("/api/v1/auth/verify"), null, """
                {"email":"%s","code":"%s"}""".formatted(email, otp.last), 200);
        return JsonPath.read(res, "$.data.token");
    }

    private String adminToken() throws Exception {
        String res = call(post("/api/v1/auth/login"), null, """
                {"email":"admin@bookstore.local","password":"Admin1234"}""", 200);
        return JsonPath.read(res, "$.data.token");
    }

    private static String email() { return "u" + UUID.randomUUID().toString().substring(0, 8) + "@test.vn"; }

    private static final String ADDRESS = """
            "address":{"receiverName":"Lê Văn A","phone":"0912345678","line1":"1 Võ Văn Ngân","district":"Thủ Đức","city":"TP.HCM"}""";

    private String orderJson(long bookId, int qty, String voucher) {
        return """
                {"items":[{"bookId":%d,"qty":%d}],"paymentMethod":"cod",%s%s}"""
                .formatted(bookId, qty, voucher == null ? "" : "\"voucher\":\"" + voucher + "\",", ADDRESS);
    }

    private int stockOf(long bookId) throws Exception {
        String res = call(get("/api/v1/books/" + bookId), null, null, 200);
        return JsonPath.read(res, "$.data.stock");
    }

    // ---------- tài khoản ----------

    @Test
    void dangKyXacMinhRoiLayThongTinCuaToi() throws Exception {
        String mail = email();
        String token = registerAndLogin(mail);
        call(get("/api/v1/users/me"), token, null, 200);
        String me = call(get("/api/v1/users/me"), token, null, 200);
        org.junit.jupiter.api.Assertions.assertEquals(mail, JsonPath.read(me, "$.data.email"));
    }

    @Test
    void chuaXacMinhEmailThiKhongDangNhapDuoc() throws Exception {
        String mail = email();
        call(post("/api/v1/auth/register"), null, """
                {"name":"A","email":"%s","password":"Abcd1234"}""".formatted(mail), 201);
        call(post("/api/v1/auth/login"), null, """
                {"email":"%s","password":"Abcd1234"}""".formatted(mail), 403);
    }

    @Test
    void maOtpSaiVaSaiMatKhauBiTuChoi() throws Exception {
        String mail = email();
        call(post("/api/v1/auth/register"), null, """
                {"name":"A","email":"%s","password":"Abcd1234"}""".formatted(mail), 201);
        String wrong = otp.last.equals("000000") ? "111111" : "000000";
        call(post("/api/v1/auth/verify"), null, """
                {"email":"%s","code":"%s"}""".formatted(mail, wrong), 400);
        call(post("/api/v1/auth/login"), null, """
                {"email":"%s","password":"SaiMatKhau1"}""".formatted(mail), 401);
    }

    @Test
    void matKhauYeuBiTuChoiKemChiTietTungTruong() throws Exception {
        call(post("/api/v1/auth/register"), null, """
                {"name":"A","email":"%s","password":"12345678"}""".formatted(email()), 400);
    }

    @Test
    void chuaDangNhapKhongVaoDuocDonHangVaNguoiThuongKhongVaoAdmin() throws Exception {
        call(get("/api/v1/orders/me"), null, null, 401);
        String token = registerAndLogin(email());
        call(get("/api/v1/admin/orders"), token, null, 403);
        call(get("/api/v1/admin/orders"), adminToken(), null, 200);
    }

    // ---------- đặt hàng ----------

    @Test
    void datHangTruKhoRoiHetHangRoiHuyThiCongLaiKho() throws Exception {
        String token = registerAndLogin(email());
        int before = stockOf(4);                                   // Atomic Habits, mẫu có 2 cuốn
        String res = call(post("/api/v1/orders"), token, orderJson(4, before, null), 201);
        long orderId = ((Number) JsonPath.read(res, "$.data.id")).longValue();
        org.junit.jupiter.api.Assertions.assertEquals(0, stockOf(4));

        call(post("/api/v1/orders"), token, orderJson(4, 1, null), 409);   // hết hàng

        call(post("/api/v1/orders/" + orderId + "/cancel"), token, null, 200);
        org.junit.jupiter.api.Assertions.assertEquals(before, stockOf(4));  // hủy thì kho được cộng lại
        call(post("/api/v1/orders/" + orderId + "/cancel"), token, null, 409); // không hủy hai lần
    }

    @Test
    void serverTuTinhTienVoiVoucherBook10() throws Exception {
        String token = registerAndLogin(email());
        // Sapiens 189.000 x 2 = 378.000; BOOK10 giảm 10% = 37.800 (dưới trần 50.000); ship 25.000 => 365.200
        String res = call(post("/api/v1/orders"), token, orderJson(2, 2, "book10"), 201);
        org.junit.jupiter.api.Assertions.assertEquals(378000, (int) JsonPath.read(res, "$.data.subtotal"));
        org.junit.jupiter.api.Assertions.assertEquals(37800, (int) JsonPath.read(res, "$.data.discount"));
        org.junit.jupiter.api.Assertions.assertEquals(365200, (int) JsonPath.read(res, "$.data.total"));
        org.junit.jupiter.api.Assertions.assertEquals("PENDING", JsonPath.read(res, "$.data.status"));
        long id = ((Number) JsonPath.read(res, "$.data.id")).longValue();
        call(post("/api/v1/orders/" + id + "/cancel"), token, null, 200);   // trả lại kho cho test khác
    }

    @Test
    void voucherDonToiThieuVaMaKhongTonTai() throws Exception {
        String token = registerAndLogin(email());
        call(post("/api/v1/vouchers/validate"), token, """
                {"code":"BOOK10","subtotal":100000}""", 400);     // dưới 200.000đ
        call(post("/api/v1/vouchers/validate"), token, """
                {"code":"KHONGCO","subtotal":500000}""", 400);
        String ok = call(post("/api/v1/vouchers/validate"), token, """
                {"code":"welcome5","subtotal":100000}""", 200);
        org.junit.jupiter.api.Assertions.assertEquals(5000, (int) JsonPath.read(ok, "$.data.discount"));
    }

    @Test
    void khongXemDuocDonCuaNguoiKhac() throws Exception {
        String a = registerAndLogin(email());
        String b = registerAndLogin(email());
        String res = call(post("/api/v1/orders"), a, orderJson(3, 1, null), 201);
        long id = ((Number) JsonPath.read(res, "$.data.id")).longValue();
        call(get("/api/v1/orders/" + id), a, null, 200);
        call(get("/api/v1/orders/" + id), b, null, 404);
        call(post("/api/v1/orders/" + id + "/cancel"), a, null, 200);
    }

    // ---------- admin đổi trạng thái, đánh giá ----------

    @Test
    void luongDayDuTuDatHangDenDanhGia() throws Exception {
        String user = registerAndLogin(email());
        String admin = adminToken();

        call(post("/api/v1/books/3/reviews"), user, """
                {"rating":5,"content":"Hay"}""", 403);            // chưa mua thì chưa được đánh giá

        String res = call(post("/api/v1/orders"), user, orderJson(3, 1, null), 201);
        long id = ((Number) JsonPath.read(res, "$.data.id")).longValue();
        String patch = "/api/v1/admin/orders/" + id + "/status";

        call(patch(patch), admin, """
                {"status":"SHIPPING"}""", 409);                   // không được nhảy cóc PENDING -> SHIPPING
        call(patch(patch), admin, """
                {"status":"CONFIRMED"}""", 200);
        call(patch(patch), admin, """
                {"status":"SHIPPING"}""", 200);
        String done = call(patch(patch), admin, """
                {"status":"COMPLETED"}""", 200);
        org.junit.jupiter.api.Assertions.assertEquals("PAID", JsonPath.read(done, "$.data.paymentStatus"));   // COD thu tiền khi giao xong

        int countBefore = JsonPath.read(call(get("/api/v1/books/3"), null, null, 200), "$.data.ratingCount");
        call(post("/api/v1/books/3/reviews"), user, """
                {"rating":5,"content":"Rất hay"}""", 201);
        call(post("/api/v1/books/3/reviews"), user, """
                {"rating":4}""", 409);                            // mỗi người một đánh giá
        int countAfter = JsonPath.read(call(get("/api/v1/books/3"), null, null, 200), "$.data.ratingCount");
        org.junit.jupiter.api.Assertions.assertEquals(countBefore + 1, countAfter);

        String list = call(get("/api/v1/books/3/reviews"), null, null, 200);   // xem đánh giá không cần đăng nhập
        org.junit.jupiter.api.Assertions.assertTrue((int) JsonPath.read(list, "$.meta.total") >= 1);
    }

    // ---------- giỏ hàng, yêu thích, địa chỉ, quản lý sách ----------

    @Test
    void gioHangVaYeuThich() throws Exception {
        String token = registerAndLogin(email());
        call(put("/api/v1/cart/items/1"), token, "{\"quantity\":2}", 200);
        String cart = call(put("/api/v1/cart/items/6"), token, "{\"quantity\":1}", 200);
        org.junit.jupiter.api.Assertions.assertEquals(2, (int) JsonPath.read(cart, "$.data.length()"));
        call(put("/api/v1/cart/items/9999"), token, "{\"quantity\":1}", 404);
        call(put("/api/v1/cart/items/1"), token, "{\"quantity\":0}", 400);
        call(delete("/api/v1/cart/items/1"), token, null, 200);

        call(put("/api/v1/favorites/7"), token, null, 204);
        call(put("/api/v1/favorites/7"), token, null, 204);       // thêm hai lần không lỗi
        String favs = call(get("/api/v1/favorites"), token, null, 200);
        org.junit.jupiter.api.Assertions.assertEquals(1, (int) JsonPath.read(favs, "$.data.length()"));
        call(delete("/api/v1/favorites/7"), token, null, 204);
    }

    @Test
    void soDiaChiVoiDiaChiMacDinh() throws Exception {
        String token = registerAndLogin(email());
        String body = """
                {"receiverName":"A","phone":"0912345678","line1":"1 ABC","city":"TP.HCM"%s}""";
        call(post("/api/v1/users/me/addresses"), token, body.formatted(""), 201);              // cái đầu tiên tự là mặc định
        String second = call(post("/api/v1/users/me/addresses"), token, body.formatted(",\"isDefault\":true"), 201);
        long secondId = ((Number) JsonPath.read(second, "$.data.id")).longValue();
        String list = call(get("/api/v1/users/me/addresses"), token, null, 200);
        org.junit.jupiter.api.Assertions.assertEquals(secondId, ((Number) JsonPath.read(list, "$.data[0].id")).longValue());
        org.junit.jupiter.api.Assertions.assertEquals(false, JsonPath.read(list, "$.data[1].isDefault"));
    }

    @Test
    void adminThemSuaXoaSach() throws Exception {
        String admin = adminToken();
        String body = """
                {"title":"Sách thử nghiệm","author":"Tác giả","categoryId":5,"price":100000,"oldPrice":120000,"stock":7}""";
        String created = call(post("/api/v1/admin/books"), admin, body, 201);
        long id = ((Number) JsonPath.read(created, "$.data.id")).longValue();
        call(put("/api/v1/admin/books/" + id), admin, body.replace("\"stock\":7", "\"stock\":9"), 200);
        org.junit.jupiter.api.Assertions.assertEquals(9, stockOf(id));
        call(post("/api/v1/admin/books"), admin, body.replace("\"price\":100000", "\"price\":-1"), 400);
        call(delete("/api/v1/admin/books/" + id), admin, null, 204);
        call(get("/api/v1/books/" + id), null, null, 404);
    }

    @Test
    void adminXemThongKeVaKhoaNguoiDung() throws Exception {
        String admin = adminToken();
        String mail = email();
        String userToken = registerAndLogin(mail);
        String stats = call(get("/api/v1/admin/stats"), admin, null, 200);
        org.junit.jupiter.api.Assertions.assertEquals(7, (int) JsonPath.read(stats, "$.data.last7Days.length()"));
        org.junit.jupiter.api.Assertions.assertTrue((int) JsonPath.read(stats, "$.data.books") >= 12);

        String list = call(get("/api/v1/admin/users?q=" + mail), admin, null, 200);
        long id = ((Number) JsonPath.read(list, "$.data[0].id")).longValue();
        call(patch("/api/v1/admin/users/" + id + "/status"), admin, "{\"status\":\"LOCKED\"}", 200);
        call(get("/api/v1/users/me"), userToken, null, 401);                                  // token cũ cũng bị từ chối ngay khi tài khoản bị khóa
        call(post("/api/v1/auth/login"), null, """
                {"email":"%s","password":"Abcd1234"}""".formatted(mail), 403);          // tài khoản bị khóa không đăng nhập được
        call(patch("/api/v1/admin/users/" + id + "/status"), admin, "{\"status\":\"ACTIVE\"}", 200);
        call(post("/api/v1/auth/login"), null, """
                {"email":"%s","password":"Abcd1234"}""".formatted(mail), 200);
    }
}
