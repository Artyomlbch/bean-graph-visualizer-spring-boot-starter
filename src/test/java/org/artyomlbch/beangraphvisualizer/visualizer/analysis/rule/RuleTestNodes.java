package org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanNode;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanScope;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.Stereotype;

import static org.artyomlbch.beangraphvisualizer.visualizer.support.TestGraphs.bean;

final class RuleTestNodes {

    private RuleTestNodes() {
    }

    static BeanNode controller(String id) {
        return bean(id, "com.example.app." + id, Stereotype.CONTROLLER);
    }

    static BeanNode service(String id) {
        return bean(id, "com.example.app." + id, Stereotype.SERVICE);
    }

    static BeanNode repository(String id) {
        return bean(id, "com.example.app." + id, Stereotype.REPOSITORY);
    }

    static BeanNode configuration(String id) {
        return bean(id, "com.example.app." + id, Stereotype.CONFIGURATION);
    }

    static BeanNode prototypeBean(String id) {
        return new BeanNode(id, "com.example.app." + id, BeanScope.PROTOTYPE, false, Stereotype.UNKNOWN);
    }

    static BeanNode systemController(String id) {
        return new BeanNode(id, "org.springframework." + id, BeanScope.SINGLETON, true, Stereotype.CONTROLLER);
    }

    static BeanNode systemPrototype(String id) {
        return new BeanNode(id, "org.springframework." + id, BeanScope.PROTOTYPE, true, Stereotype.UNKNOWN);
    }
}
