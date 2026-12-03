package org.artyomlbch.beangraphvisualizer.visualizer.analysis;

import org.artyomlbch.beangraphvisualizer.visualizer.analysis.cycle.BeanCycleFinder;
import org.artyomlbch.beangraphvisualizer.visualizer.analysis.cycle.CycleReport;
import org.artyomlbch.beangraphvisualizer.visualizer.analysis.cycle.ModuleCycleFinder;
import org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.ArchitectureReport;
import org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.ArchitectureRule;
import org.artyomlbch.beangraphvisualizer.visualizer.analysis.rule.Finding;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.BeanGraph;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.store.GraphRepository;

import java.util.Comparator;
import java.util.List;

// работает по полному графу, фильтры на результат не влияют
//
// граф строится один раз при старте приложения и дальше не меняется, поэтому циклы
// считаются при первом запросе и запоминаются
public class AnalysisService {

    // граф и посчитанный по нему отчет хранятся вместе, чтобы их нельзя было прочитать отдельно
    private record CachedReport(BeanGraph graph, CycleReport report, ArchitectureReport architecture) {
    }

    private static final Comparator<Finding> FINDING_ORDER = Comparator
            .comparing(Finding::severity)
            .thenComparing(Finding::rule)
            .thenComparing(finding -> String.join(",", finding.beans()));

    private final GraphRepository graphRepository;
    private final BeanCycleFinder beanCycleFinder;
    private final ModuleCycleFinder moduleCycleFinder;
    private final List<ArchitectureRule> rules;
    private volatile CachedReport cached;

    public AnalysisService(GraphRepository graphRepository, BeanCycleFinder beanCycleFinder,
                           ModuleCycleFinder moduleCycleFinder, List<ArchitectureRule> rules) {
        this.graphRepository = graphRepository;
        this.beanCycleFinder = beanCycleFinder;
        this.moduleCycleFinder = moduleCycleFinder;
        this.rules = List.copyOf(rules);
    }

    public CycleReport findCycles() {
        return current().report();
    }

    public ArchitectureReport checkArchitecture() {
        return current().architecture();
    }

    private CachedReport current() {
        BeanGraph graph = graphRepository.getGraph();
        CachedReport current = cached;
        if (current == null || current.graph() != graph) {
            current = new CachedReport(graph, analyze(graph), checkRules(graph));
            cached = current;
        }
        return current;
    }

    private CycleReport analyze(BeanGraph graph) {
        return new CycleReport(beanCycleFinder.find(graph), moduleCycleFinder.find(graph));
    }

    private ArchitectureReport checkRules(BeanGraph graph) {
        List<Finding> findings = rules.stream()
                .flatMap(rule -> rule.check(graph).stream())
                .sorted(FINDING_ORDER)
                .toList();
        return new ArchitectureReport(findings);
    }
}
