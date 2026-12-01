package org.artyomlbch.beangraphvisualizer.exporter;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

// общие помощники тестов выгрузки
final class ExportSupport {

    static final String APP = "org.artyomlbch.beangraphvisualizer.exporter.testapp.";

    private ExportSupport() {
    }

    static void setSettings(Path dir) {
        System.setProperty(ExportSettings.OUTPUT_DIR, dir.toString());
        System.setProperty(ExportSettings.PROJECT_NAME, "legacy-app");
        System.setProperty(ExportSettings.PROJECT_SOURCE, "https://example.org/legacy-app.git");
        System.setProperty(ExportSettings.PROJECT_COMMIT, "abc123");
    }

    static void clearSettings() {
        System.clearProperty(ExportSettings.OUTPUT_DIR);
        System.clearProperty(ExportSettings.PROJECT_NAME);
        System.clearProperty(ExportSettings.PROJECT_SOURCE);
        System.clearProperty(ExportSettings.PROJECT_COMMIT);
    }

    static List<Path> exportedFiles(Path dir) throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList();
        }
    }

    static DocumentContext onlyFile(Path dir) throws IOException {
        List<Path> files = exportedFiles(dir);
        if (files.size() != 1) {
            throw new AssertionError("Expected one exported file, got " + files);
        }
        return JsonPath.parse(Files.readString(files.get(0)));
    }

    static Map<String, Object> bean(DocumentContext json, String id) {
        List<Map<String, Object>> beans = json.read("$.beans[?(@.id == '" + id + "')]");
        if (beans.size() != 1) {
            throw new AssertionError("Expected one bean " + id + ", got " + beans.size());
        }
        return beans.get(0);
    }

    static Map<String, Object> edge(DocumentContext json, String from, String to) {
        List<Map<String, Object>> edges = json.read("$.edges[?(@.from == '" + from + "' && @.to == '" + to + "')]");
        if (edges.size() != 1) {
            throw new AssertionError("Expected one edge " + from + " -> " + to + ", got " + edges.size());
        }
        return edges.get(0);
    }
}
