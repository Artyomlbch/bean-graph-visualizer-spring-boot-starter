package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.StereotypeRules;
import org.jspecify.annotations.Nullable;

import java.util.List;

// данные об одном бине для датасета ГНС
public record BeanFeatures(
        String id,
        @Nullable String className,
        @Nullable ClassKind classKind,
        List<String> modifiers,
        Origin origin,
        @Nullable FactoryMethodRef factoryMethod,
        @Nullable String factoryBeanClass,
        @Nullable BeanRole role,
        boolean inApplicationPackages,
        boolean testCode,
        String scope,
        boolean primary,
        boolean lazyInit,
        @Nullable ProxyKind proxy,
        @Nullable MockKind mock,
        StereotypeRules.@Nullable Detection label,
        List<AnnotationInfo> annotations,
        List<String> hierarchyAnnotations,
        List<String> superclasses,
        List<String> interfaces,
        @Nullable List<FieldInfo> fields,
        @Nullable List<ConstructorInfo> constructors,
        @Nullable List<MethodInfo> methods,
        @Nullable String reflectionError
) {

    public enum ClassKind {
        CLASS,
        INTERFACE,
        ENUM,
        RECORD
    }

    // как бин попал в контекст
    public enum Origin {
        // создан @Bean-методом
        BEAN_METHOD,
        // создан FactoryBean (репозитории Spring Data, Feign-клиенты, мапперы MyBatis)
        FACTORY_BEAN,
        // найден сканированием пакетов
        COMPONENT_SCAN,
        // зарегистрирован классом напрямую (главный класс, @Import, автоконфигурации)
        IMPORTED,
        OTHER
    }

    // BeanDefinition.getRole() 0, 1 и 2
    public enum BeanRole {
        APPLICATION,
        SUPPORT,
        INFRASTRUCTURE
    }

    public enum ProxyKind {
        CGLIB,
        JDK
    }

    public enum MockKind {
        MOCK,
        SPY
    }

    public record FactoryMethodRef(String declaringClass, String name) {
    }

    // аннотация класса со всеми мета-аннотациями по цепочке
    public record AnnotationInfo(String type, List<String> meta) {
    }

    public record FieldInfo(String name, String type, List<String> modifiers, List<String> annotations) {
    }

    public record ConstructorInfo(List<String> modifiers, List<ParameterInfo> parameters, List<String> annotations) {
    }

    public record MethodInfo(String name, List<String> modifiers, String returnType, List<ParameterInfo> parameters,
                             List<String> annotations) {
    }

    public record ParameterInfo(String type, List<String> annotations) {
    }

    // является ли бин бином приложение (по ним учится модель)
    public boolean isApplicationBean() {
        return className != null && inApplicationPackages && role == BeanRole.APPLICATION;
    }
}
