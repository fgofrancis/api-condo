package com.condo.apartment;

import com.condo.common.ApiException;
import com.condo.owner.Owner;
import com.condo.owner.OwnerService;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApartmentService {
    private final ApartmentRepository repo;
    private final OwnerService owners;
    public ApartmentService(ApartmentRepository repo, OwnerService owners) { this.repo = repo; this.owners = owners; }

    @Transactional(readOnly = true)
    public Page<ApartmentDtos.Response> list(String q, boolean debtOnly, Pageable pageable) {
        return repo.search(OwnerService.like(q), debtOnly, pageable).map(ApartmentDtos.Response::of);
    }

    @Transactional(readOnly = true)
    public ApartmentDtos.Response get(UUID id) {
        return ApartmentDtos.Response.of(repo.findWithOwner(id).orElseThrow(() -> ApiException.notFound("Apartamento")));
    }

    @Transactional(readOnly = true)
    public ApartmentDtos.Summary summary() {
        return new ApartmentDtos.Summary(repo.countByActiveTrue(), repo.countByBalanceGreaterThan(java.math.BigDecimal.ZERO), repo.totalBalance(), repo.totalCredit());
    }

    @Transactional
    public ApartmentDtos.Response create(ApartmentDtos.Request r) {
        if (repo.existsByCodeIgnoreCase(r.code().trim())) throw ApiException.conflict("Ya existe un apartamento con ese código");
        Apartment a = new Apartment();
        apply(a, r);
        return ApartmentDtos.Response.of(repo.save(a));
    }

    @Transactional
    public ApartmentDtos.Response update(UUID id, ApartmentDtos.Request r) {
        Apartment a = repo.findOneById(id).orElseThrow(() -> ApiException.notFound("Apartamento"));
        if (repo.existsByCodeIgnoreCaseAndIdNot(r.code().trim(), id)) throw ApiException.conflict("Ya existe un apartamento con ese código");
        apply(a, r);   // cambiar la cuota solo afecta a las cuotas que se generen de ahora en adelante
        return ApartmentDtos.Response.of(a);
    }

    @Transactional
    public void setActive(UUID id, boolean active) {
        repo.findOneById(id).orElseThrow(() -> ApiException.notFound("Apartamento")).setActive(active);
    }

    private void apply(Apartment a, ApartmentDtos.Request r) {
        Owner owner = owners.load(r.ownerId());           // valida que el propietario pertenezca al mismo tenant
        if (!owner.isActive()) throw ApiException.business("El propietario está inactivo");
        a.setCode(r.code().trim());
        a.setDescription(r.description() == null || r.description().isBlank() ? null : r.description().trim());
        a.setOwner(owner);
        a.setFeeAmount(r.feeAmount());
    }
}
