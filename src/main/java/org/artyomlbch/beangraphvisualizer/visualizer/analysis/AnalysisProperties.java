package org.artyomlbch.beangraphvisualizer.visualizer.analysis;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.Set;

@ConfigurationProperties(prefix = "ioc-visualizer.analysis")
public record AnalysisProperties(
        @DefaultValue("7") int maxDependencies,
        @DefaultValue("10") int maxDependents,
        @DefaultValue Set<String> disabledRules
) {
}
