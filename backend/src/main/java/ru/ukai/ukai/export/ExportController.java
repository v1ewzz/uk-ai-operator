package ru.ukai.ukai.export;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.ukai.ukai.intake.RequestRepository;

import java.time.LocalDate;
import java.time.ZoneId;

/** GET /api/v1/requests/export.xlsx — кнопка экспорта журнала заявок. */
@RestController
@RequestMapping("/api/v1/requests")
public class ExportController {

    private final ExcelExportService export;

    public ExportController(ExcelExportService export) {
        this.export = export;
    }

    @GetMapping("/export.xlsx")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        RequestRepository.RequestFilter filter = new RequestRepository.RequestFilter(
                source, status, category, q,
                from != null ? from.atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime() : null,
                to != null ? to.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime() : null,
                0, 10000);
        byte[] bytes = export.export(filter);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=requests_export.xlsx")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }
}
