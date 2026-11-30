package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.AnnotationInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ClassKind;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ConstructorInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.FieldInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.MethodInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ParameterInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.RestController;

import java.io.Serializable;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

// Сведения о классе, собранные через рефлексию
class ClassFeatureReaderTest {

    static final String P = ClassFeatureReaderTest.class.getName() + "$";

    interface Entity {
    }

    static class Owner implements Entity {
    }

    @Deprecated
    interface Store<T> extends Supplier<T> {
    }

    abstract static class BaseStore<T extends Entity> implements Store<T>, Serializable {
    }

    // родитель с подставленным дженериком
    @RestController
    static final class OwnerStore extends BaseStore<Owner> {

        static final String CONSTANT = "c";

        @Autowired
        private List<Owner> owners;

        private final String name;

        OwnerStore(@Value("${store.name}") String name) {
            this.name = name;
        }

        public OwnerStore() {
            this("default");
        }

        @Override
        public Owner get() {
            Runnable lambda = () -> {
            };
            lambda.run();
            return null;
        }

        void add(Owner owner, int count) {
        }

        void add(Owner owner) {
        }
    }

    enum Color {
        RED {
            @Override
            void paint() {
            }
        };

        abstract void paint();
    }

    record Point(int x, int y) {
    }

    @Test
    void kindOfClass() {
        assertThat(ClassFeatureReader.kindOf(OwnerStore.class)).isEqualTo(ClassKind.CLASS);
        assertThat(ClassFeatureReader.kindOf(Store.class)).isEqualTo(ClassKind.INTERFACE);
        assertThat(ClassFeatureReader.kindOf(Point.class)).isEqualTo(ClassKind.RECORD);
        assertThat(ClassFeatureReader.kindOf(Color.class)).isEqualTo(ClassKind.ENUM);
    }

    // у константы с телом свой класс, но это все равно enum
    @Test
    void enumConstantWithBodyIsEnum() {
        assertThat(ClassFeatureReader.kindOf(Color.RED.getClass())).isEqualTo(ClassKind.ENUM);
    }

    @Test
    void classModifiersInJavaOrder() {
        assertThat(ClassFeatureReader.classInfo(OwnerStore.class).modifiers()).containsExactly("static", "final");
        assertThat(ClassFeatureReader.classInfo(BaseStore.class).modifiers()).containsExactly("abstract", "static");
    }

    @Test
    void annotationHasWholeMetaChain() {
        assertThat(ClassFeatureReader.classInfo(OwnerStore.class).annotations())
                .containsExactly(new AnnotationInfo(RestController.class.getName(), List.of(
                        "org.springframework.stereotype.Component",
                        "org.springframework.stereotype.Controller",
                        "org.springframework.stereotype.Indexed",
                        "org.springframework.web.bind.annotation.ResponseBody")));
    }

    @Test
    void hierarchyAnnotationsComeFromParents() {
        assertThat(ClassFeatureReader.classInfo(OwnerStore.class).hierarchyAnnotations())
                .containsExactly(Deprecated.class.getName(), FunctionalInterface.class.getName());
    }

    @Test
    void superclassesKeepResolvedGenerics() {
        assertThat(ClassFeatureReader.classInfo(OwnerStore.class).superclasses())
                .containsExactly(P + "BaseStore<" + P + "Owner>");
    }

    @Test
    void interfacesAreTransitiveAndResolved() {
        assertThat(ClassFeatureReader.classInfo(OwnerStore.class).interfaces()).containsExactly(
                "java.io.Serializable",
                "java.util.function.Supplier<" + P + "Owner>",
                P + "Store<" + P + "Owner>");
    }

    @Test
    void fieldsSkipStaticAndAreSorted() {
        assertThat(ClassFeatureReader.members(OwnerStore.class).fields()).containsExactly(
                new FieldInfo("name", "java.lang.String", List.of("private", "final"), List.of()),
                new FieldInfo("owners", "java.util.List<" + P + "Owner>", List.of("private"),
                        List.of(Autowired.class.getName())));
    }

    @Test
    void constructorsKeepParameterAnnotations() {
        assertThat(ClassFeatureReader.members(OwnerStore.class).constructors()).containsExactly(
                new ConstructorInfo(List.of("public"), List.of(), List.of()),
                new ConstructorInfo(List.of(),
                        List.of(new ParameterInfo("java.lang.String", List.of(Value.class.getName()))), List.of()));
    }

    // лямбда и мост get(): Object не попадают, перегрузки сортируются по параметрам
    @Test
    void methodsSkipSyntheticAndBridges() {
        assertThat(ClassFeatureReader.members(OwnerStore.class).methods())
                .extracting(MethodInfo::name, m -> m.parameters().size(), MethodInfo::returnType)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("add", 1, "void"),
                        org.assertj.core.groups.Tuple.tuple("add", 2, "void"),
                        org.assertj.core.groups.Tuple.tuple("get", 0, P + "Owner"));
    }

    @Test
    void methodAnnotationsAreNamesOnly() {
        // @Override хранится только в исходнике, в рефлексии его нет
        assertThat(ClassFeatureReader.members(OwnerStore.class).methods())
                .allSatisfy(method -> assertThat(method.annotations()).isEmpty());
    }

    @Test
    void annotationTypesOfJavaLangAnnotationAreIgnored() {
        assertThat(ClassFeatureReader.metaAnnotations(Deprecated.class)).isEmpty();
    }
}
