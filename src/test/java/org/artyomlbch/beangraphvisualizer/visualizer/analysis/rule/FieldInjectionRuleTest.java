package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.InjectionType;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.service;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.graph;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.system;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.user;
import static org.assertj.core.api.Assertions.assertThat;

class FieldInjectionRuleTest {

    private final FieldInjectionRule rule = new FieldInjectionRule();

    @Test
    void fieldInjectionsAreCollectedPerBean() {
        BeanGraph graph = graph()
                .with(service("orders"), user("a"), user("b"), user("c"))
                .injection("orders", "a", InjectionType.FIELD, "com.example.app.a")
                .injection("orders", "b", InjectionType.FIELD, "com.example.app.b")
                .injection("orders", "c", InjectionType.CONSTRUCTOR, "com.example.app.c")
                .build();

        assertThat(rule.check(graph)).singleElement().satisfies(finding -> {
            assertThat(finding.rule()).isEqualTo(FieldInjectionRule.ID);
            assertThat(finding.severity()).isEqualTo(Severity.INFO);
            assertThat(finding.beans()).containsExactly("orders");
            assertThat(finding.edges()).hasSize(2);
            assertThat(finding.details()).isEqualTo(Map.of("count", 2L));
        });
    }

    @Test
    void constructorAndSetterInjectionAreFine() {
        BeanGraph graph = graph()
                .with(service("orders"), user("a"), user("b"))
                .injection("orders", "a", InjectionType.CONSTRUCTOR, "com.example.app.a")
                .injection("orders", "b", InjectionType.SETTER, "com.example.app.b")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void frameworkBeanIsSkipped() {
        BeanGraph graph = graph()
                .with(system("handler"), user("a"))
                .injection("handler", "a", InjectionType.FIELD, "com.example.app.a")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }
}
