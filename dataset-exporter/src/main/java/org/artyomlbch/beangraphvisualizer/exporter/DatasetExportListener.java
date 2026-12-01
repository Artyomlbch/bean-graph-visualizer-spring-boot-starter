package org.artyomlbch.beangraphvisualizer.exporter;

import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;

// точка входа выгрузчика. Spring Boot находит класс через META-INF/spring.factories
// и добавляет его в каждый SpringApplication, в том числе в тестовые контексты
// @SpringBootTest, @WebMvcTest, @DataJpaTest (нужно положить jar в classpath тестов)
// Выгрузчик никогда не роняет тесты проектаб, тк любая ошибка пишется в errors/ и тест идет дальше
public class DatasetExportListener implements ApplicationListener<ContextRefreshedEvent> {

    // контексты, которые уже выгружены в этой JVM
    // WeakHashMap использует слабые ссылки, это позвоялет сборщику мусора удалять элементы, если контекст закрыт
    private static final Set<ApplicationContext> EXPORTED =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private static final AtomicInteger ERROR_COUNTER = new AtomicInteger();

    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        ExportSettings settings = ExportSettings.fromSystem();
        if (settings == null) {
            return;
        }
        ApplicationContext context = event.getApplicationContext();
        if (!EXPORTED.add(context)) {
            return;
        }
        try {
            new DatasetExporter(settings, Clock.systemUTC()).export(context);
        } catch (VirtualMachineError e) {
            if (!(e instanceof StackOverflowError)) {
                throw e;
            }
            recordError(settings, context, e);
        } catch (Throwable e) {
            recordError(settings, context, e);
        }
    }

    static void recordError(ExportSettings settings, ApplicationContext context, Throwable error) {
        try {
            StringWriter text = new StringWriter();
            PrintWriter printer = new PrintWriter(text);
            printer.println("project: " + settings.projectName());
            printer.println("context: " + context.getId() + " " + context.getDisplayName());
            printer.println("time: " + Instant.now());
            printer.println();
            error.printStackTrace(printer);
            printer.flush();

            Path dir = settings.outputDir().resolve("errors");
            Files.createDirectories(dir);
            // pid в имени, чтобы файлы ошибок разных JVM не перезаписывали друг друга
            String name = ProcessHandle.current().pid() + "-" + ERROR_COUNTER.incrementAndGet() + ".txt";
            Files.writeString(dir.resolve(name), text.toString(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ignored) {
        }
    }
}
