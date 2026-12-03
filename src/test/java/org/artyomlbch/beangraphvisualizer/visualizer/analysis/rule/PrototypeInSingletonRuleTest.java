package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.junit.jupiter.api.Test;

import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.prototypeBean;
import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.service;
import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.systemPrototype;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.graph;
import static org.assertj.core.api.Assertions.assertThat;

class PrototypeInSingletonRuleTest {

    private final PrototypeInSingletonRule rule = new PrototypeInSingletonRule();

    @Test
    void prototypeInjectedIntoSingletonIsReported() {
        BeanGraph graph = graph()
                .with(service("reports"), prototypeBean("builder"))
                .edge("reports", "builder")
                .build();

        assertThat(rule.check(graph)).singleElement().satisfies(finding -> {
            assertThat(finding.rule()).isEqualTo(PrototypeInSingletonRule.ID);
            assertThat(finding.severity()).isEqualTo(Severity.WARNING);
            assertThat(finding.beans()).containsExactly("reports", "builder");
            assertThat(finding.edges()).hasSize(1);
        });
    }

    @Test
    void prototypeInsidePrototypeIsFine() {
        BeanGraph graph = graph()
                .with(prototypeBean("outer"), prototypeBean("inner"))
                .edge("outer", "inner")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void frameworkPrototypeIsSkipped() {
        BeanGraph graph = graph()
                .with(service("client"), systemPrototype("restClientBuilder"))
                .edge("client", "restClientBuilder")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }
}
