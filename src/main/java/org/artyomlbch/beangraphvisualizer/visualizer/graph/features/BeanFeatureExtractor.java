package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.ApplicationPackages;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.BeanMetadataRepository;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.StereotypeRules;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.BeanRole;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ConstructorInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.FactoryMethodRef;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.FieldInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.MethodInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.Origin;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ProxyKind;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.ClassFeatureReader.ClassInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.ClassFeatureReader.Members;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.annotation.AnnotatedGenericBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.annotation.ScannedGenericBeanDefinition;
import org.springframework.util.ClassUtils;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

// Собирает BeanFeatures по трем источникам:
// - определение бина (BeanDefinition): как он попал в контекст, роль, scope;
// - сам объект бина: обернут ли он прокси, подменен ли заглушкой;
// - класс бина через рефлексию: аннотации, родители, интерфейсы, члены класса.
// Класс бина берется так же, как в графе стартера (BeanMetadataRepository.getBeanClass),
// поэтому узлы графа и записи датасета описывают одно и то же
public final class BeanFeatureExtractor {

    private static final String LAMBDA_MARKER = "$$Lambda";
    private static final String JDK_PROXY_NAME = "$Proxy";
    private static final Pattern TEST_OUTPUT =
            Pattern.compile("/(test-classes|classes/[^/]+/test|out/test|bin/test)(/|$)");

    private final ConfigurableListableBeanFactory beanFactory;
    private final BeanMetadataRepository metadata;
    private final ApplicationPackages applicationPackages;
    private final MockDetector mockDetector;

    public BeanFeatureExtractor(ConfigurableListableBeanFactory beanFactory, BeanMetadataRepository metadata,
                                ApplicationPackages applicationPackages, MockDetector mockDetector) {
        this.beanFactory = beanFactory;
        this.metadata = metadata;
        this.applicationPackages = applicationPackages;
        this.mockDetector = mockDetector;
    }

    // все бины с определениями, отсортированные по имени
    public List<BeanFeatures> extractAll() {
        String[] names = beanFactory.getBeanDefinitionNames();
        Arrays.sort(names);
        List<BeanFeatures> result = new ArrayList<>(names.length);
        for (String name : names) {
            result.add(extract(name));
        }
        return result;
    }

    public BeanFeatures extract(String beanName) {
        BeanDefinition definition = definitionOrNull(beanName);
        BeanDefinition merged = mergedDefinitionOrNull(beanName);
        Object instance = instanceOrNull(beanName);

        MockDetector.Mock mock = (instance != null) ? mockDetector.detect(instance) : null;
        // у заглушки берется класс, для которого она создана: в Mockito до версии 5
        // заглушка - это наследник с именем вроде Foo$MockitoMock$123
        Class<?> beanClass = (mock != null && mock.mockedType() != null)
                ? mock.mockedType()
                : beanClassOrNull(beanName);

        String className = (beanClass != null) ? stableName(beanClass) : null;
        BeanRole role = (definition != null) ? roleOf(definition.getRole()) : null;
        boolean inApplicationPackages = className != null && applicationPackages.contains(className);
        boolean applicationBean = className != null && inApplicationPackages && role == BeanRole.APPLICATION;

        Origin origin = originOf(beanName, definition, merged);

        ClassInfo classInfo = null;
        Members members = null;
        String reflectionError = null;
        if (beanClass != null) {
            // рефлексия падает с NoClassDefFoundError, если сигнатуры класса ссылаются
            // на необязательную библиотеку, которой нет в проекте. Тогда в датасет пишется ошибка,
            // а то, что собрать не удалось, остается пустым
            try {
                classInfo = ClassFeatureReader.classInfo(beanClass);
            } catch (RuntimeException | LinkageError e) {
                reflectionError = describe(e);
            }
            if (applicationBean) {
                try {
                    members = ClassFeatureReader.members(beanClass);
                } catch (RuntimeException | LinkageError e) {
                    reflectionError = (reflectionError != null) ? reflectionError : describe(e);
                }
            }
        }

        List<FieldInfo> fields = null;
        List<ConstructorInfo> constructors = null;
        List<MethodInfo> methods = null;
        if (applicationBean) {
            fields = (members != null) ? members.fields() : List.of();
            constructors = (members != null) ? members.constructors() : List.of();
            methods = (members != null) ? members.methods() : List.of();
        }

        return new BeanFeatures(
                beanName,
                className,
                (beanClass != null) ? ClassFeatureReader.kindOf(beanClass) : null,
                (classInfo != null) ? classInfo.modifiers() : List.of(),
                origin,
                (origin == Origin.BEAN_METHOD) ? factoryMethodOf(beanName, merged) : null,
                (origin == Origin.FACTORY_BEAN) ? factoryBeanClassOf(beanName) : null,
                role,
                inApplicationPackages,
                beanClass != null && isTestCode(beanClass),
                scopeOf(merged),
                merged != null && merged.isPrimary(),
                merged != null && merged.isLazyInit(),
                proxyOf(instance),
                (mock != null) ? mock.kind() : null,
                (beanClass != null) ? labelOf(beanClass) : null,
                (classInfo != null) ? classInfo.annotations() : List.of(),
                (classInfo != null) ? classInfo.hierarchyAnnotations() : List.of(),
                (classInfo != null) ? classInfo.superclasses() : List.of(),
                (classInfo != null) ? classInfo.interfaces() : List.of(),
                fields,
                constructors,
                methods,
                reflectionError);
    }

