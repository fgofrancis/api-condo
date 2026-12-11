package com.condo.platform;

import com.condo.common.ApiException;
import com.condo.common.TenantScope;
import com.condo.owner.OwnerService;
import com.condo.platform.TenantAdminDtos.*;
import com.condo.tenant.Tenant;
import com.condo.tenant.TenantRepository;
import com.condo.user.AppUser;
import com.condo.user.RefreshTokenRepository;
import com.condo.user.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;


/**
 * Gestión de condominios por el operador de la plataforma.
 * Sin @Transactional a nivel de clase: al operar sobre usuarios de un condominio se fija el tenant con
 * TenantScope antes de que Hibernate abra la sesión (mismo motivo que AuthService).
 * Los condominios no se borran (hay contabilidad): se suspenden, lo que bloquea el acceso y cierra sesiones.
 */
@Service
public class TenantAdminService {
    private static final Logger log = LoggerFactory.getLogger(TenantAdminService.class);
    private static final Set<String> RESERVED = Set.of("platform", "admin", "api", "www", "root", "system", "login");

    private final TenantRepository tenants;
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final NamedParameterJdbcTemplate jdbc;

    public TenantAdminService(TenantRepository tenants, UserRepository users, RefreshTokenRepository refreshTokens,
                              PasswordEncoder encoder, NamedParameterJdbcTemplate jdbc) {
        this.tenants = tenants; this.users = users; this.refreshTokens = refreshTokens; this.encoder = encoder; this.jdbc = jdbc;
    }

    private record Stats(long apartments, BigDecimal balance, long users) {}

    // ---------------- Condominios ----------------
    public Page<TenantResponse> list(String q, Pageable pageable) {
        Page<Tenant> page = tenants.search(OwnerService.like(q), pageable);
        Map<UUID, Stats> stats = stats(page.getContent().stream().map(Tenant::getId).toList());
        return page.map(t -> toResponse(t, stats.get(t.getId())));
    }

    public TenantResponse get(UUID id) {
        Tenant t = load(id);
        return toResponse(t, stats(List.of(id)).get(id));
    }

    public TenantResponse create(CreateRequest r) {
        String code = r.code().trim().toLowerCase();
        if (RESERVED.contains(code)) throw ApiException.business("Ese código está reservado");
        if (tenants.existsByCodeIgnoreCase(code)) throw ApiException.conflict("Ya existe un condominio con ese código");

        Tenant t = new Tenant();
        t.setCode(code); t.setName(r.name().trim());
        apply(t, r.address(), r.contactEmail(), r.phone());
        Tenant saved = tenants.save(t);
        try {
            TenantScope.run(saved.getId(), () -> users.save(newUser(r.admin().fullName(), r.admin().email(), com.condo.user.Role.ADMIN, r.admin().password())));
        } catch (RuntimeException e) {
            tenants.deleteById(saved.getId());   // compensación: no dejar un condominio sin administrador
            throw e;
        }
        log.info("Condominio '{}' creado", code);
        return toResponse(saved, new Stats(0, BigDecimal.ZERO, 1));
    }

    public TenantResponse update(UUID id, UpdateRequest r) {
        Tenant t = load(id);
        t.setName(r.name().trim());
        apply(t, r.address(), r.contactEmail(), r.phone());
        tenants.save(t);
        return toResponse(t, stats(List.of(id)).get(id));
    }

    public void setActive(UUID id, boolean active) {
        Tenant t = load(id);
        t.setActive(active);
        tenants.save(t);
        if (!active) refreshTokens.revokeAllForTenant(id);   // el access token vigente caduca en minutos
        log.info("Condominio '{}' {}", t.getCode(), active ? "reactivado" : "suspendido");
    }

    // ---------------- Usuarios de un condominio ----------------
    public List<UserResponse> users(UUID tenantId) {
        load(tenantId);
        Instant now = Instant.now();
        return TenantScope.run(tenantId, () -> users.findAll(Sort.by("fullName"))).stream()
                .map(u -> new UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.isEnabled(), u.isLocked(now))).toList();
    }

    public UserResponse createUser(UUID tenantId, UserRequest r) {
        load(tenantId);
        if (r.role() == com.condo.user.Role.OWNER) throw ApiException.business("Los accesos de propietarios se crean desde el condominio (Propietarios → Invitar al portal)");
        AppUser saved = TenantScope.run(tenantId, () -> {
            if (users.findByEmailIgnoreCase(r.email().trim()).isPresent()) throw ApiException.conflict("Ya existe un usuario con ese correo");
            return users.save(newUser(r.fullName(), r.email(), r.role(), r.password()));
        });
        return new UserResponse(saved.getId(), saved.getEmail(), saved.getFullName(), saved.getRole(), saved.isEnabled(), false);
    }

    public void resetPassword(UUID tenantId, UUID userId, String password) {
        load(tenantId);
        TenantScope.run(tenantId, () -> {
            AppUser u = users.findOneById(userId).orElseThrow(() -> ApiException.notFound("Usuario"));
            u.setPasswordHash(encoder.encode(password));
            u.resetFailures();
            return users.save(u);
        });
        refreshTokens.revokeAllForUser(userId);   // fuerza a iniciar sesión de nuevo en todos los dispositivos
    }

    public void setUserEnabled(UUID tenantId, UUID userId, boolean enabled) {
        load(tenantId);
        TenantScope.run(tenantId, () -> {
            AppUser u = users.findOneById(userId).orElseThrow(() -> ApiException.notFound("Usuario"));
            u.setEnabled(enabled);
            return users.save(u);
        });
        if (!enabled) refreshTokens.revokeAllForUser(userId);
    }

    // ---------------- helpers ----------------
    private Tenant load(UUID id) { return tenants.findById(id).orElseThrow(() -> ApiException.notFound("Condominio")); }

    private AppUser newUser(String fullName, String email, com.condo.user.Role role, String password) {
        AppUser u = new AppUser();
        u.setFullName(fullName.trim()); u.setEmail(email.trim()); u.setRole(role);
        u.setPasswordHash(encoder.encode(password));
        return u;
    }

    private void apply(Tenant t, String address, String contactEmail, String phone) {
        t.setAddress(blank(address)); t.setContactEmail(blank(contactEmail)); t.setPhone(blank(phone));
    }
    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private TenantResponse toResponse(Tenant t, Stats s) {
        Stats st = s == null ? new Stats(0, BigDecimal.ZERO, 0) : s;
        return new TenantResponse(t.getId(), t.getCode(), t.getName(), t.getAddress(), t.getContactEmail(), t.getPhone(),
                t.isActive(), t.getCreatedAt(), st.apartments(), st.balance(), st.users());
    }

    /** Métricas agregadas entre condominios: SQL nativo explícito por tenant_id (el filtro de Hibernate no aplica ni se necesita). */
    private Map<UUID, Stats> stats(Collection<UUID> ids) {
        Map<UUID, Stats> out = new HashMap<>();
        if (ids.isEmpty()) return out;
        jdbc.query("""
                select t.id,
                  (select count(*) from apartments a where a.tenant_id = t.id and a.active) as apartments,
                  (select coalesce(sum(a.balance), 0) from apartments a where a.tenant_id = t.id) as balance,
                  (select count(*) from app_users u where u.tenant_id = t.id and u.enabled) as users
                from tenants t where t.id in (:ids)
                """, new MapSqlParameterSource("ids", ids),
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> { out.put(rs.getObject("id", UUID.class), new Stats(rs.getLong("apartments"), rs.getBigDecimal("balance"), rs.getLong("users"))); });
        return out;
    }
}
