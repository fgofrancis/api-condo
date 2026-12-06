-- ===== Saldo a favor (pagos adelantados) =====
ALTER TABLE apartments
  ADD COLUMN credit_balance numeric(14,2) NOT NULL DEFAULT 0 CHECK (credit_balance >= 0);

ALTER TABLE payments
  ADD COLUMN credit_amount    numeric(14,2) NOT NULL DEFAULT 0 CHECK (credit_amount >= 0),
  ADD COLUMN credit_remaining numeric(14,2) NOT NULL DEFAULT 0 CHECK (credit_remaining >= 0);
ALTER TABLE payments ADD CONSTRAINT ck_payment_credit CHECK (credit_remaining <= credit_amount);

-- ===== Tipos de cuota y recargos por mora =====
ALTER TABLE fees
  ADD COLUMN kind          varchar(15) NOT NULL DEFAULT 'REGULAR',   -- REGULAR | LATE_FEE | OPENING
  ADD COLUMN source_fee_id uuid REFERENCES fees(id),                  -- cuota vencida que originó el recargo
  ADD COLUMN waive_reason  varchar(300),
  ADD COLUMN waived_by     varchar(160),
  ADD COLUMN waived_at     timestamptz;
CREATE INDEX ix_fees_source ON fees(source_fee_id);
CREATE INDEX ix_fees_kind_status ON fees(kind, status, due_date);
-- Los saldos iniciales importados no generan mora retroactiva
UPDATE fees SET kind = 'OPENING' WHERE concept = 'Saldo inicial';

-- ===== Política de mora (una por condominio) =====
CREATE TABLE late_fee_policies (
  id uuid PRIMARY KEY,
  tenant_id uuid NOT NULL REFERENCES tenants(id),
  enabled     boolean       NOT NULL DEFAULT false,
  type        varchar(10)   NOT NULL,                       -- PERCENT | FIXED
  value       numeric(12,4) NOT NULL CHECK (value > 0),
  grace_days  int           NOT NULL DEFAULT 0 CHECK (grace_days BETWEEN 0 AND 90),
  cap_percent numeric(7,2)  CHECK (cap_percent IS NULL OR cap_percent > 0),
  version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL, created_by varchar(160),
  updated_at timestamptz, updated_by varchar(160)
);
CREATE UNIQUE INDEX ux_late_policy_tenant ON late_fee_policies(tenant_id);
