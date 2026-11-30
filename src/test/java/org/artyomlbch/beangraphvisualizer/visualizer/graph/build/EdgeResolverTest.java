package org.artyomlbch.beangraphvisualizer.visualizer.graph.build;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.EdgeResolver.Match;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ResolvableType;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

// Юнит-тесты правил, по которым edge resolver сравнивает типы
class EdgeResolverTest {

    interface Exporter {
    }

    static class PdfExporter implements Exporter {
    }

    // Поля разных типов, каждое сравнивается с классом PdfExporter
    @SuppressWarnings("unused")
    static class InjectionPoints {
        PdfExporter exact;
        Exporter byInterface;
        List<Exporter> list;
        List<? extends Exporter> wildcardList;
        Exporter[] array;
        Optional<PdfExporter> optional;
        Map<String, Exporter> map;
        String unrelated;
    }

    private static Match matchOf(String fieldName) throws NoSuchFieldException {
        ResolvableType fieldType = ResolvableType.forField(InjectionPoints.class.getDeclaredField(fieldName));
        return EdgeResolver.match(fieldType, PdfExporter.class);
    }

    // тип из кода, через который в поле приходит PdfExporter
    private static Class<?> declaredClassOf(String fieldName) throws NoSuchFieldException {
        ResolvableType fieldType = ResolvableType.forField(InjectionPoints.class.getDeclaredField(fieldName));
        return EdgeResolver.matchedClass(fieldType, EdgeResolver.match(fieldType, PdfExporter.class));
    }

    // Сравнение типов

    @Test
    void sameClassIsExact() throws Exception {
        assertThat(matchOf("exact")).isEqualTo(Match.EXACT);
    }

    @Test
    void interfaceIsAssignable() throws Exception {
        assertThat(matchOf("byInterface")).isEqualTo(Match.ASSIGNABLE);
    }

    @Test
    void listOfInterfaceIsElement() throws Exception {
        assertThat(matchOf("list")).isEqualTo(Match.ELEMENT);
    }

    @Test
    void wildcardListIsElement() throws Exception {
        assertThat(matchOf("wildcardList")).isEqualTo(Match.ELEMENT);
    }

    @Test
    void arrayIsElement() throws Exception {
        assertThat(matchOf("array")).isEqualTo(Match.ELEMENT);
    }

    @Test
    void optionalIsElement() throws Exception {
        assertThat(matchOf("optional")).isEqualTo(Match.ELEMENT);
    }

    // В Map<String, X> Spring кладёт бины как значения, а ключи — их имена
    @Test
    void mapValueIsElement() throws Exception {
        assertThat(matchOf("map")).isEqualTo(Match.ELEMENT);
    }

    @Test
    void unrelatedTypeDoesNotMatch() throws Exception {
        assertThat(matchOf("unrelated")).isEqualTo(Match.NONE);
    }

    // Тип, написанный в коде

    @Test
    void declaredClassOfExactFieldIsItsClass() throws Exception {
        assertThat(declaredClassOf("exact")).isEqualTo(PdfExporter.class);
    }

    /** В коде интерфейс, хотя внедрена реализация: зависимость в коде — от интерфейса. */
    @Test
    void declaredClassOfInterfaceFieldIsInterface() throws Exception {
        assertThat(declaredClassOf("byInterface")).isEqualTo(Exporter.class);
    }

    @Test
    void declaredClassOfContainerIsElementType() throws Exception {
        assertThat(declaredClassOf("list")).isEqualTo(Exporter.class);
        assertThat(declaredClassOf("wildcardList")).isEqualTo(Exporter.class);
        assertThat(declaredClassOf("array")).isEqualTo(Exporter.class);
        assertThat(declaredClassOf("optional")).isEqualTo(PdfExporter.class);
        assertThat(declaredClassOf("map")).isEqualTo(Exporter.class);
    }

    // Выбор конструктора

    static class SingleConstructor {
        SingleConstructor(PdfExporter exporter) {
        }
    }

    static class AnnotatedConstructor {
        AnnotatedConstructor() {
        }

        @Autowired
        AnnotatedConstructor(PdfExporter exporter) {
        }
    }

    static class SeveralConstructorsWithoutAnnotation {
        SeveralConstructorsWithoutAnnotation() {
        }

        SeveralConstructorsWithoutAnnotation(PdfExporter exporter) {
        }
    }

    // правила конструкторов от репозитория не зависят
    private static final EdgeResolver RESOLVER = new EdgeResolver(null);

    @Test
    void singleConstructorIsUsed() {
        assertThat(RESOLVER.injectionConstructors(SingleConstructor.class)).hasSize(1);
    }

    @Test
    void annotatedConstructorIsUsed() {
        assertThat(RESOLVER.injectionConstructors(AnnotatedConstructor.class))
                .singleElement()
                .extracting(Constructor::getParameterCount)
                .isEqualTo(1);
    }

    /** Spring возьмёт конструктор без параметров, через конструктор ничего не внедряется. */
    @Test
    void noArgConstructorIsUsedWhenNoneIsAnnotated() {
        assertThat(RESOLVER.injectionConstructors(SeveralConstructorsWithoutAnnotation.class)).isEmpty();
    }

    // Дополнительные аннотации внедрения

    // стоит на месте javax.inject.Inject, которого нет в тестах стартера
    @Retention(RetentionPolicy.RUNTIME)
    @interface LegacyInject {
    }

    @SuppressWarnings("unused")
    static class LegacyInjection {
        @LegacyInject
        PdfExporter field;

        LegacyInjection() {
        }

        @LegacyInject
        LegacyInjection(PdfExporter exporter) {
        }
    }

    private static final EdgeResolver LEGACY_RESOLVER =
            new EdgeResolver(null, List.of(LegacyInject.class.getName()));

    @Test
    void extraAnnotationIsIgnoredByDefault() throws Exception {
        assertThat(RESOLVER.isInjectionPoint(LegacyInjection.class.getDeclaredField("field"))).isFalse();
        assertThat(RESOLVER.injectionConstructors(LegacyInjection.class)).isEmpty();
    }

    @Test
    void extraAnnotationMarksField() throws Exception {
        assertThat(LEGACY_RESOLVER.isInjectionPoint(LegacyInjection.class.getDeclaredField("field"))).isTrue();
    }

    @Test
    void extraAnnotationMarksConstructor() {
        assertThat(LEGACY_RESOLVER.injectionConstructors(LegacyInjection.class))
                .singleElement()
                .extracting(Constructor::getParameterCount)
                .isEqualTo(1);
    }

    @Test
    void defaultAnnotationsStayWithExtraOnes() throws Exception {
        assertThat(LEGACY_RESOLVER.injectionConstructors(AnnotatedConstructor.class)).hasSize(1);
    }
}
