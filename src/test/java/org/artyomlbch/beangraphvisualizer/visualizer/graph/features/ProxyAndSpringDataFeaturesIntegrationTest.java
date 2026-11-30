package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.artyomlbch.beangraphvisualizer.testapp.proxy.ProxyTestApplication;
import org.artyomlbch.beangraphvisualizer.testapp.proxy.UseCase;
import org.artyomlbch.beangraphvisualizer.testapp.springdata.SpringDataTestApplication;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.ApplicationPackages;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.BeanFactoryMetadataRepository;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.StereotypeRules.Detection;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.StereotypeRules.Source;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ClassKind;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.Origin;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ProxyKind;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.Stereotype;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

class ProxyAndSpringDataFeaturesIntegrationTest {

    private static BeanFeatureExtractor extractor(ConfigurableListableBeanFactory beanFactory) {
        return new BeanFeatureExtractor(beanFactory, new BeanFactoryMetadataRepository(beanFactory),
                ApplicationPackages.of(beanFactory), MockDetector.NONE);
    }

    @Nested
    @SpringBootTest(classes = ProxyTestApplication.class)
    class Proxies {

        @Autowired
        private ConfigurableListableBeanFactory beanFactory;

        // @Async оборачивает класс без интерфейсов в CGLIB-наследника
        @Test
        void asyncServiceIsCglibProxy() {
            BeanFeatures worker = extractor(beanFactory).extract("asyncWorker");
            assertThat(worker.proxy()).isEqualTo(ProxyKind.CGLIB);
            assertThat(worker.className()).isEqualTo("org.artyomlbch.beangraphvisualizer.testapp.proxy.AsyncWorker");
        }

        // via - своя аннотация, а не @Service внутри нее
        @Test
        void customStereotypeAnnotationIsVia() {
            assertThat(extractor(beanFactory).extract("placeOrderUseCase").label())
                    .isEqualTo(new Detection(Stereotype.SERVICE, Source.ANNOTATION, UseCase.class.getName()));
        }
    }

    @Nested
    @SpringBootTest(classes = SpringDataTestApplication.class)
    class SpringData {

        static final String P = "org.artyomlbch.beangraphvisualizer.testapp.springdata.";

        @Autowired
        private ConfigurableListableBeanFactory beanFactory;

        @Test
        void repositoryIsCreatedByFactoryBean() {
            BeanFeatures repository = extractor(beanFactory).extract("itemRepository");
            assertThat(repository.className()).isEqualTo(P + "ItemRepository");
            assertThat(repository.classKind()).isEqualTo(ClassKind.INTERFACE);
            assertThat(repository.origin()).isEqualTo(Origin.FACTORY_BEAN);
            assertThat(repository.factoryBeanClass()).endsWith("RepositoryFactoryBean");
            assertThat(repository.proxy()).isEqualTo(ProxyKind.JDK);
        }

        @Test
        void repositoryLabelComesFromSpringData() {
            assertThat(extractor(beanFactory).extract("itemRepository").label())
                    .isEqualTo(new Detection(Stereotype.REPOSITORY, Source.SPRING_DATA,
                            "org.springframework.data.repository.CrudRepository"));
        }

        @Test
        void repositoryInterfacesKeepEntityType() {
            assertThat(extractor(beanFactory).extract("itemRepository").interfaces()).containsExactly(
                    "org.springframework.data.repository.CrudRepository<" + P + "Item, java.lang.String>",
                    "org.springframework.data.repository.Repository<" + P + "Item, java.lang.String>");
        }

        // у интерфейса нет своих полей и методов, но списки есть: это бин приложения
        @Test
        void repositoryMembersAreEmptyLists() {
            BeanFeatures repository = extractor(beanFactory).extract("itemRepository");
            assertThat(repository.fields()).isEmpty();
            assertThat(repository.methods()).isEmpty();
        }
    }
}
