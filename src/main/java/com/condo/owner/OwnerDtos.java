package com.condo.owner;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class OwnerDtos {
    private OwnerDtos() {}
    public record Request(
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 150) String fullName,
            @NotBlank(message = "El documento es obligatorio") @Size(max = 30) String documentId,
            @Email(message = "Correo inválido") @Size(max = 160) String email,
            @Size(max = 30) String phone) {}

    public record Response(UUID id, String fullName, String documentId, String email, String phone, boolean active) {
        public static Response of(Owner o) {
            return new Response(o.getId(), o.getFullName(), o.getDocumentId(), o.getEmail(), o.getPhone(), o.isActive());
        }
    }
}
