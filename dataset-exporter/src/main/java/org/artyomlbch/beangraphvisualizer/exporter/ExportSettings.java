package org.artyomlbch.beangraphvisualizer.exporter;

import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.function.UnaryOperator;

// Настройки выгрузки. Их задает скрипт запуска через переменные окружения,
// тк код тестов чужого проекта менять нельзя.
record ExportSettings(Path outputDir, String projectName, @Nullable String projectSource,
                      @Nullable String projectCommit) {

    // папка, куда пишутся файлы. Без нее выгрузчик ничего не делает
    static final String OUTPUT_DIR = "BEAN_GRAPH_EXPORT_DIR";
    static final String PROJECT_NAME = "BEAN_GRAPH_PROJECT_NAME";
    static final String PROJECT_SOURCE = "BEAN_GRAPH_PROJECT_SOURCE";
    static final String PROJECT_COMMIT = "BEAN_GRAPH_PROJECT_COMMIT";

    static final String UNKNOWN_PROJECT = "unknown";

    static @Nullable ExportSettings fromSystem() {
        return from(name -> {
            String property = System.getProperty(name);
            return (property != null) ? property : System.getenv(name);
        });
    }

    // null, если папка выгрузки не задана
    static @Nullable ExportSettings from(UnaryOperator<String> lookup) {
        String outputDir = blankToNull(lookup.apply(OUTPUT_DIR));
        if (outputDir == null) {
            return null;
        }
        String projectName = blankToNull(lookup.apply(PROJECT_NAME));
        return new ExportSettings(
                Path.of(outputDir),
                (projectName != null) ? projectName : UNKNOWN_PROJECT,
                blankToNull(lookup.apply(PROJECT_SOURCE)),
                blankToNull(lookup.apply(PROJECT_COMMIT)));
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
