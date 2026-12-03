package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;

import java.util.List;

// архитектурное правило для проверки
public interface ArchitectureRule {

    String id();

    List<Finding> check(BeanGraph graph);
}
