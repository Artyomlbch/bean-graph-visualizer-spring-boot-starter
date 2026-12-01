package org.artyomlbch.beangraphvisualizer.exporter;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class JsonWriterTest {

    enum Kind {
        CLASS
    }

    record Item(String name, Kind kind, List<String> tags, List<Item> children, Object empty) {
    }

    @Test
    void recordIsObjectInComponentOrder() {
        String json = JsonWriter.write(new Item("a", Kind.CLASS, List.of("x", "y"), List.of(), null));
        assertThat(json).isEqualTo("""
                {
                  "name": "a",
                  "kind": "CLASS",
                  "tags": ["x", "y"],
                  "children": [],
                  "empty": null
                }
                """);
    }

    @Test
    void listOfObjectsIsIndented() {
        Item child = new Item("c", Kind.CLASS, List.of(), List.of(), true);
        String json = JsonWriter.write(List.of(child));
        assertThat(json).isEqualTo("""
                [
                  {
                    "name": "c",
                    "kind": "CLASS",
                    "tags": [],
                    "children": [],
                    "empty": true
                  }
                ]
                """);
    }

    @Test
    void stringsAreEscaped() {
        StringBuilder out = new StringBuilder();
        JsonWriter.writeString(out, "quote \" slash \\ line\n tab\t bell\u0007 unicode ü ✓");
        assertThat(out).hasToString("\"quote \\\" slash \\\\ line\\n tab\\t bell\\u0007 unicode ü ✓\"");
    }

    @Test
    void mapKeepsInsertionOrder() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("b", 1);
        map.put("a", 2L);
        assertThat(JsonWriter.write(map)).isEqualTo("{\n  \"b\": 1,\n  \"a\": 2\n}\n");
    }
}
