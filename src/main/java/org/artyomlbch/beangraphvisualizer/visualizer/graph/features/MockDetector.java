package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.MockKind;
import org.jspecify.annotations.Nullable;

// выгрузчик работает внутри тестов проекта,
// а тесты часто заменяют часть бинов заглушками
public interface MockDetector {

    // mockedType - класс, для которого создана заглушка
    // null, если узнать не удалось, тогда класс бина берется как обычно
    record Mock(MockKind kind, @Nullable Class<?> mockedType) {
    }

    MockDetector NONE = bean -> null;

    @Nullable Mock detect(Object bean);
}
