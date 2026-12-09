-- ===== Cuotas extraordinarias (aportes) =====
CREATE TABLE levies (
  id uuid PRIMARY KEY,
  tenant_id uuid NOT NULL REFERENCES tenants(id),
  name               varchar(100)  NOT NULL,
  description        varchar(300),
  approval_reference varchar(120),                         -- p. ej. acta de asamblea que la aprobó
  distribution       varchar(25)   NOT NULL,               -- FIXED_PER_APARTMENT | EQUAL_SPLIT | PROPORTIONAL_TO_FEE
  amount             numeric(14,2) NOT NULL CHECK (amount > 0),   -- por apartamento (FIXED) o total a repartir
  installments       int           NOT NULL CHECK (installments BETWEEN 1 AND 36),
  first_due_date     date          NOT NULL,
  apply_late_fee     boolean       NOT NULL DEFAULT false,
  apartments_count   int           NOT NULL,
  total_amount       numeric(16,2) NOT NULL,
  status             varchar(15)   NOT NULL,               -- ACTIVE | CANCELLED
  cancelled_at timestamptz, cancelled_by varchar(160), cancel_reason varchar(300),
  version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL, created_by varchar(160),
  updated_at timestamptz, updated_by varchar(160)
);
CREATE UNIQUE INDEX ux_levies_name ON levies(tenant_id, lower(name));

ALTER TABLE fees
  ADD COLUMN levy_id uuid REFERENCES levies(id),
  ADD COLUMN late_fee_applies boolean NOT NULL DEFAULT true;   -- ¿esta cuota puede generar recargo por mora?
CREATE INDEX ix_fees_levy ON fees(levy_id);
UPDATE fees SET late_fee_applies = false WHERE kind IN ('OPENING', 'LATE_FEE');
