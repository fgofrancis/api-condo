package com.condo.owner;

import com.condo.common.ScopedRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OwnerRepository extends ScopedRepository<Owner> {
    @Query("select o from Owner o where lower(o.fullName) like :p or lower(o.documentId) like :p")
    Page<Owner> search(@Param("p") String pattern, Pageable pageable);

    boolean existsByDocumentIdIgnoreCase(String documentId);
    boolean existsByDocumentIdIgnoreCaseAndIdNot(String documentId, java.util.UUID id);
}
