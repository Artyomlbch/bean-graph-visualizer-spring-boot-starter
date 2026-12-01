package org.artyomlbch.beangraphvisualizer.exporter;

import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.features.BeanFeatures;
import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.model.EdgeKind;
import org.artyomlbch.beangraphvisualizer.exporter.shaded.graph.model.InjectionType;
import org.jspecify.annotations.Nullable;

import java.util.List;

// один файл одного контекста Spring (в порядке полей json)
record DatasetFile(
        int formatVersion,
        String exporterVersion,
        Project project,
        Context context,
        List<BeanFeatures> beans,
        List<Edge> edges
) {

    static final int FORMAT_VERSION = 1;

    record Project(
            String name,
            @Nullable String source,
            @Nullable String commit,
            @Nullable String springBootVersion,
            @Nullable String springVersion,
            String javaVersion,
            List<String> applicationPackages,
            String exportedAt
    ) {
    }

    // parentId есть у дочерних контекстов
    record Context(@Nullable String id, @Nullable String parentId, String displayName, List<String> activeProfiles) {
    }

    record Edge(String from, String to, EdgeKind kind, @Nullable InjectionType injectionType,
                @Nullable String declaredType) {
    }
}
