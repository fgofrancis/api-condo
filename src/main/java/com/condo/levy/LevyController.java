package com.condo.levy;

import com.condo.levy.LevyDtos.*;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Cobrar a todos los propietarios es una decisión sensible: crear, simular y anular son solo para ADMIN. */
@RestController
@RequestMapping("/api/levies")
public class LevyController {
    private final LevyService service;
    public LevyController(LevyService service) { this.service = service; }

    @GetMapping
    public Page<Summary> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(Sort.Order.desc("createdAt"))));
    }

    @GetMapping("/{id}") public Detail get(@PathVariable UUID id) { return service.get(id); }

    @PostMapping("/preview") @PreAuthorize("hasRole('ADMIN')")
    public Preview preview(@Valid @RequestBody CreateRequest r) { return service.preview(r); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public Detail create(@Valid @RequestBody CreateRequest r) { return service.create(r); }

    @PostMapping("/{id}/cancel") @PreAuthorize("hasRole('ADMIN')")
    public Detail cancel(@PathVariable UUID id, @Valid @RequestBody CancelRequest r) { return service.cancel(id, r.reason()); }
}
