package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanEdge;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanNode;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.Stereotype;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class TooManyDependenciesRule implements ArchitectureRule {

    public static final String ID = "too-many-dependencies";

    private final int limit;

    public TooManyDependenciesRule(int limit) {
        this.limit = limit;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public List<Finding> check(BeanGraph graph) {
        List<Finding> findings = new ArrayList<>();
        Map<BeanNode, List<BeanEdge>> bySource = RuleSupport.groupBy(RuleSupport.injections(graph), BeanEdge::source,
                edge -> RuleSupport.isApplicationBean(edge.source())
                        && edge.source().stereotype() != Stereotype.CONFIGURATION);

        bySource.forEach((bean, edges) -> {
            long count = RuleSupport.distinct(edges, BeanEdge::target);
            if (count > limit) {
                findings.add(new Finding(ID, Severity.WARNING, List.of(bean.id()), edges,
                        Map.of("count", count, "limit", limit)));
            }
        });

        return findings;
    }
}
