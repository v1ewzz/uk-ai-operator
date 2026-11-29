package ru.ukai.ukai.export;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import ru.ukai.ukai.common.Channels;
import ru.ukai.ukai.common.Categories;
import ru.ukai.ukai.common.Statuses;
import ru.ukai.ukai.intake.RequestRepository;
import ru.ukai.ukai.intake.RequestRow;

import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Выгрузка журнала заявок в XLSX (кнопка «Экспорт в Excel» на макете). */
@Service
public class ExcelExportService {

    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.of("Europe/Moscow"));
    private static final String[] HEADERS = {
            "№", "Дата поступления", "Источник", "Адрес", "Квартира",
            "Категория", "Статус", "Описание", "Житель", "Телефон", "Исполнитель"
    };

    private final RequestRepository requests;

    public ExcelExportService(RequestRepository requests) {
        this.requests = requests;
    }

    public byte[] export(RequestRepository.RequestFilter filter) {
        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            var sheet = wb.createSheet("Заявки");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
                sheet.setColumnWidth(i, i == 7 ? 11000 : 5500);
            }
            RequestRepository.RequestFilter bigPage = new RequestRepository.RequestFilter(
                    filter.source(), filter.status(), filter.category(), filter.q(),
                    filter.from(), filter.to(), 0, 10000);
            List<RequestRow> rows = requests.search(bigPage);
            int r = 1;
            for (RequestRow row : rows) {
                Row line = sheet.createRow(r++);
                line.createCell(0).setCellValue("#" + String.format("%06d", row.getSeq()));
                line.createCell(1).setCellValue(row.getCreatedAt() != null
                        ? DATE_FMT.format(row.getCreatedAt().toInstant()) : "");
                line.createCell(2).setCellValue(Channels.displayName(row.getSource()));
                line.createCell(3).setCellValue(nullSafe(row.getAddress()));
                line.createCell(4).setCellValue(row.getApartment() != null ? "кв. " + row.getApartment() : "");
                line.createCell(5).setCellValue(Categories.displayName(row.getCategory()));
                line.createCell(6).setCellValue(Statuses.displayName(row.getStatus()));
                line.createCell(7).setCellValue(nullSafe(row.getDescription()));
                line.createCell(8).setCellValue(nullSafe(row.getResidentName()));
                line.createCell(9).setCellValue(nullSafe(row.getResidentPhone()));
                line.createCell(10).setCellValue(nullSafe(row.getAssignee()));
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось сформировать XLSX: " + e.getMessage(), e);
        }
    }

    private String nullSafe(String s) {
        return s != null ? s : "";
    }
}
