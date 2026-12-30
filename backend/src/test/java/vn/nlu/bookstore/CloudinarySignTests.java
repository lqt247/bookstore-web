package vn.nlu.bookstore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import vn.nlu.bookstore.storage.CloudinaryImageStorage;

class CloudinarySignTests {
    @Test
    void chuKyLaSha1CuaThamSoSapTheoAlphabetCongSecret() {
        // SHA-1("abc") = a9993e364706816aba3e25717850c26c9cd0d89d, kiểm tra hàm băm đúng chuẩn
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", CloudinaryImageStorage.sha1Hex("abc"));
        assertEquals(CloudinaryImageStorage.sha1Hex("folder=f&timestamp=123S"), CloudinaryImageStorage.sign("f", 123, "S"));
    }

    @Test
    void thieuCauHinhThiBaoLoiRoRangLucKhoiDong() {
        assertThrows(IllegalStateException.class, () -> new CloudinaryImageStorage("", "k", "s", "f"));
    }
}
