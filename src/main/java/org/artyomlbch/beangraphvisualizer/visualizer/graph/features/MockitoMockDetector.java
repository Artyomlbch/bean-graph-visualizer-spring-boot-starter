package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.MockKind;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;

// Заглушки Mockito, через Mockito.mockingDetails(bean). Этот вызов есть во всех версиях
// с 1.9.5. Mockito вызывается через рефлексию, поэтому стартеру и выгрузчику
// он не нужен для компиляции. По имени класса заглушку не узнать: Mockito 5 по умолчанию
// меняет байткод самого класса, а не создает наследника
public final class MockitoMockDetector implements MockDetector {

    private final Method mockingDetails;
    private final Method isMock;
    private final Method isSpy;
    private final @Nullable Method mockCreationSettings;
    private final @Nullable Method typeToMock;
    private final @Nullable Method mockedType;

    private MockitoMockDetector(Method mockingDetails) throws NoSuchMethodException {
        this.mockingDetails = mockingDetails;
        // методы берутся у публичного интерфейса MockingDetails, а не у внутреннего класса,
        // который его реализует
        Class<?> details = mockingDetails.getReturnType();
        this.isMock = details.getMethod("isMock");
        this.isSpy = details.getMethod("isSpy");
        // getMockCreationSettings().getTypeToMock() есть с Mockito 2.1,
        // в 1.10 вместо него был getMockedType()
        this.mockCreationSettings = methodOrNull(details, "getMockCreationSettings");
        this.typeToMock = (mockCreationSettings != null)
                ? methodOrNull(mockCreationSettings.getReturnType(), "getTypeToMock")
                : null;
        this.mockedType = methodOrNull(details, "getMockedType");
    }

    // NONE, если Mockito через этот загрузчик не виден
    public static MockDetector forClassLoader(@Nullable ClassLoader classLoader) {
        try {
            Class<?> mockito = Class.forName("org.mockito.Mockito", false, classLoader);
            return new MockitoMockDetector(mockito.getMethod("mockingDetails", Object.class));
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
            return MockDetector.NONE;
        }
    }

    @Override
    public @Nullable Mock detect(Object bean) {
        try {
            Object details = mockingDetails.invoke(null, bean);
            MockKind kind;
            if (Boolean.TRUE.equals(isSpy.invoke(details))) {
                kind = MockKind.SPY;
            } else if (Boolean.TRUE.equals(isMock.invoke(details))) {
                kind = MockKind.MOCK;
            } else {
                return null;
            }
            return new Mock(kind, mockedType(details));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    private @Nullable Class<?> mockedType(Object details) {
        try {
            if (mockCreationSettings != null && typeToMock != null
                    && typeToMock.invoke(mockCreationSettings.invoke(details)) instanceof Class<?> mocked) {
                return mocked;
            }
            if (mockedType != null && mockedType.invoke(details) instanceof Class<?> mocked) {
                return mocked;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        return null;
    }

    private static @Nullable Method methodOrNull(Class<?> type, String name) {
        try {
            return type.getMethod(name);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }
}
