package org.artyomlbch.beangraphvisualizer.exporter;

import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.build.ApplicationPackages;
import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.build.BeanFactoryMetadataRepository;
import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.build.EdgeResolver;
import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.build.GraphFactory;
import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.features.BeanFeatureExtractor;
import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.features.BeanFeatures;
import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.features.MockitoMockDetector;
import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.model.BeanEdge;
import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.model.BeanGraph;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.SpringBootVersion;
import org.springframework.context.ApplicationContext;
import org.springframework.core.SpringVersion;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

// собирает файл датасета для одного контекста
final class DatasetExporter {

    // Spring Boot 2 аннотации javax, Spring Boot 2 jakartra
    static final List<String> LEGACY_INJECTION_ANNOTATIONS = List.of(
            "javax.inject.Inject",
            "javax.annotation.Resource"
    );

    private static final Comparator<DatasetFile.Edge> EDGE_ORDER = Comparator
            .comparing(DatasetFile.Edge::from)
            .thenComparing(DatasetFile.Edge::to)
            .thenComparing(DatasetFile.Edge::kind);

    private static final AtomicInteger TEMP_COUNTER = new AtomicInteger();

    private static final Pattern GENERATED_INDEX = Pattern.compile("#\\d+\"");

    private final ExportSettings settings;
    private final Clock clock;

    DatasetExporter(ExportSettings settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    // возвращает путь записанного файла
    Path export(ApplicationContext context) throws IOException {
        DatasetFile file = build(context);
        // имя файла - хеш бинов и связей: тесты разных классов часто поднимают одинаковые
        // контексты, и одинаковые выгрузки просто перезаписывают один файл
        String fingerprint = fingerprint(file);
        return writeAtomically(settings.outputDir().resolve(fingerprint + ".json"), JsonWriter.write(file));
    }

    DatasetFile build(ApplicationContext context) {
        ConfigurableListableBeanFactory beanFactory =
                (ConfigurableListableBeanFactory) context.getAutowireCapableBeanFactory();
        BeanFactoryMetadataRepository metadata = new BeanFactoryMetadataRepository(beanFactory);
        ApplicationPackages applicationPackages = ApplicationPackages.of(beanFactory);

        List<BeanFeatures> beans = new BeanFeatureExtractor(beanFactory, metadata, applicationPackages,
                MockitoMockDetector.forClassLoader(beanFactory.getBeanClassLoader())).extractAll();

        BeanGraph graph = new GraphFactory(metadata, applicationPackages,
                new EdgeResolver(metadata, LEGACY_INJECTION_ANNOTATIONS)).newInstance();
        List<DatasetFile.Edge> edges = graph.getEdges().stream()
                .map(DatasetExporter::edgeOf)
                .sorted(EDGE_ORDER)
                .toList();

        ApplicationContext parent = context.getParent();
        DatasetFile.Project project = new DatasetFile.Project(
                settings.projectName(),
                settings.projectSource(),
                settings.projectCommit(),
                SpringBootVersion.getVersion(),
                SpringVersion.getVersion(),
                System.getProperty("java.version"),
                applicationPackages.packages(),
                Instant.now(clock).truncatedTo(ChronoUnit.SECONDS).toString());
        DatasetFile.Context contextInfo = new DatasetFile.Context(
                context.getId(),
                (parent != null) ? parent.getId() : null,
                context.getDisplayName(),
                Arrays.asList(context.getEnvironment().getActiveProfiles()));

        return new DatasetFile(DatasetFile.FORMAT_VERSION, exporterVersion(), project, contextInfo, beans, edges);
    }

    private static DatasetFile.Edge edgeOf(BeanEdge edge) {
        return new DatasetFile.Edge(edge.source().id(), edge.target().id(), edge.kind(), edge.injectionType(),
                edge.declaredType());
    }

    // версия из манифеста jar, ее пишет сборка. Вне jar (в тестах выгрузчика) ее нет
    static String exporterVersion() {
        String version = DatasetExporter.class.getPackage().getImplementationVersion();
        return (version != null) ? version : "dev";
    }

    // считается только по бинам и связям: время выгрузки и адрес контекста в displayName
    // меняются при каждом запуске
    static String fingerprint(DatasetFile file) {
        String content = withoutGeneratedIndexes(
                JsonWriter.write(List.of(file.project().applicationPackages(), file.beans(), file.edges())));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // Spring нумерует сгенерированные имена бинов: jpa.named-queries#0, #1, #2. Номера раздаются
    // в порядке регистрации, а он между запусками плавает, поэтому для хеша номер отбрасывается.
    // В самом файле имена остаются настоящими
    static String withoutGeneratedIndexes(String json) {
        return GENERATED_INDEX.matcher(json).replaceAll("#\"");
    }

    // сначала во временный файл, потом переименование: тесты одного проекта могут идти
    // в нескольких JVM, и никто не должен прочитать недописанный файл
    // имя временного файла уникально для процесса и вызова. Files.createTempFile не подходит:
    // он создает файл с правами 600, и их унаследовал бы итоговый файл
    private static Path writeAtomically(Path target, String content) throws IOException {
        Files.createDirectories(target.getParent());
        Path temp = target.resolveSibling("." + target.getFileName() + "." + ProcessHandle.current().pid()
                + "-" + TEMP_COUNTER.incrementAndGet() + ".tmp");
        try {
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicMoveFailed) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        return target;
    }
}
