from pathlib import Path
import json
from collections import Counter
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


def inspect_categorical(groups, field):
    counts = {
        name: categorical_counts(beans, field)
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


if __name__ == "__main__":
    paths = select_contexts(Path("dataset"))
    beans = load_beans(paths)
    groups = group_by_stereotype(beans)

    print(f"Selected contexts: {len(paths)}")
    print(f"Application beans: {len(beans)}")

    for name, group in groups.items():
        print(f"{name}: {len(group)}")

    for field in (
        "classKind",
        "origin",
        "scope",
        "proxy",
        "primary",
        "lazyInit"
    ):
        inspect_categorical(groups, field)    