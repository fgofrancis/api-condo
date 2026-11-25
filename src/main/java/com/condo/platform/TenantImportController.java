package com.condo.platform;

import com.condo.platform.ImportDtos.Report;
import com.condo.platform.ImportDtos.Result;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Importación de la carga inicial de un condominio. Solo PLATFORM_ADMIN. */
@RestController
@RequestMapping("/api/platform")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class TenantImportController {
    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private final TenantImportService service;
    private final ImportTemplateBuilder template;

    public TenantImportController(TenantImportService service, ImportTemplateBuilder template) {
        this.service = service; this.template = template;
    }

    @GetMapping("/import/template")
    public ResponseEntity<byte[]> template() {
        return ResponseEntity.ok().contentType(XLSX).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("plantilla-carga-condominio.xlsx").build().toString())
                .body(template.build());
    }

    @PostMapping(value = "/tenants/{id}/import/validate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Report validate(@PathVariable UUID id, @RequestPart("file") MultipartFile file,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate cutoffDate) {
        return service.validate(id, file, cutoffDate);
    }

    @PostMapping(value = "/tenants/{id}/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result run(@PathVariable UUID id, @RequestPart("file") MultipartFile file,
                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate cutoffDate) {
        return service.execute(id, file, cutoffDate);
    }
}
