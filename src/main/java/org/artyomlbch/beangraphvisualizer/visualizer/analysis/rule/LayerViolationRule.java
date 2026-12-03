package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanEdge;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanNode;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.Stereotype;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class LayerViolationRule implements ArchitectureRule {

    public static final String ID = "layer-violation";

    public enum Pattern {
        CONTROLLER_INJECTED(Severity.VIOLATION),
        REPOSITORY_TO_SERVICE(Severity.VIOLATION),
        CONTROLLER_TO_REPOSITORY(Severity.WARNING),
        REPOSITORY_TO_REPOSITORY(Severity.INFO);

        private final Severity severity;

        Pattern(Severity severity) {
            this.severity = severity;
        }

        public Severity severity() {
            return severity;
        }
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public List<Finding> check(BeanGraph graph) {
        List<Finding> findings = new ArrayList<>();
        for (BeanEdge edge : RuleSupport.injections(graph)) {
            BeanNode source = edge.source();
            if (!RuleSupport.isApplicationBean(source) || source.stereotype() == Stereotype.CONFIGURATION) {
                continue;
            }
            Pattern pattern = pattern(source.stereotype(), edge.target().stereotype());
            if (pattern != null) {
                findings.add(new Finding(ID, pattern.severity(), List.of(source.id(), edge.target().id()),
                        List.of(edge), Map.of("pattern", pattern.name())));
            }
        }
        return findings;
    }

    static @Nullable Pattern pattern(Stereotype source, Stereotype target) {
        if (target == Stereotype.CONTROLLER) {
            return Pattern.CONTROLLER_INJECTED;
        }
        if (source == Stereotype.REPOSITORY && target == Stereotype.SERVICE) {
            return Pattern.REPOSITORY_TO_SERVICE;
        }
        if (source == Stereotype.CONTROLLER && target == Stereotype.REPOSITORY) {
            return Pattern.CONTROLLER_TO_REPOSITORY;
        }
        if (source == Stereotype.REPOSITORY && target == Stereotype.REPOSITORY) {
            return Pattern.REPOSITORY_TO_REPOSITORY;
        }
        return null;
    }
}
