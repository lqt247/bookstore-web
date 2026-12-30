package vn.nlu.bookstore.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.nlu.bookstore.entity.Voucher;

public interface VoucherRepository extends JpaRepository<Voucher, Long> {
    Optional<Voucher> findByCode(String code);

    /** Tăng lượt dùng nguyên tử: chỉ tăng khi chưa chạm giới hạn. Trả 0 nghĩa là voucher đã hết lượt. */
    @Modifying(flushAutomatically = true)
    @Query("update Voucher v set v.usedCount = v.usedCount + 1 where v.id = :id and (v.usageLimit is null or v.usedCount < v.usageLimit)")
    int tryUse(@Param("id") Long id);

    @Modifying(flushAutomatically = true)
    @Query("update Voucher v set v.usedCount = v.usedCount - 1 where v.code = :code and v.usedCount > 0")
    int release(@Param("code") String code);
}
