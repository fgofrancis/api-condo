package com.condo.tenant;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** Un condominio. No lleva @TenantId: es la entidad raíz del particionado. */
@Entity @Table(name = "tenants") @Getter @Setter
public class Tenant {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(nullable = false, unique = true) private String code;
    @Column(nullable = false) private String name;
    private String address;
    @Column(name = "contact_email") private String contactEmail;
    private String phone;
    private boolean active = true;
    @Column(name = "next_payment_number", nullable = false) private long nextPaymentNumber = 1;
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();
}
