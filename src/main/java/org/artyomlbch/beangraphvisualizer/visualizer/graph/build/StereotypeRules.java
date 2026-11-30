package org.artyomlbch.beangraphvisualizer.visualizer.graph.build;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.Stereotype;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.MergedAnnotation;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.core.annotation.MergedAnnotations.SearchStrategy;
import org.springframework.core.annotation.RepeatableContainers;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.util.ClassUtils;

import java.lang.annotation.Annotation;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Правило, по которому стереотип бина известен без модели
// по аннотакции стереотипа или по наследованию от интерфейса Spring Data
// испольузуется стартером и выгрузчиком
public final class StereotypeRules {

    private static final String SPRING_DATA_PACKAGE = "org.springframework.data.";
    private static final String SPRING_DATA_REPOSITORY = "org.springframework.data.repository.Repository";
    private static final String SPRING_DATA_REPOSITORY_DEFINITION = "org.springframework.data.repository.RepositoryDefinition";

    // откуда известен стереотип
    public enum Source {
        ANNOTATION,
        SPRING_DATA
    }

    // найденный стереотип
    // via это аннотация, объявленная на классе (или родителе), через которую нашелся стереотип,
    // например, RestController для CONTROLLER, или интерфейс Spring Data для SPRING_DATA
    public record Detection(Stereotype stereotype, Source source, String via) {
    }

    private record AnnotationRule(Class<? extends Annotation> annotation, Stereotype stereotype) {
    }

    private static final List<AnnotationRule> ANNOTATION_RULES = List.of(
            new AnnotationRule(Controller.class, Stereotype.CONTROLLER),
            new AnnotationRule(Service.class, Stereotype.SERVICE),
            new AnnotationRule(Repository.class, Stereotype.REPOSITORY),
            new AnnotationRule(Configuration.class, Stereotype.CONFIGURATION)
    );

    private StereotypeRules() {
    }

    public static Stereotype stereotypeOf(Class<?> beanClass) {
        Detection detection = detect(beanClass);
        return (detection != null) ? detection.stereotype() : Stereotype.UNKNOWN;
    }

    public static @Nullable Detection detect(Class<?> beanClass) {
        MergedAnnotations annotations = MergedAnnotations.from(beanClass, SearchStrategy.TYPE_HIERARCHY,
                RepeatableContainers.none());
        for (AnnotationRule rule : ANNOTATION_RULES) {
            MergedAnnotation<? extends Annotation> found = annotations.get(rule.annotation());
            if (found.isPresent()) {
                return new Detection(rule.stereotype(), Source.ANNOTATION, found.getRoot().getType().getName());
            }
        }

        String springDataVia = springDataVia(beanClass);
        if (springDataVia != null) {
            return new Detection(Stereotype.REPOSITORY, Source.SPRING_DATA, springDataVia);
        }
        return null;
    }

    public static boolean isSpringDataRepository(Class<?> beanClass) {
        return springDataVia(beanClass) != null;
    }

    // через что тип является репозиторием Spring Data
    private static @Nullable String springDataVia(Class<?> beanClass) {
        // @RepositoryDefinition на самом типе или на его родителях и интерфейсах
        if (MergedAnnotations.from(beanClass, SearchStrategy.TYPE_HIERARCHY)
                .isPresent(SPRING_DATA_REPOSITORY_DEFINITION)) {
            return SPRING_DATA_REPOSITORY_DEFINITION;
        }

        // ClassUtils.isPresent возвращает true, если класс можно загрузить через загрузчик бина,
        // то есть если Spring Data подключен
        ClassLoader loader = beanClass.getClassLoader();
        if (!ClassUtils.isPresent(SPRING_DATA_REPOSITORY, loader)) {
            return null;
        }
        Class<?> repository = ClassUtils.resolveClassName(SPRING_DATA_REPOSITORY, loader);
        if (!repository.isAssignableFrom(beanClass)) {
            return null;
        }
        return nearestSpringDataInterface(beanClass, repository).getName();
    }

    // ближайший к классу интерфейс из Spring Data
    private static Class<?> nearestSpringDataInterface(Class<?> beanClass, Class<?> repository) {
        Deque<Class<?>> queue = new ArrayDeque<>();
        Set<Class<?>> seen = new HashSet<>();
        queue.add(beanClass);
        while (!queue.isEmpty()) {
            Class<?> current = queue.poll();
            for (Class<?> parent : current.getInterfaces()) {
                if (parent.getName().startsWith(SPRING_DATA_PACKAGE) && repository.isAssignableFrom(parent)) {
                    return parent;
                }
                if (seen.add(parent)) {
                    queue.add(parent);
                }
            }
            Class<?> superclass = current.getSuperclass();
            if (superclass != null && seen.add(superclass)) {
                queue.add(superclass);
            }
        }
        return repository;
    }
}
