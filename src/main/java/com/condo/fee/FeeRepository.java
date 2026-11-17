package com.condo.fee;

import com.condo.common.ScopedRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FeeRepository extends ScopedRepository<Fee>, JpaSpecificationExecutor<Fee> {

    @Override
    @EntityGraph(attributePaths = {"apartment", "apartment.owner"})
    Page<Fee> findAll(Specification<Fee> spec, Pageable pageable);

    /** Cuotas pagables de un apartamento, de la más antigua a la más reciente (FIFO). */
    @Query("""
           select f from Fee f
           where f.apartment.id = :aid and f.status in (com.condo.fee.FeeStatus.PENDING, com.condo.fee.FeeStatus.PARTIAL)
           order by f.dueDate, f.period, f.createdAt
           """)
    List<Fee> findPayable(@Param("aid") UUID apartmentId);

    @Query("select coalesce(sum(f.amount - f.paidAmount), 0) from Fee f where f.apartment.id = :aid and f.status <> com.condo.fee.FeeStatus.CANCELLED")
    BigDecimal pendingTotal(@Param("aid") UUID apartmentId);

    @Query("select f from Fee f where f.apartment.id = :aid and f.status <> com.condo.fee.FeeStatus.CANCELLED order by f.dueDate, f.period, f.createdAt")
    List<Fee> findActiveByApartment(@Param("aid") UUID apartmentId);

    @Query("select f.apartment.id from Fee f where f.period = :period and f.concept = :concept")
    List<UUID> apartmentIdsWithFee(@Param("period") String period, @Param("concept") String concept);

    boolean existsByApartmentIdAndPeriodAndConceptIgnoreCase(UUID apartmentId, String period, String concept);
}
