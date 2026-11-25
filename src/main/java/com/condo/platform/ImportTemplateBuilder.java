package com.condo.platform;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/** Genera la plantilla oficial .xlsx (hojas vacías con formato + hoja de instrucciones con ejemplos). */
@Component
public class ImportTemplateBuilder {

    public byte[] build() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            DataFormat fmt = wb.createDataFormat();
            Font white = wb.createFont(); white.setBold(true); white.setColor(IndexedColors.WHITE.getIndex());
            CellStyle head = wb.createCellStyle();
            head.setFont(white); head.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            head.setFillPattern(FillPatternType.SOLID_FOREGROUND); head.setWrapText(true); head.setVerticalAlignment(VerticalAlignment.CENTER);
            CellStyle text = wb.createCellStyle(); text.setDataFormat(fmt.getFormat("@"));
            CellStyle money = wb.createCellStyle(); money.setDataFormat(fmt.getFormat("#,##0.00"));
            CellStyle date = wb.createCellStyle(); date.setDataFormat(fmt.getFormat("yyyy-mm-dd"));
            Font bold = wb.createFont(); bold.setBold(true);
            CellStyle title = wb.createCellStyle(); title.setFont(bold);

            // ---- Instrucciones ----
            Sheet ins = wb.createSheet("Instrucciones");
            String[] lines = {
                "PLANTILLA DE CARGA INICIAL DEL CONDOMINIO",
                "",
                "1. Llena la hoja «Apartamentos»: una fila por apartamento, con los datos de su propietario.",
                "2. (Opcional) Llena «Cuotas pendientes» si quieres detallar el saldo de cada apartamento por mes.",
                "3. No cambies los nombres de las hojas ni los encabezados. Borra cualquier fila de ejemplo.",
                "4. Un propietario con varios apartamentos se repite con el MISMO documento en cada fila.",
                "5. Los montos se escriben sin símbolo de moneda, por ejemplo 3500 o 3500.50.",
                "",
                "REGLAS",
                "• Saldo pendiente = lo que el apartamento debe hoy. Vacío o 0 significa que está al día.",
                "• Si NO llenas «Cuotas pendientes» para un apartamento, su saldo se carga como una sola cuota «Saldo inicial» a la fecha de corte.",
                "• Si SÍ la llenas, la suma de sus cuotas debe ser igual a su «Saldo pendiente» (o deja el saldo vacío y se calcula solo).",
                "• Los pagos históricos no se migran: solo el saldo pendiente actual.",
                "• La importación es de carga inicial: solo funciona en un condominio que todavía no tiene propietarios ni apartamentos.",
                "",
                "EJEMPLO – hoja «Apartamentos»",
                "A-101 | Torre A, piso 1 | 001-1234567-8 | Juan Pérez | juan@correo.com | 809-555-0101 | 3500 | 7000",
                "A-102 | Torre A, piso 1 | 001-7654321-0 | María Gómez | maria@correo.com | 809-555-0102 | 3500 | 0",
                "B-201 | Torre B, piso 2 | 001-1234567-8 | Juan Pérez | juan@correo.com | 809-555-0101 | 4200 | 4200",
                "",
                "EJEMPLO – hoja «Cuotas pendientes» (A-101 debe 2 meses)",
                "A-101 | 2026-09 | Cuota de mantenimiento | 3500 | 2026-09-10",
                "A-101 | 2026-10 | Cuota de mantenimiento | 3500 | 2026-10-10",
            };
            for (int i = 0; i < lines.length; i++) {
                Row r = ins.createRow(i); Cell c = r.createCell(0); c.setCellValue(lines[i]);
                if (i == 0 || lines[i].equals("REGLAS") || lines[i].startsWith("EJEMPLO")) c.setCellStyle(title);
            }
            ins.setColumnWidth(0, 120 * 256);

            // ---- Apartamentos ----
            Sheet a = wb.createSheet("Apartamentos");
            String[] h1 = {"Apartamento *", "Descripción", "Documento propietario *", "Nombre propietario *", "Correo", "Teléfono", "Cuota mensual *", "Saldo pendiente"};
            int[] w1 = {16, 28, 24, 30, 28, 18, 16, 18};
            header(a, h1, w1, head);
            for (int col : new int[]{0, 1, 2, 3, 4, 5}) a.setDefaultColumnStyle(col, text);
            a.setDefaultColumnStyle(6, money); a.setDefaultColumnStyle(7, money);

            // ---- Cuotas pendientes ----
            Sheet f = wb.createSheet("Cuotas pendientes");
            String[] h2 = {"Apartamento *", "Periodo * (AAAA-MM)", "Concepto", "Monto pendiente *", "Vencimiento"};
            int[] w2 = {16, 20, 30, 18, 16};
            header(f, h2, w2, head);
            f.setDefaultColumnStyle(0, text); f.setDefaultColumnStyle(1, text); f.setDefaultColumnStyle(2, text);
            f.setDefaultColumnStyle(3, money); f.setDefaultColumnStyle(4, date);

            wb.setActiveSheet(1);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar la plantilla", e);
        }
    }

    private static void header(Sheet s, String[] names, int[] widths, CellStyle style) {
        Row r = s.createRow(0); r.setHeightInPoints(32);
        for (int i = 0; i < names.length; i++) {
            Cell c = r.createCell(i); c.setCellValue(names[i]); c.setCellStyle(style);
            s.setColumnWidth(i, widths[i] * 256);
        }
        s.createFreezePane(0, 1);
    }
}
