package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.MockKind;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;

class MockitoMockDetectorTest {

    static class Clock {
    }

    interface Mailer {
    }

    private final MockDetector detector = MockitoMockDetector.forClassLoader(getClass().getClassLoader());

    @Test
    void mockitoIsFoundInTests() {
        assertThat(detector).isInstanceOf(MockitoMockDetector.class);
    }

    @Test
    void mockOfClass() {
        assertThat(detector.detect(Mockito.mock(Clock.class)))
                .isEqualTo(new MockDetector.Mock(MockKind.MOCK, Clock.class));
    }

    @Test
    void mockOfInterface() {
        assertThat(detector.detect(Mockito.mock(Mailer.class)))
                .isEqualTo(new MockDetector.Mock(MockKind.MOCK, Mailer.class));
    }

    @Test
    void spyIsNotPlainMock() {
        assertThat(detector.detect(Mockito.spy(new Clock())))
                .isEqualTo(new MockDetector.Mock(MockKind.SPY, Clock.class));
    }

    @Test
    void realObjectIsNotMock() {
        assertThat(detector.detect(new Clock())).isNull();
    }

    // загрузчик, через который Mockito не виден, например платформенный
    @Test
    void withoutMockitoNothingIsDetected() {
        MockDetector none = MockitoMockDetector.forClassLoader(ClassLoader.getPlatformClassLoader());
        assertThat(none).isSameAs(MockDetector.NONE);
        assertThat(none.detect(Mockito.mock(Clock.class))).isNull();
    }
}
