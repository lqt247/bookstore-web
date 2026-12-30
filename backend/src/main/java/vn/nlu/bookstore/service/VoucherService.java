package vn.nlu.bookstore.service;

import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.entity.Voucher;
import vn.nlu.bookstore.enums.DiscountType;
import vn.nlu.bookstore.repository.VoucherRepository;

@Service
@Transactional
public class VoucherService {
    private final VoucherRepository vouchers;

    public VoucherService(VoucherRepository vouchers) { this.vouchers = vouchers; }

    /** Xóa voucher. Đơn cũ chỉ lưu mã (chuỗi) nên không bị ảnh hưởng. */
    public void delete(Long id) {
        if (!vouchers.existsById(id)) throw new ApiException(HttpStatus.NOT_FOUND, "VOUCHER_NOT_FOUND", "Không tìm thấy voucher");
        vouchers.deleteById(id);
    }

    public static String normalize(String code) { return code.trim().toUpperCase(); }

    /** Kiểm tra voucher và tính số tiền giảm, CHƯA tiêu lượt dùng. Dùng cho nút "Áp dụng" ở giỏ hàng. */
    @Transactional(readOnly = true)
    public int preview(String code, int subtotal) { return find(code, subtotal).discount; }

    /** Kiểm tra, tính giảm và tiêu một lượt dùng (gọi trong transaction đặt hàng). */
    public int consume(String code, int subtotal) {
        Checked c = find(code, subtotal);
        if (vouchers.tryUse(c.voucher.getId()) == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "VOUCHER_EXHAUSTED", "Voucher đã hết lượt sử dụng");
        }
        return c.discount;
    }

    /** Hoàn lượt dùng khi đơn bị hủy. */
    public void release(String code) {
        if (code != null) vouchers.release(code);
    }

    @Transactional(readOnly = true)
    public Voucher get(String code) {
        return vouchers.findByCode(normalize(code))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "VOUCHER_INVALID", "Mã giảm giá không tồn tại"));
    }

    // ---------- quản trị ----------

    @Transactional(readOnly = true)
    public List<Voucher> listAll() { return vouchers.findAll(); }

    public Voucher save(Voucher v) {
        v.setCode(normalize(v.getCode()));
        if (v.getDiscountType() == DiscountType.PERCENT && v.getDiscountValue() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Giảm theo % không được quá 100");
        }
        return vouchers.save(v);
    }

    public Voucher find(Long id) {
        return vouchers.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "VOUCHER_NOT_FOUND", "Không tìm thấy voucher"));
    }

    // ---------- nội bộ ----------

    private record Checked(Voucher voucher, int discount) {}

    private Checked find(String code, int subtotal) {
        Voucher v = get(code);
        LocalDateTime now = Times.nowUtc();
        if (!v.isActive()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VOUCHER_INVALID", "Mã giảm giá không còn hiệu lực");
        }
        if ((v.getStartsAt() != null && v.getStartsAt().isAfter(now)) || (v.getExpiresAt() != null && v.getExpiresAt().isBefore(now))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VOUCHER_EXPIRED", "Mã giảm giá đã hết hạn hoặc chưa đến ngày dùng");
        }
        if (subtotal < v.getMinOrder()) {
            String min = NumberFormat.getInstance(new Locale("vi", "VN")).format(v.getMinOrder());
            throw new ApiException(HttpStatus.BAD_REQUEST, "VOUCHER_MIN_ORDER", "Đơn tối thiểu " + min + "đ");
        }
        if (v.getUsageLimit() != null && v.getUsedCount() >= v.getUsageLimit()) {
            throw new ApiException(HttpStatus.CONFLICT, "VOUCHER_EXHAUSTED", "Voucher đã hết lượt sử dụng");
        }
        long discount = v.getDiscountType() == DiscountType.PERCENT
                ? (long) subtotal * v.getDiscountValue() / 100
                : v.getDiscountValue();
        if (v.getMaxDiscount() != null) discount = Math.min(discount, v.getMaxDiscount());
        discount = Math.min(discount, subtotal);   // không bao giờ giảm quá tiền hàng
        return new Checked(v, (int) discount);
    }
}
