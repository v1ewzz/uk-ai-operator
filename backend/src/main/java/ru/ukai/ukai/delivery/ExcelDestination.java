package ru.ukai.ukai.delivery;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import ru.ukai.ukai.config.AppProperties;
import ru.ukai.ukai.common.Channels;
import ru.ukai.ukai.intake.RequestRow;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Назначение «Excel» (Вариант A из ТЗ §6). Подходит для демонстрации;
 * надёжное многопользовательское хранилище — БД, Excel выгружается по запросу.
 *
 * <p>Ошибка доставки «файл заблокирован другим процессом» возникает, если
 * файл действительно занят, либо в демо-режиме (EXCEL_DEMO_ERROR=true) на
 * первой попытке — чтобы показать журнал ошибок и повтор доставки.</p>
 */
@Component
public class ExcelDestination implements Destination {

    public static final String KEY = "excel";
    private static final Logger log = LoggerFactory.getLogger(ExcelDestination.class);
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.of("Europe/Moscow"));

    private static final String[] HEADERS = {
            "№", "Дата поступления", "Источник", "Адрес", "Квартира",
            "Категория", "Статус", "Описание", "Житель", "Телефон"
    };

    private final AppProperties props;
    /**
     * Общая блокировка файла: два одновременных deliveries не должны
     * мержить строки в один workbook или гонять tmp/atomic-move.
     * Для горизонтального масштабирования файл-назначение заменяется
     * адаптером (БД/CRM) — см. README, раздел «Конкурентность».
     */
    private final Object fileLock = new Object();

    public ExcelDestination(AppProperties props) {
        this.props = props;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public DeliveryResult deliver(RequestRow request, int attempt) {
        File file = Path.of(props.excel().outputDir(), "requests_export.xlsx").toFile();
        try {
            Path dir = file.toPath().getParent();
            if (dir != null) {
                Files.createDirectories(dir);
            }
            // Демонстрация сценария ошибки: первая попытка падает, «Повторить» в
            // журнале доставок доводит до успеха (критерий ТЗ §8).
            if (props.excel().demoErrorOnFirstAttempt() && attempt <= 1) {
                return DeliveryResult.fail("Файл заблокирован другим процессом");
            }
            synchronized (fileLock) {
                appendRow(file, request);
                Path tmp = file.toPath().resolveSibling(file.getName() + ".tmp");
                try {
                    // атомарная замена; если файл открыт в Excel (другой процесс),
                    // move падает — это и есть реальная ошибка «файл заблокирован»
                    Files.move(tmp, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception e) {
                    Files.deleteIfExists(tmp);
                    return DeliveryResult.fail("Файл заблокирован другим процессом");
                }
            }
            log.info("Заявка #{} добавлена в Excel-файл {}", request.getSeq(), file);
            return DeliveryResult.ok();
        } catch (DeliveryFailureException e) {
            return DeliveryResult.fail(e.getMessage());
        } catch (Exception e) {
            log.error("Не удалось записать заявку #{} в Excel", request.getSeq(), e);
            return DeliveryResult.fail("Ошибка записи Excel: " + e.getMessage());
        }
    }

    private void appendRow(File file, RequestRow request) throws Exception {
        boolean isNew = !file.exists() || file.length() == 0;
        try (XSSFWorkbook wb = isNew ? new XSSFWorkbook() : new XSSFWorkbook(file)) {
            // new XSSFWorkbook() не содержит листов — создаём при необходимости
            Sheet sheet = wb.getNumberOfSheets() > 0 ? wb.getSheetAt(0) : wb.createSheet("Заявки");
            boolean hasHeader = sheet.getRow(0) != null;
            if (!hasHeader) {
                Row header = sheet.createRow(0);
                for (int i = 0; i < HEADERS.length; i++) {
                    header.createCell(i).setCellValue(HEADERS[i]);
                }
            }
            Row row = sheet.createRow(sheet.getLastRowNum() + 1);
            // строки заполняются здесь; атомарная замена файла — в deliver()
            List<String> cells = List.of(
                    "#" + String.format("%06d", request.getSeq()),
                    request.getCreatedAt() != null ? DATE_FMT.format(request.getCreatedAt().toInstant()) : "",
                    Channels.displayName(request.getSource()),
                    request.getAddress() != null ? request.getAddress() : "",
                    request.getApartment() != null ? "кв. " + request.getApartment() : "",
                    ru.ukai.ukai.common.Categories.displayName(request.getCategory()),
                    ru.ukai.ukai.common.Statuses.displayName(request.getStatus()),
                    request.getDescription() != null ? request.getDescription() : "",
                    request.getResidentName() != null ? request.getResidentName() : "",
                    request.getResidentPhone() != null ? request.getResidentPhone() : "");
            for (int i = 0; i < cells.size(); i++) {
                row.createCell(i).setCellValue(cells.get(i));
            }
            // запись через временный файл: недописанный Excel нельзя оставить;
            // атомарная замена происходит в deliver() после снятия блокировки
            Path tmp = file.toPath().resolveSibling(file.getName() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp.toFile())) {
                wb.write(out);
            }
        }
    }

    /** Локальное исключение для явной ошибки доставки. */
    static class DeliveryFailureException extends RuntimeException {
        DeliveryFailureException(String message) {
            super(message);
        }
    }
}
