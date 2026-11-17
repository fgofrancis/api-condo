package com.condo.apartment;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/apartments")
public class ApartmentController {
    private final ApartmentService service;
    public ApartmentController(ApartmentService service) { this.service = service; }

    @GetMapping
    public Page<ApartmentDtos.Response> list(@RequestParam(required = false) String q,
                                             @RequestParam(defaultValue = "false") boolean debtOnly,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return service.list(q, debtOnly, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("code")));
    }

    @GetMapping("/summary") public ApartmentDtos.Summary summary() { return service.summary(); }
    @GetMapping("/{id}") public ApartmentDtos.Response get(@PathVariable UUID id) { return service.get(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public ApartmentDtos.Response create(@Valid @RequestBody ApartmentDtos.Request r) { return service.create(r); }

    @PutMapping("/{id}") @PreAuthorize("hasRole('ADMIN')")
    public ApartmentDtos.Response update(@PathVariable UUID id, @Valid @RequestBody ApartmentDtos.Request r) { return service.update(id, r); }

    @PatchMapping("/{id}/active") @PreAuthorize("hasRole('ADMIN')")
    public void setActive(@PathVariable UUID id, @RequestParam boolean value) { service.setActive(id, value); }
}
