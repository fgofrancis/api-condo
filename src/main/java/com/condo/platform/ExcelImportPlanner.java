package com.condo.platform;

import com.condo.platform.ImportDtos.Issue;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.util.IOUtils;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Lee y valida el Excel de carga inicial y produce un "plan" en memoria (nada se escribe aquí).
 * Hoja «Apartamentos» (obligatoria): una fila por apartamento con los datos de su propietario, cuota mensual y saldo pendiente.
 * Hoja «Cuotas pendientes» (opcional): detalle por periodo del saldo de cada apartamento.
 * Regla de oro del modelo: saldo del apartamento = suma de lo pendiente de sus cuotas. Por eso, si no hay detalle,
 * el saldo se carga como UNA cuota «Saldo inicial» a la fecha de corte.
 */
@Component
public class ExcelImportPlanner {
    private static final Logger log = LoggerFactory.getLogger(ExcelImportPlanner.class);
    static final String SHEET_APTS = "Apartamentos", SHEET_FEES = "Cuotas pendientes";
    static final String DEFAULT_CONCEPT = "Cuota de mantenimiento", INITIAL_CONCEPT = "Saldo inicial";
    static final int MAX_APARTMENTS = 2000, MAX_FEES = 20000, MAX_ISSUES = 300;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PERIOD = Pattern.compile("^(\\d{4})-(\\d{1,2})$");
    private static final Pattern PERIOD_ALT = Pattern.compile("^(\\d{1,2})/(\\d{4})$");

    static { // defensa frente a "zip bombs" en el .xlsx
        ZipSecureFile.setMinInflateRatio(0.01);
        ZipSecureFile.setMaxEntrySize(100_000_000L);
        IOUtils.setByteArrayMaxOverride(50_000_000);
    }

    public record OwnerRow(String doc, String name, String email, String phone) {}
    public record AptRow(int row, String code, String description, String ownerDoc, BigDecimal feeAmount, BigDecimal balance) {}
    public record FeeRow(String code, String period, String concept, BigDecimal amount, LocalDate due) {}

    public static final class Plan {
        public final Map<String, OwnerRow> owners = new LinkedHashMap<>();
        public final List<AptRow> apartments = new ArrayList<>();
        public final List<FeeRow> fees = new ArrayList<>();
        public final List<Issue> issues = new ArrayList<>();
        public int errors, warnings;
        public boolean truncated;

        void error(String sheet, Integer row, String field, String msg) { errors++; add(new Issue(sheet, row, field, msg, true)); }
        void warn(String sheet, Integer row, String field, String msg) { warnings++; add(new Issue(sheet, row, field, msg, false)); }
        private void add(Issue i) { if (issues.size() < MAX_ISSUES) issues.add(i); else truncated = true; }
    }

    static String key(String s) { return s.toLowerCase(Locale.ROOT); }

    public Plan plan(InputStream in, LocalDate cutoff) {
        Plan p = new Plan();
        try (Workbook wb = new XSSFWorkbook(in)) {
            Sheet apts = wb.getSheet(SHEET_APTS);
            if (apts == null) { p.error(null, null, null, "Falta la hoja «" + SHEET_APTS + "». Usa la plantilla oficial."); return p; }
            readApartments(apts, p);
            Sheet fees = wb.getSheet(SHEET_FEES);
            Set<String> codes = new HashSet<>();
            p.apartments.forEach(a -> codes.add(key(a.code())));
            Map<String, List<FeeRow>> detail = fees == null ? Map.of() : readFees(fees, p, codes, cutoff);
            consolidate(p, detail, cutoff);
            if (p.apartments.isEmpty() && p.errors == 0) p.error(SHEET_APTS, null, null, "No se encontraron apartamentos en el archivo");
        } catch (IOException | RuntimeException e) {
            log.warn("No se pudo leer el Excel de importación: {}", e.toString());
            p.error(null, null, null, "No se pudo leer el archivo. Verifica que sea un .xlsx válido y no esté protegido con contraseña.");
        }
        return p;
    }

