package com.condo.fee;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/fees")
public class FeeController {
    private final FeeService service;
    public FeeController(FeeService service) { this.service = service; }

    @GetMapping
    public Page<FeeDtos.Response> list(@RequestParam(required = false) String period,
                                       @RequestParam(required = false) UUID apartmentId,
                                       @RequestParam(required = false) FeeStatus status,
                                       @RequestParam(required = false) FeeKind kind,
                                       @RequestParam(defaultValue = "false") boolean overdueOnly,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Order.desc("period"), Sort.Order.asc("apartment.code")));
        return service.list(period, apartmentId, status, kind, overdueOnly, pageable);
    }

    @PostMapping("/generate") @PreAuthorize("hasAnyRole('ADMIN','TREASURER')")
    public FeeDtos.GenerateResult generate(@Valid @RequestBody FeeDtos.GenerateRequest r) { return service.generate(r); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAnyRole('ADMIN','TREASURER')")
    public FeeDtos.Response create(@Valid @RequestBody FeeDtos.CreateRequest r) { return service.create(r); }

    @DeleteMapping("/{id}") @PreAuthorize("hasRole('ADMIN')")
    public void cancel(@PathVariable UUID id) { service.cancel(id); }

    @PostMapping("/{id}/waive") @PreAuthorize("hasRole('ADMIN')")
    public void waive(@PathVariable UUID id, @Valid @RequestBody FeeDtos.WaiveRequest r) { service.waive(id, r.reason()); }
}
