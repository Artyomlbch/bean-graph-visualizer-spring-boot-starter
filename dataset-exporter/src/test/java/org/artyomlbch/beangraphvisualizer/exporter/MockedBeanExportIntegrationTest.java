package org.artyomlbch.beangraphvisualizer.exporter;

import com.jayway.jsonpath.DocumentContext;
import org.artyomlbch.beangraphvisualizer.exporter.testapp.AuditTrail;
import org.artyomlbch.beangraphvisualizer.exporter.testapp.CustomerController;
import org.artyomlbch.beangraphvisualizer.exporter.testapp.LegacyApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.artyomlbch.beangraphvisualizer.exporter.ExportSupport.APP;
import static org.artyomlbch.beangraphvisualizer.exporter.ExportSupport.bean;
import static org.artyomlbch.beangraphvisualizer.exporter.ExportSupport.onlyFile;
import static org.assertj.core.api.Assertions.assertThat;

// Так выгрузчик и работает в чужом проекте: внутри @SpringBootTest с заглушками
@SpringBootTest(classes = LegacyApplication.class)
class MockedBeanExportIntegrationTest {

    private static Path dir;

    // настройки задаются до подъема контекста: Spring поднимает его перед первым тестом
    @BeforeAll
    static void setUp() throws IOException {
        dir = Files.createTempDirectory("export-mocked");
        ExportSupport.setSettings(dir);
    }

    @AfterAll
    static void tearDown() {
        ExportSupport.clearSettings();
    }

    @MockBean
    private AuditTrail auditTrail;

    @SpyBean
    private CustomerController customerController;

    @Test
    void mockedBeanIsMarkedAndKeepsRealClass() throws Exception {
        Map<String, Object> audit = bean(onlyFile(dir), "auditTrail");
        assertThat(audit.get("mock")).isEqualTo("MOCK");
        assertThat(audit.get("className")).isEqualTo(APP + "AuditTrail");
    }

    @Test
    void spyIsMarked() throws Exception {
        Map<String, Object> controller = bean(onlyFile(dir), "customerController");
        assertThat(controller.get("mock")).isEqualTo("SPY");
        assertThat(controller.get("className")).isEqualTo(APP + "CustomerController");
    }

    @Test
    void realBeansAreNotMocks() throws Exception {
        DocumentContext json = onlyFile(dir);
        assertThat(bean(json, "customerService").get("mock")).isNull();
    }
}
