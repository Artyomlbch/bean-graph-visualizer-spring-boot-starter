package org.artyomlbch.beangraphvisualizer.visualizer.graph.features;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.AnnotationInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ClassKind;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ConstructorInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.FieldInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.MethodInfo;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.features.BeanFeatures.ParameterInfo;
import org.springframework.core.ResolvableType;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntFunction;

// Сведения о классе бина, которые видны через рефлексию.
// Типы записываются с дженериками, подставленными относительно класса бина:
// у OwnerRepository extends CrudRepository<Owner, Integer> интерфейс будет
// CrudRepository<Owner, Integer>, а не просто CrudRepository
final class ClassFeatureReader {

    private ClassFeatureReader() {
    }

    // сведения о самом классе, есть у всех бинов
    record ClassInfo(ClassKind kind, List<String> modifiers, List<AnnotationInfo> annotations,
                     List<String> hierarchyAnnotations, List<String> superclasses, List<String> interfaces) {
    }

    // поля, конструкторы и методы, только у бинов приложения
    record Members(List<FieldInfo> fields, List<ConstructorInfo> constructors, List<MethodInfo> methods) {
    }

    static ClassInfo classInfo(Class<?> type) {
        return new ClassInfo(
                kindOf(type),
                modifiers(type.getModifiers() & Modifier.classModifiers()),
                classAnnotations(type),
                hierarchyAnnotations(type),
                superclasses(type),
                interfaces(type));
    }

    static Members members(Class<?> type) {
        return new Members(fields(type), constructors(type), methods(type));
    }

    static ClassKind kindOf(Class<?> type) {
        if (type.isInterface()) {
            return ClassKind.INTERFACE;
        }
        // у констант enum с телом свой анонимный класс, у которого isEnum() == false
        if (Enum.class.isAssignableFrom(type) && type != Enum.class) {
            return ClassKind.ENUM;
        }
        if (type.isRecord()) {
            return ClassKind.RECORD;
        }
        return ClassKind.CLASS;
    }

    // Modifier.toString пишет слова в порядке, принятом в Java: public static final
    static List<String> modifiers(int flags) {
        String text = Modifier.toString(flags);
        return text.isEmpty() ? List.of() : List.of(text.split(" "));
    }

    // аннотации java.lang.annotation (@Retention, @Target...) и служебная kotlin.Metadata
    // ничего не говорят о роли класса
    static boolean isIgnored(Class<? extends Annotation> type) {
        String name = type.getName();
        return name.startsWith("java.lang.annotation.") || name.equals("kotlin.Metadata");
    }

    // аннотации, объявленные на самом классе, вместе с мета-аннотациями
    static List<AnnotationInfo> classAnnotations(Class<?> type) {
        List<AnnotationInfo> result = new ArrayList<>();
        for (Annotation annotation : type.getDeclaredAnnotations()) {
            if (!isIgnored(annotation.annotationType())) {
                result.add(new AnnotationInfo(annotation.annotationType().getName(),
                        metaAnnotations(annotation.annotationType())));
            }
        }
        result.sort(Comparator.comparing(AnnotationInfo::type));
        return List.copyOf(result);
    }

    // все мета-аннотации по цепочке: для @RestController это @Controller, @Component,
    // @Indexed и @ResponseBody. Обход в ширину, seen защищает от циклов
    // (аннотации могут помечать друг друга)
    static List<String> metaAnnotations(Class<? extends Annotation> annotationType) {
        Set<String> meta = new TreeSet<>();
        Set<Class<?>> seen = new HashSet<>();
        Deque<Class<? extends Annotation>> queue = new ArrayDeque<>();
        seen.add(annotationType);
        queue.add(annotationType);
        while (!queue.isEmpty()) {
            Class<? extends Annotation> current = queue.poll();
            for (Annotation annotation : current.getDeclaredAnnotations()) {
                Class<? extends Annotation> type = annotation.annotationType();
                if (isIgnored(type) || !seen.add(type)) {
                    continue;
                }
                meta.add(type.getName());
                queue.add(type);
            }
        }
        return List.copyOf(meta);
    }

    // аннотации родителей и всех интерфейсов, только имена
    static List<String> hierarchyAnnotations(Class<?> type) {
        Set<String> result = new TreeSet<>();
        for (Class<?> parent : hierarchy(type)) {
            result.addAll(annotationNames(parent));
        }
        return List.copyOf(result);
    }

