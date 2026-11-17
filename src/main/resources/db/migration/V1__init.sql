-- ===== Plataforma =====
CREATE TABLE tenants (
  id                  uuid PRIMARY KEY,
  code                varchar(40)  NOT NULL UNIQUE,
  name                varchar(150) NOT NULL,
  active              boolean      NOT NULL DEFAULT true,
  next_payment_number bigint       NOT NULL DEFAULT 1,
  created_at          timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE refresh_tokens (
  id         uuid PRIMARY KEY,
  user_id    uuid         NOT NULL,
  tenant_id  uuid         NOT NULL REFERENCES tenants(id),
  token_hash varchar(64)  NOT NULL UNIQUE,
  expires_at timestamptz  NOT NULL,
  revoked    boolean      NOT NULL DEFAULT false,
  created_at timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_refresh_user ON refresh_tokens(user_id);

-- ===== Tablas con tenant (discriminador tenant_id) =====
CREATE TABLE app_users (
  id uuid PRIMARY KEY,
  tenant_id uuid NOT NULL REFERENCES tenants(id),
  email varchar(160) NOT NULL,
  full_name varchar(150) NOT NULL,
  password_hash varchar(100) NOT NULL,
  role varchar(20) NOT NULL,
  enabled boolean NOT NULL DEFAULT true,
  failed_attempts int NOT NULL DEFAULT 0,
  locked_until timestamptz,
  version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL, created_by varchar(160),
  updated_at timestamptz, updated_by varchar(160)
);
CREATE UNIQUE INDEX ux_users_email ON app_users(tenant_id, lower(email));

CREATE TABLE owners (
  id uuid PRIMARY KEY,
  tenant_id uuid NOT NULL REFERENCES tenants(id),
  full_name varchar(150) NOT NULL,
  document_id varchar(30) NOT NULL,
  email varchar(160),
  phone varchar(30),
  active boolean NOT NULL DEFAULT true,
  version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL, created_by varchar(160),
  updated_at timestamptz, updated_by varchar(160)
);
CREATE UNIQUE INDEX ux_owners_doc ON owners(tenant_id, document_id);

CREATE TABLE apartments (
  id uuid PRIMARY KEY,
  tenant_id uuid NOT NULL REFERENCES tenants(id),
  code varchar(30) NOT NULL,
  description varchar(200),
  owner_id uuid NOT NULL REFERENCES owners(id),
  fee_amount numeric(14,2) NOT NULL CHECK (fee_amount >= 0),
  balance numeric(14,2) NOT NULL DEFAULT 0 CHECK (balance >= 0),
  active boolean NOT NULL DEFAULT true,
  version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL, created_by varchar(160),
  updated_at timestamptz, updated_by varchar(160)
);
CREATE UNIQUE INDEX ux_apartments_code ON apartments(tenant_id, lower(code));
CREATE INDEX ix_apartments_owner ON apartments(owner_id);

CREATE TABLE fees (
  id uuid PRIMARY KEY,
  tenant_id uuid NOT NULL REFERENCES tenants(id),
  apartment_id uuid NOT NULL REFERENCES apartments(id),
  period varchar(7) NOT NULL,
  concept varchar(120) NOT NULL,
  amount numeric(14,2) NOT NULL CHECK (amount > 0),
  paid_amount numeric(14,2) NOT NULL DEFAULT 0,
  due_date date NOT NULL,
  status varchar(15) NOT NULL,
  version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL, created_by varchar(160),
  updated_at timestamptz, updated_by varchar(160),
  CHECK (paid_amount >= 0 AND paid_amount <= amount)
);
CREATE UNIQUE INDEX ux_fees_period ON fees(tenant_id, apartment_id, period, concept);
CREATE INDEX ix_fees_apartment_status ON fees(apartment_id, status);

CREATE TABLE payments (
  id uuid PRIMARY KEY,
  tenant_id uuid NOT NULL REFERENCES tenants(id),
  apartment_id uuid NOT NULL REFERENCES apartments(id),
  number bigint NOT NULL,
  amount numeric(14,2) NOT NULL CHECK (amount > 0),
  payment_date date NOT NULL,
  method varchar(15) NOT NULL,
  reference varchar(80),
  notes varchar(300),
  status varchar(15) NOT NULL,
  cancelled_at timestamptz,
  cancelled_by varchar(160),
  cancel_reason varchar(300),
  version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL, created_by varchar(160),
  updated_at timestamptz, updated_by varchar(160)
);
CREATE UNIQUE INDEX ux_payments_number ON payments(tenant_id, number);
CREATE INDEX ix_payments_apartment ON payments(apartment_id, payment_date);

CREATE TABLE payment_allocations (
  id uuid PRIMARY KEY,
  tenant_id uuid NOT NULL REFERENCES tenants(id),
  payment_id uuid NOT NULL REFERENCES payments(id),
  fee_id uuid NOT NULL REFERENCES fees(id),
  amount numeric(14,2) NOT NULL CHECK (amount > 0),
  version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL, created_by varchar(160),
  updated_at timestamptz, updated_by varchar(160)
);
CREATE INDEX ix_alloc_payment ON payment_allocations(payment_id);
CREATE INDEX ix_alloc_fee ON payment_allocations(fee_id);
