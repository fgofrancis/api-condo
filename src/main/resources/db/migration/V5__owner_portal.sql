-- ===== Portal del propietario =====
ALTER TABLE app_users
  ADD COLUMN owner_id  uuid REFERENCES owners(id),
  ADD COLUMN activated boolean NOT NULL DEFAULT true;
CREATE UNIQUE INDEX ux_users_owner ON app_users(tenant_id, owner_id) WHERE owner_id IS NOT NULL;

CREATE TABLE account_tokens (
  id          uuid PRIMARY KEY,
  tenant_id   uuid        NOT NULL REFERENCES tenants(id),
  user_id     uuid        NOT NULL,
  token_hash  varchar(64) NOT NULL UNIQUE,
  expires_at  timestamptz NOT NULL,
  used_at     timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_account_tokens_user ON account_tokens(user_id);