    // Проверяется по порядку, берется первое подходящее
    private Origin originOf(String beanName, @Nullable BeanDefinition definition, @Nullable BeanDefinition merged) {
        if (definition == null || merged == null) {
            return Origin.OTHER;
        }
        if (merged.getFactoryMethodName() != null) {
            return Origin.BEAN_METHOD;
        }
        if (isFactoryBean(beanName)) {
            return Origin.FACTORY_BEAN;
        }
        // ScannedGenericBeanDefinition создает сканер пакетов, AnnotatedGenericBeanDefinition -
        // регистрация класса напрямую: главный класс, @Import, автоконфигурации.
        // Проверяется в этом порядке, так как оба реализуют AnnotatedBeanDefinition
        if (definition instanceof ScannedGenericBeanDefinition) {
            return Origin.COMPONENT_SCAN;
        }
        if (definition instanceof AnnotatedGenericBeanDefinition) {
            return Origin.IMPORTED;
        }
        return Origin.OTHER;
    }

    private @Nullable FactoryMethodRef factoryMethodOf(String beanName, @Nullable BeanDefinition merged) {
        if (merged == null || merged.getFactoryMethodName() == null) {
            return null;
        }
        Method method = null;
        try {
            method = metadata.getFactoryMethod(beanName);
        } catch (RuntimeException | LinkageError ignored) {
        }
        if (method != null) {
            return new FactoryMethodRef(ClassUtils.getUserClass(method.getDeclaringClass()).getName(), method.getName());
        }
        // метод еще не найден Spring (бин ленивый и не создан): берется класс,
        // в котором он объявлен - конфигурация или сам класс бина для static-метода
        String declaringClass = merged.getBeanClassName();
        if (merged.getFactoryBeanName() != null) {
            Class<?> factoryClass = typeOrNull(merged.getFactoryBeanName());
            declaringClass = (factoryClass != null) ? factoryClass.getName() : null;
        }
        return (declaringClass != null) ? new FactoryMethodRef(declaringClass, merged.getFactoryMethodName()) : null;
    }

    // класс FactoryBean: имя с префиксом & указывает на саму фабрику, а не на то, что она создает
    private @Nullable String factoryBeanClassOf(String beanName) {
        Class<?> type = typeOrNull(BeanFactory.FACTORY_BEAN_PREFIX + beanName);
        return (type != null) ? type.getName() : null;
    }

