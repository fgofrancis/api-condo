package com.condo.owner;

import com.condo.common.ApiException;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OwnerService {
    private final OwnerRepository repo;
    public OwnerService(OwnerRepository repo) { this.repo = repo; }

    public static String like(String q) {
        String s = q == null ? "" : q.trim().toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + s + "%";
    }

    @Transactional(readOnly = true) // Voy a leer datos, no voy a modificarlos
    public Page<OwnerDtos.Response> list(String q, Pageable pageable) {
        return repo.search(like(q), pageable).map(OwnerDtos.Response::of);
    }

    @Transactional(readOnly = true)
    public OwnerDtos.Response get(UUID id) { return OwnerDtos.Response.of(load(id)); }

    @Transactional //Todo lo que haga está en un bloque Begin - commit o rollback
    public OwnerDtos.Response create(OwnerDtos.Request r) {
        if (repo.existsByDocumentIdIgnoreCase(r.documentId().trim()))
            throw ApiException.conflict("Ya existe un propietario con ese documento");
        Owner o = new Owner();
        apply(o, r);
        return OwnerDtos.Response.of(repo.save(o));
    }

    @Transactional
    public OwnerDtos.Response update(UUID id, OwnerDtos.Request r) {
        Owner o = load(id);
        if (repo.existsByDocumentIdIgnoreCaseAndIdNot(r.documentId().trim(), id))
            throw ApiException.conflict("Ya existe un propietario con ese documento");
        apply(o, r);
        return OwnerDtos.Response.of(o);
    }

    @Transactional
    public void setActive(UUID id, boolean active) { load(id).setActive(active); }

    public Owner load(UUID id) { return repo.findOneById(id).orElseThrow(() -> ApiException.notFound("Propietario")); }

    private void apply(Owner o, OwnerDtos.Request r) {
        o.setFullName(r.fullName().trim());
        o.setDocumentId(r.documentId().trim());
        o.setEmail(r.email() == null || r.email().isBlank() ? null : r.email().trim());
        o.setPhone(r.phone() == null || r.phone().isBlank() ? null : r.phone().trim());
    }
}
