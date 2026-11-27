
## Construccion de un SaaS de Condominios
1. Tenants
2. Usuarios
3. Apartamentos
4. Cuotas
5. Pagos

## Manejo de Data
✅ Flyway
✅ SQL versionado
✅ Hibernate validate
❌ Hibernate update

## El Software está pensado en;
1. Neon
2. Producción
3. Múltiples clientes
4. Despliegues futuros

Nota:
De hecho, viendo tu V1__init.sql, diría que el proyecto ya está estructurado
con mentalidad de producción. Yo no volvería a ddl-auto:update; 
dejaría a Hibernate validar y a Flyway gobernar completamente
el esquema de la base de datos.

## Manejo de multi-tenants
@TenantId  - Anotacion en public abstract class TenantEntity{} 
+
TenantIdentifierResolver - Clase
+
TenantContext - Clase


¿Quién llena cada uno?

## Campo	Quién lo llena
id	        Hibernate (@GeneratedValue)
tenantId	Hibernate + TenantContext + TenantIdentifierResolver + @TenantId
version	    Hibernate (@Version)
createdAt	AuditingEntityListener (@CreatedDate)
updatedAt	AuditingEntityListener (@LastModifiedDate)
createdBy	AuditorAware (@CreatedBy)
updatedBy	AuditorAware (@LastModifiedBy)

### @TenantId no guarda el tenant por sí sola.
#### La magia completa es:
TenantContext.set(...)
↓
ThreadLocal
↓
TenantIdentifierResolver
↓
Hibernate
↓
@TenantId
↓
tenant_id en la BD

## ¿Dónde se llena el tenantId heredado desde TenantEntity en Owner?
La respuesta precisa es:
1. AuthService fija el tenant
   TenantContext.set(tenantId);

2. TenantContext guarda el tenant
   ThreadLocal

3. TenantIdentifierResolver lo recupera
   TenantContext.get()

4. Hibernate obtiene el tenant actual
   resolveCurrentTenantIdentifier()

5. @TenantId lo usa, Cuando haces:
   repository.save(owner);Hibernate automáticamente asigna:
   owner.tenantId = tenantActual

### El flujo completo
Login
↓
AuthService
↓
JWT con tenant_id
↓
Cliente Angular

-----------------------

Nueva petición
↓
TenantFilter
↓
extrae tenant_id del JWT
↓
TenantContext.set(...)
↓
OwnerController
↓
OwnerService
↓
OwnerRepository
↓
Hibernate pregunta:
"¿Cuál es el tenant actual?"
↓
TenantIdentifierResolver
↓
TenantContext.get()
↓
@TenantId
↓
tenant_id se agrega automáticamente
↓
PostgreSQL
↓
TenantContext.clear()

Nota: Todo el aislamiento entre condominios depende de esa cadena. 
Si una sola pieza falla, el multitenancy deja de funcionar correctamente.
Pero con este diseño, el desarrollador del módulo owner no tiene que 
preocuparse por el tenant_id; Hibernate lo maneja por él. 🚀

## Uso de git para control de versiones y cambios
- subir cambios a github
  git add .
  git commit -m "msg"
  git push

- Crear ramas para trabajar el nuevo cambio y no afectar la rama principal del proyeto
  # Verificar estado
git status

# Actualizar main
git pull origin main

# Crear rama
git checkout -b feature-platform-admin

# Trabajar...

git add .

git commit -m "Implementa administración de plataforma"

# Subir rama
git push -u origin feature-platform-admin