    private static StereotypeRules.@Nullable Detection labelOf(Class<?> beanClass) {
        try {
            return StereotypeRules.detect(beanClass);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static String scopeOf(@Nullable BeanDefinition merged) {
        String scope = (merged != null) ? merged.getScope() : null;
        // пустой scope Spring понимает как singleton
        return (scope == null || scope.isEmpty()) ? BeanDefinition.SCOPE_SINGLETON : scope;
    }

    private static @Nullable BeanRole roleOf(int role) {
        if (role == BeanDefinition.ROLE_APPLICATION) {
            return BeanRole.APPLICATION;
        }
        if (role == BeanDefinition.ROLE_SUPPORT) {
            return BeanRole.SUPPORT;
        }
        if (role == BeanDefinition.ROLE_INFRASTRUCTURE) {
            return BeanRole.INFRASTRUCTURE;
        }
        return null;
    }

    // Класс загружен из скомпилированных тестов, а не из кода приложения: тестовые конфигурации
    // и заглушки-компоненты лежат в тех же пакетах и попадают в контекст наравне с настоящими бинами.
    // Узнается по папке, из которой загружен класс: target/test-classes у Maven,
    // build/classes/<язык>/test у Gradle, out/test у IntelliJ, bin/test у Eclipse
    static boolean isTestCode(Class<?> type) {
        try {
            ProtectionDomain domain = type.getProtectionDomain();
            CodeSource source = (domain != null) ? domain.getCodeSource() : null;
            URL location = (source != null) ? source.getLocation() : null;
            return location != null && TEST_OUTPUT.matcher(location.getPath()).find();
        } catch (RuntimeException e) {
            return false;
        }
    }

    // Имена сгенерированных классов зависят от запуска: у лямбды Foo$$Lambda/0x0000000801234,
    // у JDK-прокси jdk.proxy2.$Proxy45. Номер отбрасывается, чтобы один и тот же контекст
    // в разных запусках давал один и тот же файл
    static String stableName(Class<?> type) {
        String name = type.getName();
        int lambda = name.indexOf(LAMBDA_MARKER);
        if (lambda >= 0) {
            return name.substring(0, lambda + LAMBDA_MARKER.length());
        }
        if (Proxy.isProxyClass(type)) {
            return JDK_PROXY_NAME;
        }
        return name;
    }

    // JDK-прокси реализует только интерфейсы, CGLIB-прокси - наследник класса
    // с именем вроде Foo$$SpringCGLIB$$0 (Spring 6+) или Foo$$EnhancerBySpringCGLIB$$1a2b (Spring 5).
    // Проверяется именно CGLIB$$, а не $$, так как $$ есть и в именах классов лямбд
    static @Nullable ProxyKind proxyOf(@Nullable Object instance) {
        if (instance == null) {
            return null;
        }
        Class<?> type = instance.getClass();
        if (Proxy.isProxyClass(type)) {
            return ProxyKind.JDK;
        }
        if (type.getName().contains("CGLIB$$")) {
            return ProxyKind.CGLIB;
        }
        return null;
    }

    // Объект бина без создания новых: только уже созданные синглтоны.
    // Ленивые и prototype-бины выгрузчик не создает, у них proxy и mock остаются null
    private @Nullable Object instanceOrNull(String beanName) {
        try {
            if (!beanFactory.containsSingleton(beanName)) {
                return null;
            }
            Object singleton = beanFactory.getSingleton(beanName);
            // под именем бина у FactoryBean зарегистрирована сама фабрика,
            // а объект бина - то, что она создает. getBean возвращает именно его
            if (singleton instanceof FactoryBean<?> factoryBean) {
                return factoryBean.isSingleton() ? beanFactory.getBean(beanName) : null;
            }
            return singleton;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private @Nullable BeanDefinition definitionOrNull(String beanName) {
        try {
            return beanFactory.getBeanDefinition(beanName);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private @Nullable BeanDefinition mergedDefinitionOrNull(String beanName) {
        try {
            return beanFactory.getMergedBeanDefinition(beanName);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private @Nullable Class<?> beanClassOrNull(String beanName) {
        try {
            return metadata.getBeanClass(beanName);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private @Nullable Class<?> typeOrNull(String name) {
        try {
            Class<?> type = beanFactory.getType(name);
            return (type != null) ? ClassUtils.getUserClass(type) : null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private boolean isFactoryBean(String beanName) {
        try {
            return beanFactory.isFactoryBean(beanName);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static String describe(Throwable error) {
        return error.getClass().getName() + ": " + error.getMessage();
    }
}
