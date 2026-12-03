package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanEdge;

import java.util.List;
import java.util.Map;

// одна находка (замечание)
public record Finding(
        // id правила, по нему ui выбирает заголовок и текст и по нему правило можно отключить
        // через свойство ioc-visualizer.analysis.disabled-rules=field-injection
        String rule,
        Severity severity,
        // первый бин этол виновник нарушения
        List<String> beans,
        List<BeanEdge> edges,
        // числа и коды для текста сообщения (count, limit, pattern)
        Map<String, Object> details
) {
}
