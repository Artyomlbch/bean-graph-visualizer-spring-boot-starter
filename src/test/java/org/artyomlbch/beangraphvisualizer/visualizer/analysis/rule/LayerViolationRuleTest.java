package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.LayerViolationRule.Pattern;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.Stereotype;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.configuration;
import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.controller;
import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.repository;
import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.service;
import static org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.RuleTestNodes.systemController;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.graph;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.system;
import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.user;
import static org.assertj.core.api.Assertions.assertThat;

class LayerViolationRuleTest {

    private final LayerViolationRule rule = new LayerViolationRule();

    @Test
    void usualLayersAreFine() {
        BeanGraph graph = graph()
                .with(controller("web"), service("orders"), service("pricing"), repository("store"), user("helper"))
                .edge("web", "orders")
                .edge("orders", "pricing")
                .edge("orders", "store")
                .edge("orders", "helper")
                .edge("helper", "store")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void injectedControllerIsViolation() {
        BeanGraph graph = graph()
                .with(service("orders"), controller("web"))
                .edge("orders", "web")
                .build();

        assertThat(rule.check(graph)).singleElement().satisfies(finding -> {
            assertThat(finding.rule()).isEqualTo(LayerViolationRule.ID);
            assertThat(finding.severity()).isEqualTo(Severity.VIOLATION);
            assertThat(finding.beans()).containsExactly("orders", "web");
            assertThat(finding.edges()).singleElement()
                    .satisfies(edge -> assertThat(edge.target().id()).isEqualTo("web"));
            assertThat(finding.details()).isEqualTo(Map.of("pattern", "CONTROLLER_INJECTED"));
        });
    }

    @Test
    void beanWithoutStereotypeInjectingControllerIsViolation() {
        BeanGraph graph = graph()
                .with(user("helper"), systemController("errorController"))
                .edge("helper", "errorController")
                .build();

        assertThat(rule.check(graph)).singleElement()
                .satisfies(finding -> assertThat(finding.details()).containsEntry("pattern", "CONTROLLER_INJECTED"));
    }

    @Test
    void repositoryUsingServiceIsViolation() {
        BeanGraph graph = graph()
                .with(repository("store"), service("orders"))
                .edge("store", "orders")
                .build();

        assertThat(rule.check(graph)).singleElement().satisfies(finding -> {
            assertThat(finding.severity()).isEqualTo(Severity.VIOLATION);
            assertThat(finding.details()).containsEntry("pattern", "REPOSITORY_TO_SERVICE");
        });
    }

    @Test
    void controllerSkippingServiceIsWarning() {
        BeanGraph graph = graph()
                .with(controller("web"), repository("store"))
                .edge("web", "store")
                .build();

        assertThat(rule.check(graph)).singleElement().satisfies(finding -> {
            assertThat(finding.severity()).isEqualTo(Severity.WARNING);
            assertThat(finding.details()).containsEntry("pattern", "CONTROLLER_TO_REPOSITORY");
        });
    }

    @Test
    void repositoryUsingRepositoryIsInfo() {
        BeanGraph graph = graph()
                .with(repository("store"), repository("archive"))
                .edge("store", "archive")
                .build();

        assertThat(rule.check(graph)).singleElement()
                .satisfies(finding -> assertThat(finding.severity()).isEqualTo(Severity.INFO));
    }

    @Test
    void configurationMayWireAnything() {
        BeanGraph graph = graph()
                .with(configuration("config"), controller("web"), repository("store"))
                .edge("config", "web")
                .edge("config", "store")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void frameworkSourceIsSkipped() {
        BeanGraph graph = graph()
                .with(system("handlerMapping"), controller("web"))
                .edge("handlerMapping", "web")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void onlyInjectionsAreChecked() {
        BeanGraph graph = graph()
                .with(repository("store"), service("orders"))
                .dependsOn("store", "orders")
                .build();

        assertThat(rule.check(graph)).isEmpty();
    }

    @Test
    void patternTable() {
        assertThat(LayerViolationRule.pattern(Stereotype.SERVICE, Stereotype.REPOSITORY)).isNull();
        assertThat(LayerViolationRule.pattern(Stereotype.UNKNOWN, Stereotype.SERVICE)).isNull();
        assertThat(LayerViolationRule.pattern(Stereotype.CONTROLLER, Stereotype.CONTROLLER))
                .isEqualTo(Pattern.CONTROLLER_INJECTED);
        assertThat(LayerViolationRule.pattern(Stereotype.REPOSITORY, Stereotype.CONTROLLER))
                .isEqualTo(Pattern.CONTROLLER_INJECTED);
    }
}
