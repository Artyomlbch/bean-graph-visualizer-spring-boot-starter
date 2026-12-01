package org.artyomlbch.beangraphvisualizer.exporter;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ExportSettingsTest {

    @Test
    void withoutOutputDirExportIsOff() {
        assertThat(ExportSettings.from(Map.<String, String>of()::get)).isNull();
        assertThat(ExportSettings.from(Map.of(ExportSettings.OUTPUT_DIR, "  ")::get)).isNull();
    }

    @Test
    void projectNameDefaultsToUnknown() {
        ExportSettings settings = ExportSettings.from(Map.of(ExportSettings.OUTPUT_DIR, "/tmp/out")::get);
        assertThat(settings).isEqualTo(new ExportSettings(Path.of("/tmp/out"), "unknown", null, null));
    }

    @Test
    void allValuesAreRead() {
        Map<String, String> values = Map.of(
                ExportSettings.OUTPUT_DIR, "/tmp/out",
                ExportSettings.PROJECT_NAME, "petclinic",
                ExportSettings.PROJECT_SOURCE, "https://github.com/spring-projects/spring-petclinic",
                ExportSettings.PROJECT_COMMIT, "abc123");
        assertThat(ExportSettings.from(values::get)).isEqualTo(new ExportSettings(Path.of("/tmp/out"), "petclinic",
                "https://github.com/spring-projects/spring-petclinic", "abc123"));
    }
}
