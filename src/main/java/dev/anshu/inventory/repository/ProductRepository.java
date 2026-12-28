package dev.anshu.inventory.repository;

import dev.anshu.inventory.entity.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> lockById(@Param("id") long id);

    @Query("""
            select p from Product p
            where (locate(lower(:term), lower(p.name)) > 0 or locate(lower(:term), lower(p.sku)) > 0)
              and p.stockQuantity between :minimum and :maximum
            """)
    Page<Product> search(@Param("term") String term, @Param("minimum") long minimum,
                         @Param("maximum") long maximum, Pageable pageable);
}
