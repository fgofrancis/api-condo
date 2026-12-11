package com.condo.portal;

import com.condo.portal.PortalDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Endpoints públicos (sin sesión), protegidos por un token de 256 bits de un solo uso. */
@RestController
@RequestMapping("/api/auth")
public class ActivationController {
    private final ActivationService service;
    public ActivationController(ActivationService service) { this.service = service; }

    @PostMapping("/activation/check")
    public ResponseEntity<ActivationInfo> check(@Valid @RequestBody TokenRequest r) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.check(r.token()));
    }

    @PostMapping("/activate")
    public ResponseEntity<ActivationInfo> activate(@Valid @RequestBody ActivateRequest r) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.activate(r.token(), r.password()));
    }
}
