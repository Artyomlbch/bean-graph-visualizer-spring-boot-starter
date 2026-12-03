package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanEdge;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class TooManyDependentsRule implements ArchitectureRule {

    public static final String ID = "too-many-dependents";

    private final int limit;

    public TooManyDependentsRule(int limit) {
        this.limit = limit;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public List<Finding> check(BeanGraph graph) {
        List<Finding> findings = new ArrayList<>();
        Map<BeanNode, List<BeanEdge>> byTarget = RuleSupport.groupBy(RuleSupport.injections(graph), BeanEdge::target,
                edge -> RuleSupport.isApplicationBean(edge.target()));
        byTarget.forEach((bean, edges) -> {
            long count = RuleSupport.distinct(edges, BeanEdge::source);
            if (count > limit) {
                findings.add(new Finding(ID, Severity.INFO, List.of(bean.id()), edges,
                        Map.of("count", count, "limit", limit)));
            }
        });
        return findings;
    }
}
