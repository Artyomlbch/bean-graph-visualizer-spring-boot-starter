package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanEdge;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanNode;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.InjectionType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class FieldInjectionRule implements ArchitectureRule {

    public static final String ID = "field-injection";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public List<Finding> check(BeanGraph graph) {
        List<Finding> findings = new ArrayList<>();
        Map<BeanNode, List<BeanEdge>> bySource = RuleSupport.groupBy(RuleSupport.injections(graph), BeanEdge::source,
                edge -> RuleSupport.isApplicationBean(edge.source()) && edge.injectionType() == InjectionType.FIELD);
        bySource.forEach((bean, edges) -> findings.add(new Finding(ID, Severity.INFO, List.of(bean.id()), edges,
                Map.of("count", RuleSupport.distinct(edges, BeanEdge::target)))));
        return findings;
    }
}
