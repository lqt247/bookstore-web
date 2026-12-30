package vn.nlu.bookstore.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.nlu.bookstore.entity.OtpCode;
import vn.nlu.bookstore.enums.OtpPurpose;

public interface OtpRepository extends JpaRepository<OtpCode, Long> {
    Optional<OtpCode> findFirstByEmailAndPurposeAndConsumedFalseOrderByIdDesc(String email, OtpPurpose purpose);

    Optional<OtpCode> findFirstByEmailAndPurposeOrderByIdDesc(String email, OtpPurpose purpose);

    /** Mã mới được gửi thì mọi mã cũ của cùng mục đích đều vô hiệu. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update OtpCode o set o.consumed = true where o.email = :email and o.purpose = :purpose and o.consumed = false")
    int invalidateOld(@Param("email") String email, @Param("purpose") OtpPurpose purpose);
}
