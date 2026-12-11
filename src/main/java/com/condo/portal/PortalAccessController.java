package com.condo.portal;

import com.condo.portal.PortalDtos.*;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Administración del acceso de propietarios: solo ADMIN del condominio. */
@RestController
@RequestMapping("/api/portal-access")
@PreAuthorize("hasRole('ADMIN')")
public class PortalAccessController {
    private final PortalAccessService service;
    public PortalAccessController(PortalAccessService service) { this.service = service; }

    @GetMapping public List<AccountRow> list() { return service.list(); }

    /** El token se devuelve UNA sola vez; no se guarda en claro ni se puede recuperar después. */
    @PostMapping("/owners/{ownerId}/invite")
    public ResponseEntity<Invite> invite(@PathVariable UUID ownerId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.invite(ownerId));
    }

    @PostMapping("/owners/{ownerId}/revoke")
    public void revoke(@PathVariable UUID ownerId) { service.revoke(ownerId); }
}
