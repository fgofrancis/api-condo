package com.condo.payment;

import com.condo.apartment.Apartment;
import com.condo.apartment.ApartmentRepository;
import com.condo.fee.Fee;
import com.condo.fee.FeeCreditApplier;
import com.condo.fee.FeeRepository;
import com.condo.fee.FeeService;
import java.math.BigDecimal;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/**
 * Saldo a favor. Un pago que excede las cuotas pendientes deja un remanente en Payment.creditRemaining.
 * Cuando nacen cuotas nuevas, FeeService llama a applyCredit (llamada directa, misma transacción): el remanente
 * se aplica FIFO creando PaymentAllocation sobre el pago de origen. Así, anular ese pago revierte también lo que
 * consumió el crédito. El saldo y el crédito del apartamento se recalculan desde cuotas y pagos vigentes.
 * No depende de FeeService (evita ciclos): recalcula el saldo con FeeRepository.
 */
@Service
public class CreditService implements FeeCreditApplier {
    private static final Logger log = LoggerFactory.getLogger(CreditService.class);
    private final PaymentRepository payments;
    private final FeeRepository fees;

    public CreditService(PaymentRepository payments, FeeRepository fees) {
        this.payments = payments; this.fees = fees;
    }

    public void refreshCredit(Apartment a) {
        payments.flush();
        a.setCreditBalance(payments.creditTotal(a.getId()));
    }

    @Override
    public BigDecimal applyCredit(Apartment a) {
        BigDecimal applied = BigDecimal.ZERO;
        fees.flush();   // asegura que las cuotas recién creadas ya estén en base de datos
        List<Payment> sources = payments.findWithCredit(a.getId());
        if (!sources.isEmpty()) {
            for (Fee f : fees.findPayable(a.getId())) {
                for (Payment src : sources) {
                    if (f.remaining().signum() == 0) break;
                    BigDecimal available = src.getCreditRemaining();
                    if (available.signum() == 0) continue;
                    BigDecimal used = available.min(f.remaining());
                    f.applyPayment(used);
                    src.setCreditRemaining(available.subtract(used));
                    PaymentAllocation al = new PaymentAllocation();
                    al.setPayment(src); al.setFee(f); al.setAmount(used);
                    src.getAllocations().add(al);
                    applied = applied.add(used);
                }
            }
            if (applied.signum() > 0) log.info("Saldo a favor aplicado en apartamento {}: {}", a.getCode(), applied);
        }
        fees.flush();
        a.setBalance(fees.pendingTotal(a.getId()));
        refreshCredit(a);
        return applied;
    }
}
