package com.condo.payment;

import com.condo.common.ScopedRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends ScopedRepository<Payment>, JpaSpecificationExecutor<Payment> {

    @Override
    @EntityGraph(attributePaths = {"apartment", "apartment.owner"})
    Page<Payment> findAll(Specification<Payment> spec, Pageable pageable);

    /** Pagos vigentes con saldo a favor sin aplicar, del más antiguo al más reciente. */
    @Query("""
           select p from Payment p
           where p.apartment.id = :aid and p.status = com.condo.payment.PaymentStatus.ACTIVE and p.creditRemaining > 0
           order by p.paymentDate, p.number
           """)
    List<Payment> findWithCredit(@Param("aid") UUID apartmentId);

    @Query("select coalesce(sum(p.creditRemaining), 0) from Payment p where p.apartment.id = :aid and p.status = com.condo.payment.PaymentStatus.ACTIVE")
    java.math.BigDecimal creditTotal(@Param("aid") UUID apartmentId);

    @Query("select p from Payment p where p.apartment.id = :aid order by p.paymentDate, p.number")
    List<Payment> findByApartment(@Param("aid") UUID apartmentId);
}
