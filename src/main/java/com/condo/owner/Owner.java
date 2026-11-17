package com.condo.owner;

import com.condo.common.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "owners") @Getter @Setter
public class Owner extends TenantEntity {
    @Column(name = "full_name", nullable = false) private String fullName;
    @Column(name = "document_id", nullable = false) private String documentId;
    private String email;
    private String phone;
    private boolean active = true;
}
