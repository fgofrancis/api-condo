package com.condo.latefee;

import com.condo.latefee.LateFeeDtos.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/api/late-fees")
public class LateFeeController {
    private final LateFeeService service;
    public LateFeeController(LateFeeService service) { this.service = service; }

    @GetMapping("/policy") public PolicyResponse policy() { return service.policy(); }

    @PutMapping("/policy") @PreAuthorize("hasRole('ADMIN')")
    public PolicyResponse savePolicy(@Valid @RequestBody PolicyRequest r) { return service.savePolicy(r); }

    /** Simulación: muestra qué recargos se generarían, sin escribir nada. */
    @GetMapping("/preview") @PreAuthorize("hasAnyRole('ADMIN','TREASURER')")
    public Preview preview(@RequestParam(required = false) @Pattern(regexp = LateFeeDtos.PERIOD) String period) {
        return service.preview(period);
    }

    @PostMapping("/generate") @PreAuthorize("hasAnyRole('ADMIN','TREASURER')")
    public GenerateResult generate(@Valid @RequestBody GenerateRequest r) { return service.generate(r.period()); }
}