    // ---------------- Hoja Apartamentos ----------------
    private void readApartments(Sheet s, Plan p) {
        if (!headerOk(s, p, SHEET_APTS, "apartamento", "descripcion", "documento", "nombre", "correo", "telefono", "cuota", "saldo")) return;
        Set<String> codes = new HashSet<>();
        int n = 0;
        for (int i = 1; i <= s.getLastRowNum(); i++) {
            Row r = s.getRow(i);
            if (isBlank(r, 8)) continue;
            int row = i + 1;
            if (++n > MAX_APARTMENTS) { p.error(SHEET_APTS, row, null, "Máximo " + MAX_APARTMENTS + " apartamentos por archivo"); break; }
            int before = p.errors;
            String code = text(r, 0, p, SHEET_APTS, row, "Apartamento", 30, true);
            String desc = text(r, 1, p, SHEET_APTS, row, "Descripción", 200, false);
            String doc = text(r, 2, p, SHEET_APTS, row, "Documento propietario", 30, true);
            String name = text(r, 3, p, SHEET_APTS, row, "Nombre propietario", 150, true);
            String email = text(r, 4, p, SHEET_APTS, row, "Correo", 160, false);
            String phone = text(r, 5, p, SHEET_APTS, row, "Teléfono", 30, false);
            BigDecimal fee = money(r, 6, p, SHEET_APTS, row, "Cuota mensual", true);
            BigDecimal balance = money(r, 7, p, SHEET_APTS, row, "Saldo pendiente", false);
            if (email != null && !EMAIL.matcher(email).matches()) p.error(SHEET_APTS, row, "Correo", "Correo inválido");
            if (code != null && !codes.add(key(code))) p.error(SHEET_APTS, row, "Apartamento", "Código duplicado en el archivo");
            if (p.errors > before) continue;

            OwnerRow ex = p.owners.get(key(doc));
            if (ex == null) p.owners.put(key(doc), new OwnerRow(doc, name, email, phone));
            else {
                if (!ex.name().equalsIgnoreCase(name))
                    p.warn(SHEET_APTS, row, "Nombre propietario", "El documento ya pertenece a «" + ex.name() + "»; se usará ese propietario");
                p.owners.put(key(doc), new OwnerRow(doc, ex.name(), ex.email() != null ? ex.email() : email, ex.phone() != null ? ex.phone() : phone));
            }
            if (fee.signum() == 0) p.warn(SHEET_APTS, row, "Cuota mensual", "Cuota en 0: el apartamento no entrará en la generación mensual de cuotas");
            p.apartments.add(new AptRow(row, code, desc, doc, fee, balance));
        }
    }

    // ---------------- Hoja Cuotas pendientes ----------------
    private Map<String, List<FeeRow>> readFees(Sheet s, Plan p, Set<String> aptCodes, LocalDate cutoff) {
        Map<String, List<FeeRow>> out = new HashMap<>();
        if (!headerOk(s, p, SHEET_FEES, "apartamento", "periodo", "concepto", "monto", "vencimiento")) return out;
        Set<String> seen = new HashSet<>();
        YearMonth cut = YearMonth.from(cutoff);
        int n = 0;
        for (int i = 1; i <= s.getLastRowNum(); i++) {
            Row r = s.getRow(i);
            if (isBlank(r, 5)) continue;
            int row = i + 1;
            if (++n > MAX_FEES) { p.error(SHEET_FEES, row, null, "Máximo " + MAX_FEES + " cuotas por archivo"); break; }
            int before = p.errors;
            String code = text(r, 0, p, SHEET_FEES, row, "Apartamento", 30, true);
            YearMonth period = period(r, 1, p, row);
            String concept = text(r, 2, p, SHEET_FEES, row, "Concepto", 120, false);
            BigDecimal amount = money(r, 3, p, SHEET_FEES, row, "Monto", true);
            LocalDate due = date(r, 4, p, SHEET_FEES, row, "Vencimiento");
            if (code != null && !aptCodes.contains(key(code))) p.error(SHEET_FEES, row, "Apartamento", "«" + code + "» no existe en la hoja Apartamentos");
            if (amount != null && amount.signum() == 0) p.error(SHEET_FEES, row, "Monto", "Debe ser mayor que cero");
            if (p.errors > before) continue;
            if (concept == null) concept = DEFAULT_CONCEPT;
            if (!seen.add(key(code) + "|" + period + "|" + key(concept)))
                { p.error(SHEET_FEES, row, "Periodo", "Cuota repetida para ese apartamento, periodo y concepto"); continue; }
            if (period.isAfter(cut)) p.warn(SHEET_FEES, row, "Periodo", "El periodo es posterior a la fecha de corte");
            out.computeIfAbsent(key(code), k -> new ArrayList<>())
               .add(new FeeRow(code, period.toString(), concept, amount, due != null ? due : period.atEndOfMonth()));
        }
        return out;
    }

