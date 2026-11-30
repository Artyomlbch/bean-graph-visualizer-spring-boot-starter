package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

// имена сгенерированных классов не зависят от запуска, а тестовый код отличается от кода приложения
class ClassNameAndSourceTest {

    @Test
    void ordinaryClassKeepsName() {
        assertThat(BeanFeatureExtractor.stableName(ClassNameAndSourceTest.class)).isEqualTo(ClassNameAndSourceTest.class.getName());
    }

    @Test
    void lambdaLosesAddress() {
        Supplier<String> lambda = () -> "x";
        assertThat(lambda.getClass().getName()).matches(".*\\$\\$Lambda.+");
        assertThat(BeanFeatureExtractor.stableName(lambda.getClass()))
                .isEqualTo(ClassNameAndSourceTest.class.getName() + "$$Lambda");
    }

    @Test
    void jdkProxyLosesNumber() {
        Object proxy = Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Runnable.class},
                (target, method, args) -> null);
        assertThat(BeanFeatureExtractor.stableName(proxy.getClass())).isEqualTo("$Proxy");
    }

    // этот тест сам скомпилирован Gradle в build/classes/java/test
    @Test
    void testClassIsTestCode() {
        assertThat(BeanFeatureExtractor.isTestCode(ClassNameAndSourceTest.class)).isTrue();
    }

    @Test
    void mainClassIsNotTestCode() {
        assertThat(BeanFeatureExtractor.isTestCode(BeanFeatureExtractor.class)).isFalse();
    }

    // классы JDK грузятся без CodeSource
    @Test
    void jdkClassIsNotTestCode() {
        assertThat(BeanFeatureExtractor.isTestCode(String.class)).isFalse();
    }
}
