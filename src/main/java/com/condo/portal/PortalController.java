package com.condo.portal;

import com.condo.fee.FeeStatus;
import com.condo.portal.PortalDtos.*;
import com.condo.statement.StatementDtos;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Solo propietarios (regla en la cadena de filtros + @PreAuthorize). Todo es de lectura. */
@RestController
@RequestMapping("/api/portal")
@PreAuthorize("hasRole('OWNER')")
public class PortalController {
    private final PortalService service;
    public PortalController(PortalService service) { this.service = service; }

    @GetMapping("/summary") public Summary summary() { return service.summary(); }

    @GetMapping("/apartments/{id}/fees")
    public Page<FeeRow> fees(@PathVariable UUID id, @RequestParam(required = false) FeeStatus status,
                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.fees(id, status, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Order.desc("dueDate"), Sort.Order.desc("period"))));
    }

    @GetMapping("/apartments/{id}/payments")
    public Page<PaymentRow> payments(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        return service.payments(id, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Order.desc("paymentDate"), Sort.Order.desc("number"))));
    }

    @GetMapping("/apartments/{id}/statement")
    public StatementDtos.Statement statement(@PathVariable UUID id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.statement(id, from, to);
    }
}
