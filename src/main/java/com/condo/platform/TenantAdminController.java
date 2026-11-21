package com.condo.platform;

import com.condo.platform.TenantAdminDtos.*;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Solo accesible con rol PLATFORM_ADMIN (doble control: regla de la cadena de filtros + @PreAuthorize). */
@RestController
@RequestMapping("/api/platform/tenants")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class TenantAdminController {
    private final TenantAdminService service;
    public TenantAdminController(TenantAdminService service) { this.service = service; }

    @GetMapping
    public Page<TenantResponse> list(@RequestParam(required = false) String q,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        return service.list(q, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("name")));
    }

    @GetMapping("/{id}") public TenantResponse get(@PathVariable UUID id) { return service.get(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public TenantResponse create(@Valid @RequestBody CreateRequest r) { return service.create(r); }

    @PutMapping("/{id}")
    public TenantResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest r) { return service.update(id, r); }

    @PatchMapping("/{id}/active")
    public void setActive(@PathVariable UUID id, @RequestParam boolean value) { service.setActive(id, value); }

    @GetMapping("/{id}/users") public List<UserResponse> users(@PathVariable UUID id) { return service.users(id); }

    @PostMapping("/{id}/users") @ResponseStatus(HttpStatus.CREATED)
    public UserResponse createUser(@PathVariable UUID id, @Valid @RequestBody UserRequest r) { return service.createUser(id, r); }

    @PutMapping("/{id}/users/{userId}/password")
    public void resetPassword(@PathVariable UUID id, @PathVariable UUID userId, @Valid @RequestBody PasswordRequest r) {
        service.resetPassword(id, userId, r.password());
    }

    @PatchMapping("/{id}/users/{userId}/enabled")
    public void setUserEnabled(@PathVariable UUID id, @PathVariable UUID userId, @RequestParam boolean value) {
        service.setUserEnabled(id, userId, value);
    }
}
