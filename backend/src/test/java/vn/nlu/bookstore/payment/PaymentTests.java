package vn.nlu.bookstore.payment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Assertions;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.UriComponentsBuilder;
import vn.nlu.bookstore.enums.OtpPurpose;
import vn.nlu.bookstore.service.OtpSender;
import vn.nlu.bookstore.util.VnpayUtil;

/** Luồng VNPay đầy đủ với khóa thử: tạo link, "giả lập VNPay trả về" bằng chữ ký đúng/sai, kiểm tra đơn đổi trạng thái. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pay;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.vnpay.tmn-code=DEMOTMN1", "app.vnpay.hash-secret=SECRETKEY123"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PaymentTests.Cfg.class)
class PaymentTests {
    static class Capture implements OtpSender {
        volatile String last;
        @Override public void send(String email, String code, OtpPurpose purpose) { last = code; }
    }

    @TestConfiguration
    static class Cfg {
        @Bean @Primary Capture capture() { return new Capture(); }
    }

    @Autowired MockMvc mvc;
    @Autowired Capture otp;

    private String call(MockHttpServletRequestBuilder b, String token, String json, int expected) throws Exception {
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (json != null) b.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(b).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
    }

    private String login() throws Exception {
        String mail = "p" + UUID.randomUUID().toString().substring(0, 8) + "@test.vn";
        call(post("/api/v1/auth/register"), null, """
                {"name":"Người Trả Tiền","email":"%s","password":"Abcd1234"}""".formatted(mail), 201);
        String res = call(post("/api/v1/auth/verify"), null, """
                {"email":"%s","code":"%s"}""".formatted(mail, otp.last), 200);
        return JsonPath.read(res, "$.data.token");
    }

    private static final String ORDER = """
            {"items":[{"bookId":3,"qty":1}],"paymentMethod":"VNPAY","address":{"receiverName":"A","phone":"0912345678","line1":"1 ABC","city":"TP.HCM"}}""";

    /** Mô phỏng VNPay chuyển khách về: các tham số kết quả, ký bằng khóa bí mật như VNPay thật. */
    private Map<String, String> vnpayReply(String txnRef, long amountX100, String responseCode, String secret) {
        Map<String, String> p = new HashMap<>();
        p.put("vnp_TmnCode", "DEMOTMN1"); p.put("vnp_Amount", String.valueOf(amountX100)); p.put("vnp_TxnRef", txnRef);
        p.put("vnp_ResponseCode", responseCode); p.put("vnp_TransactionStatus", responseCode); p.put("vnp_TransactionNo", "14000001");
        p.put("vnp_BankCode", "NCB"); p.put("vnp_PayDate", "20261207190000");
        p.put("vnp_SecureHash", VnpayUtil.hmacSha512(secret, VnpayUtil.buildQuery(p)));
        return p;
    }

    private MockHttpServletRequestBuilder withParams(MockHttpServletRequestBuilder b, Map<String, String> params) {
        params.forEach(b::param);
        return b;
    }

    @Test
    void thanhToanThanhCongDoiTrangThaiDonVaChayLaiKhongSaiLech() throws Exception {
        String token = login();
        String res = call(post("/api/v1/orders"), token, ORDER, 201);
        String url = JsonPath.read(res, "$.data.paymentUrl");
        Assertions.assertTrue(url.startsWith("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?"));
        Assertions.assertTrue(url.contains("vnp_SecureHash="));
        String txnRef = UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("vnp_TxnRef");
        int total = JsonPath.read(res, "$.data.total");
        long id = ((Number) JsonPath.read(res, "$.data.id")).longValue();
        Assertions.assertEquals("UNPAID", JsonPath.read(res, "$.data.paymentStatus"));

        Map<String, String> ok = vnpayReply(txnRef, (long) total * 100, "00", "SECRETKEY123");
        mvc.perform(withParams(get("/api/v1/payments/vnpay/return"), ok))
           .andExpect(status().isFound())
           .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("payment=success")));
        String detail = call(get("/api/v1/orders/" + id), token, null, 200);
        Assertions.assertEquals("PAID", JsonPath.read(detail, "$.data.paymentStatus"));

        // VNPay gọi IPN lại cho cùng giao dịch: báo "đã xác nhận", không xử lý hai lần
        mvc.perform(withParams(get("/api/v1/payments/vnpay/ipn"), ok))
           .andExpect(status().isOk()).andExpect(jsonPath("$.RspCode").value("02"));
    }

    @Test
    void chuKySaiSoTienSaiHoacGiaoDichThatBai() throws Exception {
        String token = login();
        String res = call(post("/api/v1/orders"), token, ORDER, 201);
        String txnRef = UriComponentsBuilder.fromUriString(JsonPath.read(res, "$.data.paymentUrl")).build().getQueryParams().getFirst("vnp_TxnRef");
        int total = JsonPath.read(res, "$.data.total");
        long id = ((Number) JsonPath.read(res, "$.data.id")).longValue();

        mvc.perform(withParams(get("/api/v1/payments/vnpay/ipn"), vnpayReply(txnRef, (long) total * 100, "00", "KHOA_GIA")))
           .andExpect(jsonPath("$.RspCode").value("97"));                                   // sai chữ ký
        mvc.perform(withParams(get("/api/v1/payments/vnpay/ipn"), vnpayReply(txnRef, 100, "00", "SECRETKEY123")))
           .andExpect(jsonPath("$.RspCode").value("04"));                                   // chữ ký đúng nhưng số tiền sai
        mvc.perform(withParams(get("/api/v1/payments/vnpay/ipn"), vnpayReply("KHONG-CO", 100, "00", "SECRETKEY123")))
           .andExpect(jsonPath("$.RspCode").value("01"));                                   // không có đơn

        mvc.perform(withParams(get("/api/v1/payments/vnpay/return"), vnpayReply(txnRef, (long) total * 100, "24", "SECRETKEY123")))
           .andExpect(status().isFound())
           .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("payment=failed")));   // khách bấm hủy ở VNPay
        String detail = call(get("/api/v1/orders/" + id), token, null, 200);
        Assertions.assertEquals("UNPAID", JsonPath.read(detail, "$.data.paymentStatus"));

        // Trả lại được: lấy link mới cho cùng đơn
        String again = call(post("/api/v1/orders/" + id + "/pay"), token, null, 200);
        Assertions.assertTrue(((String) JsonPath.read(again, "$.data.paymentUrl")).contains("vnp_SecureHash="));
        call(post("/api/v1/orders/" + id + "/cancel"), token, null, 200);   // trả lại kho cho test khác
    }

    @Test
    void donVnpayChuaTraTienThiAdminChuaXacNhanDuoc() throws Exception {
        String user = login();
        String admin = JsonPath.read(call(post("/api/v1/auth/login"), null, """
                {"email":"admin@bookstore.local","password":"Admin1234"}""", 200), "$.data.token");
        String res = call(post("/api/v1/orders"), user, ORDER, 201);
        long id = ((Number) JsonPath.read(res, "$.data.id")).longValue();
        call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/v1/admin/orders/" + id + "/status"),
                admin, "{\"status\":\"CONFIRMED\"}", 409);
        call(post("/api/v1/orders/" + id + "/cancel"), user, null, 200);
    }
}
