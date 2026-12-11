from pathlib import Path
import json
from collections import Counter
from statistics import mean, median, pstdev, quantiles
from inspect_dataset import (
    inspect_context,
    is_real,
    stereotype,
    STEREOTYPES,
    print_table
)


def context_rank(path):
    stats = inspect_context(path)

    return (
        stats["real"],
        -stats["excluded"],
        stats["beans"]
    )


def select_contexts(root):
    selected = []

    for project in sorted(root.iterdir()):
        contexts_dir = project / "contexts"

        if not contexts_dir.is_dir():
            continue

        files = sorted(contexts_dir.glob("*.json"))

        if not files:
            continue

        best = max(files, key=context_rank)

        selected.append(best)

    return selected


def load_beans(paths):
    beans = []

    for path in paths:
        data = json.loads(path.read_text(encoding="utf-8"))

        for bean in data["beans"]:
            if is_real(bean):
                beans.append(bean)

    return beans


def group_by_stereotype(beans):
    groups = {
        name: []
        for name in (*STEREOTYPES, "UNLABELED")
    }

    for bean in beans:
        name = stereotype(bean)
        groups[name].append(bean)

    return groups


def categorical_counts(beans, field):
    return Counter(
        bean[field] if bean[field] is not None else "NULL"
        for bean in beans
    )


def multi_value_counts(beans, field):
    return Counter(
        value
        for bean in beans
        for value in set(bean[field])
    )


def inspect_categorical(groups, field, counter_fn=categorical_counts):
    counts = {
        name: counter_fn(beans, field)
        for name, beans in groups.items()
    }
    values = sorted({
        value
        for counter in counts.values()
        for value in counter
    })

    rows = [["value", *groups.keys(), "TOTAL"]]

    for value in values:
        row = [value]
        total = 0

        for name in groups:
            count = counts[name][value]
            row.append(count)
            total += count

        row.append(total)
        rows.append(row)

    print(f"\nFeature: {field}")
    print_table(rows)


def numeric_stats(values):
    if not values:
        return ["-"] * 8

    q1, _, q3 = quantiles(
        values,
        n=4,
        method="inclusive"
    ) if len(values) > 1 else (
        values[0],
        values[0],
        values[0]
    )

    return [
        len(values),
        min(values),
        round(q1, 2),
        round(mean(values), 2),
        round(median(values), 2),
        round(q3, 2),
        max(values),
        round(pstdev(values), 2)
    ]


def inspect_numeric(groups, name, extractor):
    rows = [[
        "stereotype",
        "count",
        "min",
        "q1",
        "mean",
        "median",
        "q3",
        "max",
        "std"
    ]]

    all_values = []

    for stereotype_name, beans in groups.items():
        values = []

        for bean in beans:
            value = extractor(bean)

            if value is not None:
                values.append(value)

        rows.append([
            stereotype_name,
            *numeric_stats(values)
        ])

        all_values.extend(values)

    rows.append([
        "TOTAL",
        *numeric_stats(all_values)
    ])

    print(f"\nFeature: {name}")
    print_table(rows)


def list_size(items):
    return len(items) if items is not None else None


def constructor_parameter_count(bean):
    constructors = bean["constructors"]

    if constructors is None:
        return None

    return sum(
        len(constructor["parameters"])
        for constructor in constructors
    )


def member_modifier_count(bean, field, modifier):
    members = bean[field]

    if members is None:
        return None

    return sum(
        modifier in member["modifiers"]
        for member in members
    )


if __name__ == "__main__":
    paths = select_contexts(Path("dataset"))
    beans = load_beans(paths)
    groups = group_by_stereotype(beans)

    print(f"Selected contexts: {len(paths)}")
    print(f"Application beans: {len(beans)}")

    for name, group in groups.items():
        print(f"{name}: {len(group)}")

    for field in (
        "superclasses",
        "interfaces",
        "fields",
        "constructors",
        "methods"
    ):
        inspect_numeric(
            groups,
            f"{field}_count",
            lambda bean: list_size(bean[field])
        )

    inspect_numeric(
                groups,
                "constructor_parameter_count",
                constructor_parameter_count
            )

    for modifier in (
        "public",
        "protected",
        "private",
        "final",
        "volatile",
        "transient"
    ):
        inspect_numeric(
            groups,
            f"{modifier}_field_count",
            lambda bean: member_modifier_count(
                bean, "fields", modifier
            )
        )


    for modifier in (
        "public",
        "protected",
        "private",
        "abstract",
        "static",
        "final",
        "synchronized",
        "native",
        "strictfp"
    ):
        inspect_numeric(
            groups,
            f"{modifier}_method_count",
            lambda bean: member_modifier_count(
                bean, "methods", modifier
            )
        )