package com.condo.statement;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class StatementDtos {
    private StatementDtos() {}
    public enum Type { FEE, EXTRA, LATE_FEE, PAYMENT, PAYMENT_VOID }
    public record Movement(LocalDate date, Type type, String description, String reference,
                           BigDecimal debit, BigDecimal credit, BigDecimal balance) {}
    public record ApartmentInfo(UUID id, String code, String description, BigDecimal feeAmount, BigDecimal currentBalance, BigDecimal creditBalance) {}
    public record OwnerInfo(UUID id, String fullName, String documentId, String email, String phone) {}
    public record Statement(ApartmentInfo apartment, OwnerInfo owner, LocalDate from, LocalDate to, Instant generatedAt,
                            BigDecimal openingBalance, BigDecimal totalDebits, BigDecimal totalCredits, BigDecimal closingBalance,
                            BigDecimal overdueAmount, List<Movement> movements) {}
}