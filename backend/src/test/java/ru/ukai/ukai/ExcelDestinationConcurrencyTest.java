package ru.ukai.ukai;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.ukai.ukai.config.AppProperties;
import ru.ukai.ukai.delivery.DeliveryResult;
import ru.ukai.ukai.delivery.ExcelDestination;
import ru.ukai.ukai.intake.RequestRow;

import java.io.File;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Конкурентность интеграционного слоя: одновременные доставки в Excel
 * не должны терять строки или ломать файл (ExcelDestination защищён блокировкой).
 */
class ExcelDestinationConcurrencyTest {

    @TempDir
    Path tempDir;

    private ExcelDestination destination(boolean demoError) {
        AppProperties props = new AppProperties("sandbox",
                new AppProperties.Admin("admin", "admin"),
                new AppProperties.Excel(tempDir.toString(), demoError),
                new AppProperties.Max("mock", "", "", 1000),
                new AppProperties.Llm("mock", null, null),
                new AppProperties.Speech("mock", null, null));
        return new ExcelDestination(props);
    }

    private RequestRow request(long seq) {
        RequestRow row = new RequestRow();
        row.setId(UUID.randomUUID());
        row.setSeq(seq);
        row.setSource("max");
        row.setStatus("new");
        row.setAddress("ул. Тестовая, д. " + seq);
        row.setDescription("Проверка конкурентности " + seq);
        row.setCreatedAt(OffsetDateTime.now());
        return row;
    }

    @Test
    void concurrentAppendsKeepAllRows() throws Exception {
        ExcelDestination destination = destination(false);
        int threads = 4;
        int perThread = 5;

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<DeliveryResult>> futures = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            final int base = t * perThread;
            futures.add(pool.submit(() -> {
                start.await();
                DeliveryResult last = null;
                for (int i = 0; i < perThread; i++) {
                    last = destination.deliver(request(base + i + 1), 2);
                }
                return last;
            }));
        }
        start.countDown();
        for (Future<DeliveryResult> f : futures) {
            assertTrue(f.get(30, TimeUnit.SECONDS).success());
        }
        pool.shutdown();

        File file = tempDir.resolve("requests_export.xlsx").toFile();
        try (XSSFWorkbook wb = new XSSFWorkbook(file)) {
            int dataRows = wb.getSheetAt(0).getLastRowNum(); // 0-я строка — заголовок
            assertEquals(threads * perThread, dataRows, "все строки должны быть в файле");
        }
    }

    @Test
    void demoErrorOnFirstAttemptThenSuccess() {
        ExcelDestination destination = destination(true);
        DeliveryResult first = destination.deliver(request(1), 1);
        assertTrue(!first.success() && first.errorText().contains("заблокирован"), first.toString());
        DeliveryResult second = destination.deliver(request(2), 2);
        assertTrue(second.success());
    }
}
