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

    @Query("select p from Payment p where p.apartment.id = :aid order by p.paymentDate, p.number")
    List<Payment> findByApartment(@Param("aid") UUID apartmentId);
}
