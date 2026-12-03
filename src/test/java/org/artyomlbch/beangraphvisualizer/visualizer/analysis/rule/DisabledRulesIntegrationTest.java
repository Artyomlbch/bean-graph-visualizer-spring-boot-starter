package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.analysis.AnalysisService;
import org.artyomlbch.beangraphvisualizer.testapp.architecture.ArchitectureTestApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = ArchitectureTestApplication.class, properties = {
        "ioc-visualizer.enabled=true",
        "ioc-visualizer.analysis.disabled-rules=field-injection,layer-violation"
})
class DisabledRulesIntegrationTest {

    @Autowired
    private AnalysisService analysisService;

    @Test
    void disabledRulesAreNotRun() {
        assertThat(analysisService.checkArchitecture().findings())
                .extracting(Finding::rule)
                .doesNotContain(FieldInjectionRule.ID, LayerViolationRule.ID)
                .contains(PrototypeInSingletonRule.ID);
    }

    @Test
    void defaultLimitsAreHigherThanThisApplication() {
        assertThat(analysisService.checkArchitecture().findings())
                .extracting(Finding::rule)
                .doesNotContain(TooManyDependenciesRule.ID, TooManyDependentsRule.ID);
    }
}
