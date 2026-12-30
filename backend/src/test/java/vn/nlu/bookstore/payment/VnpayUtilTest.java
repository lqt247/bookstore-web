package vn.nlu.bookstore.payment;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.nlu.bookstore.util.VnpayUtil;

/** Test thuần Java (không cần Spring). Giá trị mong đợi được tính độc lập bằng Python (hmac, hashlib). */
class VnpayUtilTest {
    private static Map<String, String> sample() {
        Map<String, String> p = new HashMap<>();
        p.put("vnp_Version", "2.1.0"); p.put("vnp_Command", "pay"); p.put("vnp_TmnCode", "DEMOTMN1");
        p.put("vnp_Amount", "1806000"); p.put("vnp_CurrCode", "VND"); p.put("vnp_TxnRef", "DH-1001-1700000000000");
        p.put("vnp_OrderInfo", "Thanh toan don hang DH-1001"); p.put("vnp_OrderType", "other"); p.put("vnp_Locale", "vn");
        p.put("vnp_ReturnUrl", "http://localhost:8080/api/v1/payments/vnpay/return"); p.put("vnp_IpAddr", "127.0.0.1");
        p.put("vnp_CreateDate", "20210801153333");
        return p;
    }

    @Test
    void queryDuocSapXepVaMaHoa() {
        assertEquals("vnp_Amount=1806000&vnp_Command=pay&vnp_CreateDate=20210801153333&vnp_CurrCode=VND&vnp_IpAddr=127.0.0.1"
                + "&vnp_Locale=vn&vnp_OrderInfo=Thanh+toan+don+hang+DH-1001&vnp_OrderType=other"
                + "&vnp_ReturnUrl=http%3A%2F%2Flocalhost%3A8080%2Fapi%2Fv1%2Fpayments%2Fvnpay%2Freturn&vnp_TmnCode=DEMOTMN1"
                + "&vnp_TxnRef=DH-1001-1700000000000&vnp_Version=2.1.0", VnpayUtil.buildQuery(sample()));
    }

    @Test
    void chuKyKhopGiaTriTinhBangPython() {
        String sig = VnpayUtil.hmacSha512("SECRETKEY123", VnpayUtil.buildQuery(sample()));
        assertEquals("cb5b158e5cd45fe877491bbc6328eab9d757e55849109b6a03f5e8d44a415ca1d9e3fbda61158b2ece1c200cc5b611b39527f39bc8e6e209e3bb61678d9a7add", sig);
    }

    @Test
    void verifyChapNhanDungVaTuChoiBiSua() {
        Map<String, String> p = sample();
        p.put("vnp_SecureHash", VnpayUtil.hmacSha512("SECRETKEY123", VnpayUtil.buildQuery(p)));
        assertTrue(VnpayUtil.verify(p, "SECRETKEY123"));
        assertFalse(VnpayUtil.verify(p, "KHOA_SAI"));
        p.put("vnp_Amount", "1");                      // kẻ gian sửa số tiền
        assertFalse(VnpayUtil.verify(p, "SECRETKEY123"));
    }

    @Test
    void thieuChuKyThiTuChoi() {
        assertFalse(VnpayUtil.verify(sample(), "SECRETKEY123"));
    }
}
