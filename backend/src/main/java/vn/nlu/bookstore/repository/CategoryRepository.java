package vn.nlu.bookstore.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.nlu.bookstore.entity.Category;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    List<Category> findAllByOrderByNameAsc();
}
