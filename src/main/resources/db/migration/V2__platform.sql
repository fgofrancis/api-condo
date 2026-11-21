-- Datos de contacto del condominio
ALTER TABLE tenants
  ADD COLUMN address       varchar(250),
  ADD COLUMN contact_email varchar(160),
  ADD COLUMN phone         varchar(30);

-- Administradores de la plataforma: viven FUERA de cualquier condominio (sin tenant_id)
CREATE TABLE platform_admins (
  id              uuid PRIMARY KEY,
  email           varchar(160) NOT NULL,
  full_name       varchar(150) NOT NULL,
  password_hash   varchar(100) NOT NULL,
  enabled         boolean      NOT NULL DEFAULT true,
  failed_attempts int          NOT NULL DEFAULT 0,
  locked_until    timestamptz,
  version         bigint       NOT NULL DEFAULT 0,
  created_at      timestamptz  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_platform_admin_email ON platform_admins(lower(email));

-- Los refresh tokens también sirven a los administradores de plataforma
ALTER TABLE refresh_tokens ALTER COLUMN tenant_id DROP NOT NULL;
ALTER TABLE refresh_tokens ADD COLUMN platform boolean NOT NULL DEFAULT false;
