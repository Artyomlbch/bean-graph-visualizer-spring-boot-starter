package org.artyomlbch.beangraphvisualizer.exporter;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.artyomlbch.beangraphvisualizer.exporter.testapp.LegacyApplication;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.artyomlbch.beangraphvisualizer.exporter.ExportSupport.APP;
import static org.artyomlbch.beangraphvisualizer.exporter.ExportSupport.bean;
import static org.artyomlbch.beangraphvisualizer.exporter.ExportSupport.edge;
import static org.artyomlbch.beangraphvisualizer.exporter.ExportSupport.exportedFiles;
import static org.artyomlbch.beangraphvisualizer.exporter.ExportSupport.onlyFile;
import static org.assertj.core.api.Assertions.assertThat;

// вся выгрузка, приложение на Spring Boot 2.7 поднимается обычным SpringApplication,
// выгрузчик подключается сам через spring.factories
class DatasetExportIntegrationTest {

    @TempDir
    Path dir;

    @BeforeEach
    void setUp() {
        ExportSupport.setSettings(dir);
    }

    @AfterEach
    void tearDown() {
        ExportSupport.clearSettings();
    }

    private static void runApplication() {
        try (ConfigurableApplicationContext ignored = new SpringApplicationBuilder(LegacyApplication.class)
                .web(WebApplicationType.NONE)
                .run()) {
        }
    }

    @Test
    void oneFileWithoutErrors() throws Exception {
        runApplication();
        assertThat(exportedFiles(dir)).hasSize(1);
        assertThat(dir.resolve("errors")).doesNotExist();
    }

    @Test
    void projectAndContextInfo() throws Exception {
        runApplication();
        DocumentContext json = onlyFile(dir);
        assertThat((Integer) json.read("$.formatVersion")).isEqualTo(1);
        assertThat((String) json.read("$.exporterVersion")).isEqualTo("dev");
        assertThat((String) json.read("$.project.name")).isEqualTo("legacy-app");
        assertThat((String) json.read("$.project.source")).isEqualTo("https://example.org/legacy-app.git");
        assertThat((String) json.read("$.project.commit")).isEqualTo("abc123");
        assertThat((String) json.read("$.project.springBootVersion")).isEqualTo("2.7.18");
        assertThat((String) json.read("$.project.springVersion")).startsWith("5.3.");
        assertThat((List<String>) json.read("$.project.applicationPackages"))
                .containsExactly("org.artyomlbch.beangraphvisualizer.exporter.testapp");
        assertThat((String) json.read("$.context.id")).isEqualTo("application");
        assertThat((Object) json.read("$.context.parentId")).isNull();
    }

    @Test
    void beansAreSortedById() throws Exception {
        runApplication();
        List<String> ids = onlyFile(dir).read("$.beans[*].id");
        assertThat(ids).isSorted().contains("customerService", "customerRepository", "auditTrail", "clock");
    }

    @Test
    void springDataRepositoryWithoutAnnotation() throws Exception {
        runApplication();
        Map<String, Object> repository = bean(onlyFile(dir), "customerRepository");
        assertThat(repository.get("className")).isEqualTo(APP + "CustomerRepository");
        assertThat(repository.get("classKind")).isEqualTo("INTERFACE");
        assertThat(repository.get("origin")).isEqualTo("FACTORY_BEAN");
        assertThat(repository.get("proxy")).isEqualTo("JDK");
        assertThat(repository.get("label")).isEqualTo(Map.of(
                "stereotype", "REPOSITORY",
                "source", "SPRING_DATA",
                "via", "org.springframework.data.repository.CrudRepository"));
        assertThat((List<String>) repository.get("interfaces")).contains(
                "org.springframework.data.repository.CrudRepository<" + APP + "Customer, java.lang.String>");
    }

    @Test
    void applicationBeanHasMembers() throws Exception {
        runApplication();
        Map<String, Object> service = bean(onlyFile(dir), "customerService");
        assertThat(service.get("role")).isEqualTo("APPLICATION");
        assertThat(service.get("inApplicationPackages")).isEqualTo(true);
        // тестовое приложение лежит в тестовых исходниках выгрузчика
        assertThat(service.get("testCode")).isEqualTo(true);
        assertThat((List<?>) service.get("fields")).hasSize(2);
        assertThat((List<?>) service.get("methods")).hasSize(1);
    }

    @Test
    void beanWithoutStereotypeHasNoLabel() throws Exception {
        runApplication();
        assertThat(bean(onlyFile(dir), "auditTrail").get("label")).isNull();
    }

    @Test
    void frameworkBeanHasNoMembers() throws Exception {
        runApplication();
        Map<String, Object> autoConfiguration = bean(onlyFile(dir),
                "org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration");
        assertThat(autoConfiguration.get("inApplicationPackages")).isEqualTo(false);
        assertThat(autoConfiguration.get("testCode")).isEqualTo(false);
        assertThat(autoConfiguration.get("fields")).isNull();
        assertThat(autoConfiguration.get("methods")).isNull();
    }

    // javax.inject.Inject и javax.annotation.Resource стартер сам не знает
    @Test
    void javaxInjectionIsRecognized() throws Exception {
        runApplication();
        DocumentContext json = onlyFile(dir);
        assertThat(edge(json, "customerService", "customerRepository"))
                .containsEntry("kind", "INJECTION")
                .containsEntry("injectionType", "FIELD")
                .containsEntry("declaredType", APP + "CustomerRepository");
        assertThat(edge(json, "customerService", "auditTrail")).containsEntry("injectionType", "SETTER");
    }

    @Test
    void otherEdgeKinds() throws Exception {
        runApplication();
        DocumentContext json = onlyFile(dir);
        assertThat(edge(json, "customerController", "customerService")).containsEntry("injectionType", "CONSTRUCTOR");
        assertThat(edge(json, "clock", "clockConfig"))
                .containsEntry("kind", "DECLARED_IN")
                .containsEntry("injectionType", null);
    }

    // повторный подъем того же приложения дает тот же файл: отличаются только время и адрес контекста
    @Test
    void sameApplicationGivesSameFile() throws Exception {
        runApplication();
        String first = withoutVolatileFields(Files.readString(exportedFiles(dir).get(0)));
        runApplication();
        assertThat(exportedFiles(dir)).hasSize(1);
        assertThat(withoutVolatileFields(Files.readString(exportedFiles(dir).get(0)))).isEqualTo(first);
    }

    private static String withoutVolatileFields(String json) {
        return JsonPath.parse(json).delete("$.project.exportedAt").delete("$.context.displayName").jsonString();
    }

    @Test
    void withoutOutputDirNothingIsWritten() throws Exception {
        ExportSupport.clearSettings();
        runApplication();
        try (var files = Files.list(dir)) {
            assertThat(files).isEmpty();
        }
    }
}
