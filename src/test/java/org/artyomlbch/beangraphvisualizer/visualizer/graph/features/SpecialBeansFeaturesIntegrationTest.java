package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.artyomlbch.beangraphvisualizer.testapp.layered.LayeredTestApplication;
import org.artyomlbch.beangraphvisualizer.testapp.layered.OrderRepository;
import org.artyomlbch.beangraphvisualizer.testapp.layered.OrderService;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.ApplicationPackages;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.BeanFactoryMetadataRepository;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.MockKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Scope;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;

// Заглушки Mockito, ленивые и prototype-бины: выгрузчик работает внутри тестов,
// где такие бины встречаются постоянно
@SpringBootTest(classes = LayeredTestApplication.class)
@Import(SpecialBeansFeaturesIntegrationTest.ExtraBeans.class)
class SpecialBeansFeaturesIntegrationTest {

    @Configuration(proxyBeanMethods = false)
    static class ExtraBeans {

        @Bean
        @Lazy
        StringBuilder lazyBuilder() {
            return new StringBuilder();
        }

        @Bean
        @Scope("prototype")
        StringBuffer prototypeBuffer() {
            return new StringBuffer();
        }
    }

    @MockitoBean
    private OrderRepository orderRepository;

    @MockitoSpyBean
    private OrderService orderService;

    @Autowired
    private ConfigurableListableBeanFactory beanFactory;

    private BeanFeatureExtractor extractor;

    @BeforeEach
    void setUp() {
        extractor = new BeanFeatureExtractor(beanFactory, new BeanFactoryMetadataRepository(beanFactory),
                ApplicationPackages.of(beanFactory), MockitoMockDetector.forClassLoader(beanFactory.getBeanClassLoader()));
    }

    @Test
    void mockKeepsRealClass() {
        BeanFeatures repository = extractor.extract("orderRepository");
        assertThat(repository.mock()).isEqualTo(MockKind.MOCK);
        assertThat(repository.className()).isEqualTo(OrderRepository.class.getName());
        assertThat(repository.label()).isNotNull();
    }

    @Test
    void spyIsDetected() {
        BeanFeatures service = extractor.extract("orderService");
        assertThat(service.mock()).isEqualTo(MockKind.SPY);
        assertThat(service.className()).isEqualTo(OrderService.class.getName());
    }

    @Test
    void realBeanIsNotMock() {
        assertThat(extractor.extract("orderController").mock()).isNull();
    }

    // выгрузка не создает бины: ленивый остается несозданным
    @Test
    void lazyBeanIsNotCreated() {
        BeanFeatures lazy = extractor.extract("lazyBuilder");
        assertThat(lazy.lazyInit()).isTrue();
        assertThat(beanFactory.containsSingleton("lazyBuilder")).isFalse();
    }

    @Test
    void prototypeScope() {
        assertThat(extractor.extract("prototypeBuffer").scope()).isEqualTo("prototype");
    }
}
