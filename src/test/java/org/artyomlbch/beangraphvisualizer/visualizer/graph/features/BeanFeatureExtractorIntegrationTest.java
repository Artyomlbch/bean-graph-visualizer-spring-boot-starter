package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.artyomlbch.beangraphvisualizer.testapp.edges.EdgesTestApplication;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.ApplicationPackages;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.BeanFactoryMetadataRepository;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.StereotypeRules.Detection;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.StereotypeRules.Source;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.BeanRole;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.FactoryMethodRef;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.FieldInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.MethodInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.Origin;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ProxyKind;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.Stereotype;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// Признаки бинов тестового приложения edges: @Bean-методы, сканирование,
// CGLIB-конфигурация и бины Spring Boot
@SpringBootTest(classes = EdgesTestApplication.class)
class BeanFeatureExtractorIntegrationTest {

    static final String P = "org.artyomlbch.beangraphvisualizer.testapp.edges.";

    @Autowired
    private ConfigurableListableBeanFactory beanFactory;

    private BeanFeatureExtractor extractor;

    @BeforeEach
    void setUp() {
        extractor = new BeanFeatureExtractor(beanFactory, new BeanFactoryMetadataRepository(beanFactory),
                ApplicationPackages.of(beanFactory), MockDetector.NONE);
    }

    @Test
    void allBeansAreSortedById() {
        List<String> ids = extractor.extractAll().stream().map(BeanFeatures::id).toList();
        assertThat(ids).isSorted().contains("reportService", "reportingConfig", "reportGenerator");
    }

    @Test
    void scannedServiceIsApplicationBeanWithLabel() {
        BeanFeatures service = extractor.extract("reportService");
        assertThat(service.className()).isEqualTo(P + "ReportService");
        assertThat(service.origin()).isEqualTo(Origin.COMPONENT_SCAN);
        assertThat(service.role()).isEqualTo(BeanRole.APPLICATION);
        assertThat(service.isApplicationBean()).isTrue();
        assertThat(service.label())
                .isEqualTo(new Detection(Stereotype.SERVICE, Source.ANNOTATION, "org.springframework.stereotype.Service"));
        assertThat(service.scope()).isEqualTo("singleton");
        assertThat(service.proxy()).isNull();
        assertThat(service.mock()).isNull();
    }

    @Test
    void fieldsKeepGenericsAndAnnotations() {
        assertThat(extractor.extract("reportService").fields()).containsExactly(
                new FieldInfo("exporters", "java.util.List<" + P + "Exporter>", List.of("private", "final"), List.of()),
                new FieldInfo("pdfExporter", P + "PdfExporter", List.of("private"),
                        List.of("org.springframework.beans.factory.annotation.Autowired")));
    }

    @Test
    void beanMethodBeanPointsToItsMethod() {
        BeanFeatures generator = extractor.extract("reportGenerator");
        assertThat(generator.origin()).isEqualTo(Origin.BEAN_METHOD);
        assertThat(generator.factoryMethod()).isEqualTo(new FactoryMethodRef(P + "ReportingConfig", "reportGenerator"));
        assertThat(generator.label()).isNull();
        assertThat(generator.modifiers()).isEmpty();
    }

    // @Configuration оборачивается CGLIB, а className остается исходным
    @Test
    void configurationIsCglibProxyWithOwnClassName() {
        BeanFeatures config = extractor.extract("reportingConfig");
        assertThat(config.className()).isEqualTo(P + "ReportingConfig");
        assertThat(config.proxy()).isEqualTo(ProxyKind.CGLIB);
        assertThat(config.label().stereotype()).isEqualTo(Stereotype.CONFIGURATION);
        assertThat(config.methods())
                .extracting(MethodInfo::name, MethodInfo::annotations)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("reportGenerator",
                        List.of("org.springframework.context.annotation.Bean")));
    }

    @Test
    void mainClassIsImported() {
        assertThat(extractor.extract("edgesTestApplication").origin()).isEqualTo(Origin.IMPORTED);
    }

    // поля, конструкторы и методы есть только у бинов приложения
    @Test
    void frameworkBeanHasNoMembers() {
        String name = "org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration";
        BeanFeatures autoConfiguration = extractor.extract(name);
        assertThat(autoConfiguration.origin()).isEqualTo(Origin.IMPORTED);
        assertThat(autoConfiguration.inApplicationPackages()).isFalse();
        assertThat(autoConfiguration.isApplicationBean()).isFalse();
        assertThat(autoConfiguration.fields()).isNull();
        assertThat(autoConfiguration.constructors()).isNull();
        assertThat(autoConfiguration.methods()).isNull();
        assertThat(autoConfiguration.annotations()).isNotEmpty();
    }

    @Test
    void staticBeanMethodOfFramework() {
        BeanFeatures placeholder = extractor.extract("propertySourcesPlaceholderConfigurer");
        assertThat(placeholder.origin()).isEqualTo(Origin.BEAN_METHOD);
        assertThat(placeholder.factoryMethod().declaringClass())
                .isEqualTo("org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration");
    }

    // пакетный класс без модификаторов
    @Test
    void packagePrivateComponent() {
        BeanFeatures warmer = extractor.extract("cacheWarmer");
        assertThat(warmer.modifiers()).isEmpty();
        assertThat(warmer.label()).isNull();
        assertThat(warmer.annotations()).extracting(BeanFeatures.AnnotationInfo::type)
                .containsExactly("org.springframework.stereotype.Component");
    }

    @Test
    void wildcardIsResolvedToBound() {
        assertThat(extractor.extract("notificationHub").fields())
                .extracting(FieldInfo::type)
                .containsExactly("java.util.List<" + P + "Channel>");
    }

}