    // родители без Object и все интерфейсы, без самого класса
    private static Set<Class<?>> hierarchy(Class<?> type) {
        Set<Class<?>> result = new LinkedHashSet<>();
        Deque<Class<?>> queue = new ArrayDeque<>();
        queue.add(type);
        while (!queue.isEmpty()) {
            Class<?> current = queue.poll();
            List<Class<?>> parents = new ArrayList<>(Arrays.asList(current.getInterfaces()));
            if (current.getSuperclass() != null && current.getSuperclass() != Object.class) {
                parents.add(current.getSuperclass());
            }
            for (Class<?> parent : parents) {
                if (result.add(parent)) {
                    queue.add(parent);
                }
            }
        }
        return result;
    }

    // цепочка родителей от ближнего, без Object
    static List<String> superclasses(Class<?> type) {
        List<String> result = new ArrayList<>();
        ResolvableType current = ResolvableType.forClass(type).getSuperType();
        while (current != ResolvableType.NONE && current.resolve() != null && current.resolve() != Object.class) {
            result.add(current.toString());
            current = current.getSuperType();
        }
        return List.copyOf(result);
    }

    // все интерфейсы: свои, родителей и родительских интерфейсов
    static List<String> interfaces(Class<?> type) {
        Set<String> result = new TreeSet<>();
        Deque<ResolvableType> queue = new ArrayDeque<>();
        queue.add(ResolvableType.forClass(type));
        while (!queue.isEmpty()) {
            ResolvableType current = queue.poll();
            for (ResolvableType parent : current.getInterfaces()) {
                if (result.add(parent.toString())) {
                    queue.add(parent);
                }
            }
            ResolvableType superType = current.getSuperType();
            if (superType != ResolvableType.NONE && superType.resolve() != null) {
                queue.add(superType);
            }
        }
        return List.copyOf(result);
    }

    // поля самого класса без static и без синтетических (this$0 у внутренних классов)
    static List<FieldInfo> fields(Class<?> type) {
        List<FieldInfo> result = new ArrayList<>();
        for (Field field : type.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) {
                continue;
            }
            result.add(new FieldInfo(
                    field.getName(),
                    ResolvableType.forField(field, type).toString(),
                    modifiers(field.getModifiers() & Modifier.fieldModifiers()),
                    annotationNames(field)));
        }
        result.sort(Comparator.comparing(FieldInfo::name));
        return List.copyOf(result);
    }

    static List<ConstructorInfo> constructors(Class<?> type) {
        List<ConstructorInfo> result = new ArrayList<>();
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            if (constructor.isSynthetic()) {
                continue;
            }
            result.add(new ConstructorInfo(
                    modifiers(constructor.getModifiers() & Modifier.constructorModifiers()),
                    parameters(constructor, i -> ResolvableType.forConstructorParameter(constructor, i, type)),
                    annotationNames(constructor)));
        }
        result.sort(Comparator.comparing(c -> parameterTypes(c.parameters())));
        return List.copyOf(result);
    }

    // методы самого класса без унаследованных; синтетические (лямбды) и мосты пропускаются
    static List<MethodInfo> methods(Class<?> type) {
        List<MethodInfo> result = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            if (method.isSynthetic() || method.isBridge()) {
                continue;
            }
            result.add(new MethodInfo(
                    method.getName(),
                    modifiers(method.getModifiers() & Modifier.methodModifiers()),
                    ResolvableType.forMethodReturnType(method, type).toString(),
                    parameters(method, i -> ResolvableType.forMethodParameter(method, i, type)),
                    annotationNames(method)));
        }
        result.sort(Comparator.comparing(MethodInfo::name)
                .thenComparing(m -> parameterTypes(m.parameters())));
        return List.copyOf(result);
    }

    private static List<ParameterInfo> parameters(Executable executable, IntFunction<ResolvableType> typeOf) {
        Parameter[] parameters = executable.getParameters();
        List<ParameterInfo> result = new ArrayList<>(parameters.length);
        for (int i = 0; i < parameters.length; i++) {
            result.add(new ParameterInfo(typeOf.apply(i).toString(), annotationNames(parameters[i])));
        }
        return List.copyOf(result);
    }

    private static String parameterTypes(List<ParameterInfo> parameters) {
        StringBuilder text = new StringBuilder();
        for (ParameterInfo parameter : parameters) {
            text.append(parameter.type()).append(',');
        }
        return text.toString();
    }

    // у полей, методов и параметров аннотации записываются только именами
    static List<String> annotationNames(AnnotatedElement element) {
        Set<String> result = new TreeSet<>();
        for (Annotation annotation : element.getDeclaredAnnotations()) {
            if (!isIgnored(annotation.annotationType())) {
                result.add(annotation.annotationType().getName());
            }
        }
        return List.copyOf(result);
    }
}
