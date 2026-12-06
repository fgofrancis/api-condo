package com.condo.payment;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService service;
    public PaymentController(PaymentService service) { this.service = service; }

    @GetMapping
    public Page<PaymentDtos.Response> list(@RequestParam(required = false) UUID apartmentId,
                                           @RequestParam(required = false) PaymentStatus status,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return service.list(apartmentId, status, from, to,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(Sort.Order.desc("paymentDate"), Sort.Order.desc("number"))));
    }

    @GetMapping("/{id}") public PaymentDtos.Response get(@PathVariable UUID id) { return service.get(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAnyRole('ADMIN','TREASURER')")
    public PaymentDtos.Response register(@Valid @RequestBody PaymentDtos.RegisterRequest r) { return service.register(r); }

    @PostMapping("/credit/apply/{apartmentId}") @PreAuthorize("hasAnyRole('ADMIN','TREASURER')")
    public PaymentDtos.CreditResult applyCredit(@PathVariable UUID apartmentId) { return service.applyCredit(apartmentId); }

    /** Anular es una acción sensible: solo ADMIN, con motivo obligatorio. */
    @PostMapping("/{id}/cancel") @PreAuthorize("hasRole('ADMIN')")
    public PaymentDtos.Response cancel(@PathVariable UUID id, @Valid @RequestBody PaymentDtos.CancelRequest r) {
        return service.cancel(id, r.reason());
    }
}