    // ---------------- Consolidación saldo = suma de cuotas ----------------
    private void consolidate(Plan p, Map<String, List<FeeRow>> detail, LocalDate cutoff) {
        List<AptRow> declared = new ArrayList<>(p.apartments);
        p.apartments.clear();
        for (AptRow a : declared) {
            List<FeeRow> rows = detail.get(key(a.code()));
            BigDecimal balance;
            if (rows != null && !rows.isEmpty()) {
                balance = rows.stream().map(FeeRow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
                if (a.balance() != null && a.balance().signum() > 0 && a.balance().compareTo(balance) != 0) {
                    p.error(SHEET_APTS, a.row(), "Saldo pendiente", "El saldo (" + a.balance() + ") no coincide con la suma de sus cuotas pendientes (" + balance + ")");
                    continue;
                }
                p.fees.addAll(rows);
            } else if (a.balance() != null && a.balance().signum() > 0) {
                balance = a.balance();
                p.fees.add(new FeeRow(a.code(), YearMonth.from(cutoff).toString(), INITIAL_CONCEPT, balance, cutoff));
            } else balance = BigDecimal.ZERO;
            p.apartments.add(new AptRow(a.row(), a.code(), a.description(), a.ownerDoc(), a.feeAmount(), balance));
        }
    }

    // ---------------- Lectura de celdas ----------------
    private static boolean headerOk(Sheet s, Plan p, String sheet, String... expected) {
        Row h = s.getRow(0);
        for (int k = 0; k < expected.length; k++) {
            Object v = h == null ? null : value(h.getCell(k));
            if (v == null || !norm(asString(v)).startsWith(expected[k])) {
                p.error(sheet, 1, null, "Encabezado de la columna " + (char) ('A' + k) + " inválido (se esperaba «" + expected[k] + "»). Usa la plantilla oficial.");
                return false;
            }
        }
        return true;
    }

    private static String norm(String s) { return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim(); }

    private static Object value(Cell c) {
        if (c == null) return null;
        CellType t = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        switch (t) {
            case STRING: { String s = c.getStringCellValue(); return s == null || s.isBlank() ? null : s.trim(); }
            case NUMERIC: return DateUtil.isCellDateFormatted(c) ? (Object) c.getLocalDateTimeCellValue().toLocalDate() : (Object) c.getNumericCellValue();
            case BOOLEAN: return c.getBooleanCellValue();
            default: return null;
        }
    }

    private static String asString(Object v) {
        if (v instanceof Double d) return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) (double) d) : BigDecimal.valueOf(d).toPlainString();
        return String.valueOf(v);
    }

    private static boolean isBlank(Row r, int cols) {
        if (r == null) return true;
        for (int c = 0; c < cols; c++) if (value(r.getCell(c)) != null) return false;
        return true;
    }

    private static String text(Row r, int c, Plan p, String sheet, int row, String field, int max, boolean required) {
        Object v = r == null ? null : value(r.getCell(c));
        String s = v == null ? null : asString(v).replaceAll("\\p{Cntrl}", " ").trim();
        if (s == null || s.isEmpty()) { if (required) p.error(sheet, row, field, "Es obligatorio"); return null; }
        if (s.length() > max) { p.error(sheet, row, field, "Máximo " + max + " caracteres"); return null; }
        if (s.startsWith("=") || s.startsWith("@")) { p.error(sheet, row, field, "Valor no permitido"); return null; }
        return s;
    }

    private static BigDecimal money(Row r, int c, Plan p, String sheet, int row, String field, boolean required) {
        Object v = r == null ? null : value(r.getCell(c));
        if (v == null) { if (required) p.error(sheet, row, field, "Es obligatorio"); return required ? null : BigDecimal.ZERO; }
        BigDecimal b;
        try {
            if (v instanceof Double d) b = BigDecimal.valueOf(d);
            else if (v instanceof String s) b = new BigDecimal(s.replaceAll("(?i)rd\\$|\\$|\\s|,", ""));
            else throw new NumberFormatException();
        } catch (NumberFormatException e) { p.error(sheet, row, field, "Monto inválido"); return null; }
        b = b.setScale(2, RoundingMode.HALF_UP);
        if (b.signum() < 0) { p.error(sheet, row, field, "No puede ser negativo"); return null; }
        if (b.precision() - b.scale() > 12) { p.error(sheet, row, field, "Monto demasiado grande"); return null; }
        return b;
    }

    private static LocalDate date(Row r, int c, Plan p, String sheet, int row, String field) {
        Object v = r == null ? null : value(r.getCell(c));
        if (v == null) return null;
        if (v instanceof LocalDate d) return d;
        if (v instanceof String s) {
            for (DateTimeFormatter f : List.of(DateTimeFormatter.ISO_LOCAL_DATE, DateTimeFormatter.ofPattern("d/M/yyyy"))) {
                try { return LocalDate.parse(s, f); } catch (RuntimeException ignored) { /* siguiente formato */ }
            }
        }
        p.error(sheet, row, field, "Fecha inválida (usa AAAA-MM-DD o DD/MM/AAAA)");
        return null;
    }

    private static YearMonth period(Row r, int c, Plan p, int row) {
        Object v = r == null ? null : value(r.getCell(c));
        try {
            if (v instanceof LocalDate d) return YearMonth.from(d);
            if (v instanceof String s) {
                var m = PERIOD.matcher(s);
                if (m.matches()) return YearMonth.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
                var m2 = PERIOD_ALT.matcher(s);
                if (m2.matches()) return YearMonth.of(Integer.parseInt(m2.group(2)), Integer.parseInt(m2.group(1)));
            }
        } catch (RuntimeException ignored) { /* cae al error */ }
        p.error(SHEET_FEES, row, "Periodo", "Periodo inválido (usa AAAA-MM, por ejemplo 2026-03)");
        return YearMonth.of(1970, 1);
    }
}
