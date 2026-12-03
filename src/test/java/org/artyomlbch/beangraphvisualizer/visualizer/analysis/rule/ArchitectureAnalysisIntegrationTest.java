package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.analysis.AnalysisService;
import org.artyomlbch.beangraphvisualizer.testapp.architecture.ArchitectureTestApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = ArchitectureTestApplication.class, properties = {
        "ioc-visualizer.enabled=true",
        "ioc-visualizer.analysis.max-dependencies=2",
        "ioc-visualizer.analysis.max-dependents=2"
})
class ArchitectureAnalysisIntegrationTest {

    private static final String ARCHITECTURE_URL = "/api/ioc-visualizer/analysis/architecture";

    @Autowired
    private AnalysisService analysisService;

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private List<Finding> findings(String rule) {
        return analysisService.checkArchitecture().findings().stream()
                .filter(finding -> finding.rule().equals(rule))
                .toList();
    }

    @Test
    void beansOverTheDependencyLimit() {
        assertThat(findings(TooManyDependenciesRule.ID))
                .extracting(Finding::beans)
                .containsExactlyInAnyOrder(List.of("catalogController"), List.of("catalogService"));
    }

    @Test
    void beanUsedByMany() {
        assertThat(findings(TooManyDependentsRule.ID))
                .singleElement()
                .satisfies(finding -> {
                    assertThat(finding.beans()).containsExactly("auditTrail");
                    assertThat(finding.details()).containsEntry("count", 4L);
                });
    }

    @Test
    void layerViolations() {
        assertThat(findings(LayerViolationRule.ID))
                .extracting(Finding::beans, finding -> finding.details().get("pattern"))
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(List.of("catalogController", "catalogRepository"),
                                "CONTROLLER_TO_REPOSITORY"),
                        org.assertj.core.groups.Tuple.tuple(List.of("catalogRepository", "mailService"),
                                "REPOSITORY_TO_SERVICE"),
                        org.assertj.core.groups.Tuple.tuple(List.of("mailService", "statusController"),
                                "CONTROLLER_INJECTED"));
    }

    @Test
    void fieldInjection() {
        assertThat(findings(FieldInjectionRule.ID))
                .extracting(Finding::beans)
                .containsExactly(List.of("catalogService"));
    }

    @Test
    void prototypeInSingletonIgnoresObjectProvider() {
        assertThat(findings(PrototypeInSingletonRule.ID))
                .extracting(Finding::beans)
                .containsExactly(List.of("catalogService", "reportBuilder"));
    }

    @Test
    void findingsGoFromViolationsToInfo() {
        assertThat(analysisService.checkArchitecture().findings())
                .extracting(Finding::severity)
                .isSortedAccordingTo(Enum::compareTo);
    }

    @Test
    void endpointReturnsJson() throws Exception {
        mvc.perform(get(ARCHITECTURE_URL))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.findings[0].severity").value("VIOLATION"))
                .andExpect(jsonPath("$.findings[*].rule").value(hasItems(
                        TooManyDependenciesRule.ID, TooManyDependentsRule.ID, LayerViolationRule.ID,
                        FieldInjectionRule.ID, PrototypeInSingletonRule.ID)))
                .andExpect(jsonPath("$.findings[0].edges[0].source.id").exists());
    }

    @Test
    void endpointReturnsXml() throws Exception {
        mvc.perform(get(ARCHITECTURE_URL).param("format", "xml"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML));
    }
}
