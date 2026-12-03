package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.service;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.graph;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.system;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.user;
import static org.assertj.core.api.Assertions.assertThat;

class TooManyDependentsRuleTest {

    private final TooManyDependentsRule rule = new TooManyDependentsRule(2);

    @Test
    void beanUsedByManyIsReported() {
        BeanGraph graph = graph()
                .with(service("audit"), user("a"), user("b"), system("c"))
                .edge("a", "audit")
                .edge("b", "audit")
                .edge("c", "audit")
                .build();

        assertThat(rule.check(graph)).singleElement().satisfies(finding -> {
            assertThat(finding.rule()).isEqualTo(TooManyDependentsRule.ID);
            assertThat(finding.severity()).isEqualTo(Severity.INFO);
            assertThat(finding.beans()).containsExactly("audit");
            assertThat(finding.edges()).hasSize(3);
            assertThat(finding.details()).isEqualTo(Map.of("count", 3L, "limit", 2));
        });
    }

    @Test
    void frameworkBeanUsedByManyIsSkipped() {
        BeanGraph graph = graph()
                .with(system("dataSource"), user("a"), user("b"), user("c"))
                .edge("a", "dataSource")
                .edge("b", "dataSource")
                .edge("c", "dataSource")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void declaredInLinksAreNotUsage() {
        BeanGraph graph = graph()
                .with(user("config"), user("a"), user("b"), user("c"))
                .declaredIn("a", "config")
                .declaredIn("b", "config")
                .declaredIn("c", "config")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }
}
