package dev.anshu.inventory.repository;

import dev.anshu.inventory.entity.PurchaseOrder;
import dev.anshu.inventory.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OrderRepository extends JpaRepository<PurchaseOrder, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PurchaseOrder o where o.id = :id")
    Optional<PurchaseOrder> lockById(@Param("id") long id);

    @Query("""
            select o from PurchaseOrder o
            where (:customerId is null or o.customerId = :customerId)
              and (:status is null or o.status = :status)
            """)
    Page<PurchaseOrder> search(@Param("customerId") Long customerId, @Param("status") OrderStatus status,
                               Pageable pageable);

    Page<PurchaseOrder> findByCustomerId(long customerId, Pageable pageable);
}
