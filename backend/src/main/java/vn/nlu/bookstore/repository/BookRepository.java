package vn.nlu.bookstore.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.nlu.bookstore.entity.Book;

public interface BookRepository extends JpaRepository<Book, Long>, JpaSpecificationExecutor<Book> {
    // Nạp luôn category để tránh truy vấn thừa (N+1) khi đổi sang DTO.
    @Override
    @EntityGraph(attributePaths = "category")
    java.util.Optional<Book> findById(Long id);

    /** Trừ kho nguyên tử: chỉ trừ khi còn đủ hàng. Trả 0 nghĩa là hết hàng. Hai người mua cùng lúc không làm kho âm. */
    @Modifying(flushAutomatically = true)
    @Query("update Book b set b.stock = b.stock - :qty where b.id = :id and b.stock >= :qty")
    int decreaseStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying(flushAutomatically = true)
    @Query("update Book b set b.stock = b.stock + :qty where b.id = :id")
    int increaseStock(@Param("id") Long id, @Param("qty") int qty);

    /**
     * Cộng một đánh giá vào điểm trung bình bằng MỘT câu UPDATE (khóa dòng sách) nên hai người đánh giá cùng lúc không ghi đè nhau.
     * Cột rating_avg phải đứng TRƯỚC rating_count: MySQL tính các cột theo thứ tự trái sang phải bằng giá trị mới nhất.
     * Không tính lại từ bảng reviews để giữ nguyên số đánh giá có sẵn của sách mẫu.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            update books set
              rating_avg = round((rating_avg * rating_count + :stars) / (rating_count + 1), 1),
              rating_count = rating_count + 1
            where id = :id""", nativeQuery = true)
    int addRating(@Param("id") Long id, @Param("stars") int stars);

    /** Ngược lại của addRating, dùng khi admin xóa một đánh giá. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            update books set
              rating_avg = case when rating_count <= 1 then 0 else round((rating_avg * rating_count - :stars) / (rating_count - 1), 1) end,
              rating_count = case when rating_count <= 1 then 0 else rating_count - 1 end
            where id = :id""", nativeQuery = true)
    int removeRating(@Param("id") Long id, @Param("stars") int stars);
}
