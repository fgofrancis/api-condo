package com.condo.owner;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/owners")
public class OwnerController {
    private final OwnerService service;
    public OwnerController(OwnerService service) { this.service = service; }

    @GetMapping
    public Page<OwnerDtos.Response> list(@RequestParam(required = false) String q,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return service.list(q, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("fullName")));
    }

    @GetMapping("/{id}")
    public OwnerDtos.Response get(@PathVariable UUID id) { return service.get(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public OwnerDtos.Response create(@Valid @RequestBody OwnerDtos.Request r) { return service.create(r); }

    @PutMapping("/{id}") @PreAuthorize("hasRole('ADMIN')")
    public OwnerDtos.Response update(@PathVariable UUID id, @Valid @RequestBody OwnerDtos.Request r) { return service.update(id, r); }

    @PatchMapping("/{id}/active") @PreAuthorize("hasRole('ADMIN')")
    public void setActive(@PathVariable UUID id, @RequestParam boolean value) { service.setActive(id, value); }
}
