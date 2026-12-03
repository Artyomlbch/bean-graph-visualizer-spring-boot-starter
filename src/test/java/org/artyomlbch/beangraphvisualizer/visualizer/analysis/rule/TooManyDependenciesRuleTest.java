package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.configuration;
import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.service;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.graph;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.system;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.user;
import static org.assertj.core.api.Assertions.assertThat;

class TooManyDependenciesRuleTest {

    private final TooManyDependenciesRule rule = new TooManyDependenciesRule(2);

    @Test
    void beanOverTheLimitIsReported() {
        BeanGraph graph = graph()
                .with(service("orders"), user("a"), user("b"), system("c"))
                .edge("orders", "a")
                .edge("orders", "b")
                .edge("orders", "c")
                .build();

        assertThat(rule.check(graph)).singleElement().satisfies(finding -> {
            assertThat(finding.rule()).isEqualTo(TooManyDependenciesRule.ID);
            assertThat(finding.severity()).isEqualTo(Severity.WARNING);
            assertThat(finding.beans()).containsExactly("orders");
            assertThat(finding.edges()).hasSize(3);
            assertThat(finding.details()).isEqualTo(Map.of("count", 3L, "limit", 2));
        });
    }

    @Test
    void beanAtTheLimitIsFine() {
        BeanGraph graph = graph()
                .with(service("orders"), user("a"), user("b"))
                .edge("orders", "a")
                .edge("orders", "b")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void configurationIsSkipped() {
        BeanGraph graph = graph()
                .with(configuration("config"), user("a"), user("b"), user("c"))
                .edge("config", "a")
                .edge("config", "b")
                .edge("config", "c")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void frameworkBeanIsSkipped() {
        BeanGraph graph = graph()
                .with(system("dataSource"), system("a"), system("b"), system("c"))
                .edge("dataSource", "a")
                .edge("dataSource", "b")
                .edge("dataSource", "c")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void onlyInjectionsAreCounted() {
        BeanGraph graph = graph()
                .with(service("orders"), user("a"), configuration("config"), user("b"))
                .edge("orders", "a")
                .declaredIn("orders", "config")
                .dependsOn("orders", "b")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void reportedEdgesBelongToTheBean() {
        BeanGraph graph = graph()
                .with(service("orders"), service("other"), user("a"), user("b"), user("c"))
                .edge("orders", "a")
                .edge("orders", "b")
                .edge("orders", "c")
                .edge("other", "a")
                .build();

        List<Finding> findings = rule.check(graph);

        assertThat(findings).singleElement()
                .satisfies(finding -> assertThat(finding.edges())
                        .allSatisfy(edge -> assertThat(edge.source().id()).isEqualTo("orders")));
    }
}
