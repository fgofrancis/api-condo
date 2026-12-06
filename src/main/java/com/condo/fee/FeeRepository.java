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

    /** Cuotas normales vencidas (vencimiento anterior al umbral = fecha de corte menos días de gracia). */
    @EntityGraph(attributePaths = {"apartment", "apartment.owner"})
    @Query("""
           select f from Fee f
           where f.kind = com.condo.fee.FeeKind.REGULAR
             and f.status in (com.condo.fee.FeeStatus.PENDING, com.condo.fee.FeeStatus.PARTIAL)
             and f.dueDate < :threshold and f.apartment.active = true
           order by f.apartment.code, f.dueDate
           """)
    List<Fee> findOverdueRegular(@Param("threshold") LocalDate threshold);

    /** Recargos ya generados para un periodo: (apartamento, concepto), para que la generación sea idempotente. */
    @Query("select f.apartment.id, f.concept from Fee f where f.kind = com.condo.fee.FeeKind.LATE_FEE and f.period = :period")
    List<Object[]> lateKeys(@Param("period") String period);

    /** Total de recargos vigentes (no annulars) por cuota de origen, para aplicar el tope. */
    @Query("select f.sourceFeeId, coalesce(sum(f.amount), 0) from Fee f where f.kind = com.condo.fee.FeeKind.LATE_FEE and f.status <> com.condo.fee.FeeStatus.CANCELLED group by f.sourceFeeId")
    List<Object[]> lateTotals();

    /** Cuotas que ya tuvieron algún recargo (incluso condonado): el recargo fijo se cobra una sola vez. */
    @Query("select distinct f.sourceFeeId from Fee f where f.kind = com.condo.fee.FeeKind.LATE_FEE")
    List<UUID> lateSources();

    boolean existsByApartmentIdAndPeriodAndConceptIgnoreCase(UUID apartmentId, String period, String concept);
}
