package org.artyomlbch.beangraphvisualizer.exporter;

import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Минимальный JSON без библиотек. Jackson в выгрузчик не взять: в чужом проекте может не быть
// Jackson или быть другая его версия, а jar выгрузчика лежит в одном classpath с проектом.
// Записи (record) пишутся объектами по их компонентам в порядке объявления, enum - именем.
// Массивы из строк и чисел пишутся в одну строку, остальное с отступами: так файл можно читать глазами
final class JsonWriter {

    private static final String INDENT = "  ";

    private JsonWriter() {
    }

    static String write(@Nullable Object value) {
        StringBuilder out = new StringBuilder();
        writeValue(out, value, 0);
        out.append('\n');
        return out.toString();
    }

    private static void writeValue(StringBuilder out, @Nullable Object value, int depth) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof CharSequence text) {
            writeString(out, text.toString());
        } else if (value instanceof Boolean || value instanceof Integer || value instanceof Long) {
            out.append(value);
        } else if (value instanceof Enum<?> constant) {
            writeString(out, constant.name());
        } else if (value instanceof Collection<?> items) {
            writeArray(out, items, depth);
        } else if (value instanceof Map<?, ?> map) {
            Map<String, Object> fields = new LinkedHashMap<>();
            map.forEach((key, item) -> fields.put(String.valueOf(key), item));
            writeObject(out, fields, depth);
        } else if (value.getClass().isRecord()) {
            writeObject(out, recordFields(value), depth);
        } else {
            throw new IllegalArgumentException("Unsupported JSON value: " + value.getClass().getName());
        }
    }

    private static Map<String, Object> recordFields(Object record) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (RecordComponent component : record.getClass().getRecordComponents()) {
            try {
                fields.put(component.getName(), component.getAccessor().invoke(record));
            } catch (IllegalAccessException | InvocationTargetException e) {
                throw new IllegalStateException("Cannot read " + component.getName() + " of "
                        + record.getClass().getName(), e);
            }
        }
        return fields;
    }

    private static void writeObject(StringBuilder out, Map<String, Object> fields, int depth) {
        if (fields.isEmpty()) {
            out.append("{}");
            return;
        }
        out.append("{\n");
        int index = 0;
        for (Map.Entry<String, Object> field : fields.entrySet()) {
            indent(out, depth + 1);
            writeString(out, field.getKey());
            out.append(": ");
            writeValue(out, field.getValue(), depth + 1);
            out.append(++index < fields.size() ? ",\n" : "\n");
        }
        indent(out, depth);
        out.append('}');
    }

    private static void writeArray(StringBuilder out, Collection<?> items, int depth) {
        if (items.isEmpty()) {
            out.append("[]");
            return;
        }
        List<?> list = new ArrayList<>(items);
        if (list.stream().allMatch(JsonWriter::isScalar)) {
            out.append('[');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    out.append(", ");
                }
                writeValue(out, list.get(i), depth);
            }
            out.append(']');
            return;
        }
        out.append("[\n");
        for (int i = 0; i < list.size(); i++) {
            indent(out, depth + 1);
            writeValue(out, list.get(i), depth + 1);
            out.append(i + 1 < list.size() ? ",\n" : "\n");
        }
        indent(out, depth);
        out.append(']');
    }

    private static boolean isScalar(@Nullable Object value) {
        return value == null || value instanceof CharSequence || value instanceof Boolean
                || value instanceof Integer || value instanceof Long || value instanceof Enum<?>;
    }

    static void writeString(StringBuilder out, String text) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private static void indent(StringBuilder out, int depth) {
        out.append(INDENT.repeat(depth));
    }
}
