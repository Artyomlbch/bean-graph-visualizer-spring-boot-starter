package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanEdge;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanNode;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.EdgeKind;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

final class RuleSupport {

    private RuleSupport() {
    }

    static boolean isApplicationBean(BeanNode node) {
        return !Boolean.TRUE.equals(node.isSystem());
    }

    // ребра только с типом внедрения injection
    static List<BeanEdge> injections(BeanGraph graph) {
        return graph.getEdges().stream()
                .filter(edge -> edge.kind() == EdgeKind.INJECTION)
                .toList();
    }

    // фильтр ребер по условию, затем группировка по одному из концов
    static Map<BeanNode, List<BeanEdge>> groupBy(List<BeanEdge> edges, Function<BeanEdge, BeanNode> key,
                                                 Predicate<BeanEdge> filter) {
        return edges.stream()
                .filter(filter)
                .collect(Collectors.groupingBy(key, LinkedHashMap::new, Collectors.toList()));
    }

    static long distinct(List<BeanEdge> edges, Function<BeanEdge, BeanNode> end) {
        return edges.stream().map(end).map(BeanNode::id).distinct().count();
    }
}
