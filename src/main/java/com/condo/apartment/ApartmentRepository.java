package com.condo.apartment;

import com.condo.common.ScopedRepository;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApartmentRepository extends ScopedRepository<Apartment> {

    @EntityGraph(attributePaths = "owner")
    @Query("""
           select a from Apartment a join a.owner o
           where (lower(a.code) like :p or lower(o.fullName) like :p)
             and (:debtOnly = false or a.balance > 0)
           """)
    Page<Apartment> search(@Param("p") String pattern, @Param("debtOnly") boolean debtOnly, Pageable pageable);

    /** Bloqueo pesimista: serializa pagos/anulaciones concurrentes sobre el mismo apartamento. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Apartment a where a.id = :id")
    Optional<Apartment> lockById(@Param("id") UUID id);

    @EntityGraph(attributePaths = "owner")
    @Query("select a from Apartment a where a.id = :id")
    Optional<Apartment> findWithOwner(@Param("id") UUID id);

    @Query("select a from Apartment a where a.active = true and a.feeAmount > 0")
    List<Apartment> findBillable();

    @EntityGraph(attributePaths = "owner")
    @Query("select a from Apartment a where a.active = true order by a.code")
    List<Apartment> findActiveWithOwner();

    @EntityGraph(attributePaths = "owner")
    @Query("select a from Apartment a where a.id in :ids order by a.code")
    List<Apartment> findByIdsWithOwner(@Param("ids") java.util.Collection<UUID> ids);

    @Query("select a from Apartment a where a.owner.id = :ownerId and a.active = true order by a.code")
    List<Apartment> findActiveByOwner(@Param("ownerId") UUID ownerId);

    boolean existsByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCaseAndIdNot(String code, UUID id);
    long countByActiveTrue();
    long countByBalanceGreaterThan(BigDecimal value);

    @Query("select coalesce(sum(a.balance), 0) from Apartment a")
    BigDecimal totalBalance();

    @Query("select coalesce(sum(a.creditBalance), 0) from Apartment a")
    BigDecimal totalCredit();
}