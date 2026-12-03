package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanEdge;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanScope;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class PrototypeInSingletonRule implements ArchitectureRule {

    public static final String ID = "prototype-in-singleton";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public List<Finding> check(BeanGraph graph) {
        List<Finding> findings = new ArrayList<>();
        for (BeanEdge edge : RuleSupport.injections(graph)) {
            if (RuleSupport.isApplicationBean(edge.source()) && RuleSupport.isApplicationBean(edge.target())
                    && edge.source().scope() == BeanScope.SINGLETON && edge.target().scope() == BeanScope.PROTOTYPE) {
                findings.add(new Finding(ID, Severity.WARNING, List.of(edge.source().id(), edge.target().id()),
                        List.of(edge), Map.of()));
            }
        }
        return findings;
    }
}
