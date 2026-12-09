import argparse
import json
from collections import Counter
from pathlib import Path


STEREOTYPES = ("CONTROLLER", "SERVICE", "REPOSITORY", "CONFIGURATION")


def is_application(bean):
    return (bean["className"] is not None
            and bean["inApplicationPackages"]
            and bean["role"] == "APPLICATION")


def is_real(bean):
    return is_application(bean) and not bean["testCode"] and bean["mock"] is None


def stereotype(bean):
    label = bean["label"]
    return label["stereotype"] if label and label["stereotype"] in STEREOTYPES else "UNLABELED"


def component_sizes(neighbors):
    unseen = set(neighbors)
    sizes = []
    while unseen:
        stack = [unseen.pop()]
        size = 0
        while stack:
            node = stack.pop()
            size += 1
            new = neighbors[node] & unseen
            unseen.difference_update(new)
            stack.extend(new)
        sizes.append(size)
    return sorted(sizes, reverse=True)


# один json
def inspect_context(path):
    data = json.loads(path.read_text(encoding="utf-8"))

    if data["formatVersion"] != 1:
        raise ValueError(f"Unsupported format version: {data['formatVersion']}")
    
    beans = data["beans"]
    by_id = {bean["id"]: bean for bean in beans}

    if len(by_id) != len(beans):
        raise ValueError("Duplicate bean IDs")
        
    app = {key: bean for key, bean in by_id.items() if is_application(bean)}
    real = {key: bean for key, bean in app.items() if is_real(bean)}

    neighbors = {key: set() for key in real}

    incoming = Counter()
    outgoing = Counter()

    edge_types = Counter()
    injection_types = Counter()
    pairs = Counter()

    invalid = 0
    boundary = 0
    app_edges = 0
    for edge in data["edges"]:
        source, target = edge["from"], edge["to"]

        if source not in by_id or target not in by_id:
            invalid += 1
            continue
        if (source in real) != (target in real):
            boundary += 1
        if source not in real or target not in real:
            continue

        app_edges += 1
        edge_types[edge["kind"]] += 1
        if edge["kind"] == "INJECTION":
            injection_types[edge["injectionType"] or "UNKNOWN"] += 1
            pairs[(stereotype(real[source]), stereotype(real[target]))] += 1
        outgoing[source] += 1
        incoming[target] += 1
        if source != target:
            neighbors[source].add(target)
            neighbors[target].add(source)

    sizes = component_sizes(neighbors)
    labels = Counter(stereotype(bean) for bean in real.values())
    return {
        "file": path.name,
        "beans": len(beans),
        "app": len(app),
        "real": len(real),
        "excluded": len(app) - len(real),
        "labels": labels,
        "edges": len(data["edges"]),
        "app_edges": app_edges,
        "boundary": boundary,
        "isolated": sum(not adj for adj in neighbors.values()),
        "components": len(sizes),
        "largest": sizes[0] if sizes else 0,
        "no_in": sum(not incoming[node] for node in real),
        "no_out": sum(not outgoing[node] for node in real),
        "invalid": invalid,
        "reflection": sum(bool(bean["reflectionError"]) for bean in beans),
        "real_reflection": sum(bool(bean["reflectionError"]) for bean in real.values()),
        "edge_types": edge_types,
        "injection_types": injection_types,
        "pairs": pairs,
        "identities": {(bean["id"], bean["className"]) for bean in real.values()},
    }


def print_table(rows):
    rows = [[str(value) for value in row] for row in rows]
    widths = [max(len(row[i]) for row in rows) for i in range(len(rows[0]))]
    for row in rows:
        print("  ".join(value.ljust(widths[i]) if i == 0 else value.rjust(widths[i])
                        for i, value in enumerate(row)))


def main():
    parser = argparse.ArgumentParser(description="Inspect bean graphs before ML preprocessing")
    parser.add_argument("dataset", nargs="?", type=Path, default=Path("dataset"))

    args = parser.parse_args()

    if not args.dataset.is_dir():
        parser.error(f"Dataset directory not found: {args.dataset}")

    projects = sorted(p for p in args.dataset.iterdir() if (p / "contexts").is_dir())

    columns = ("real", "excluded", "edges", "app_edges", "boundary", "isolated",
               "components", "largest", "no_in", "no_out")
    rows = [["project", "ctx", *columns, "repeat", "CONT", "SERV", "REPO", "CONF", "none"]]

    total = Counter()
    labels = Counter()
    edge_types = Counter()
    injection_types = Counter()
    pairs = Counter()
    all_contexts = Counter()
    selected = []

    for project in projects:
        contexts = []
        for path in sorted((project / "contexts").glob("*.json")):
            try:
                contexts.append(inspect_context(path))
            except (OSError, ValueError, KeyError, TypeError) as error:
                print(f"Invalid context {path}: {error}")
                all_contexts["unreadable"] += 1
        all_contexts["contexts"] += len(contexts)

        if not contexts:
            rows.append([project.name, 0] + ["-"] * (len(rows[0]) - 2))
            continue

        for context in contexts:
            for key in ("invalid", "reflection", "real_reflection"):
                all_contexts[key] += context[key]

        best = max(contexts, key=lambda c: (c["real"], -c["excluded"], c["beans"]))
        identities = Counter(identity for c in contexts for identity in c["identities"])
        repeated = sum(count > 1 for count in identities.values())

        all_contexts["unique_identities"] += len(identities)
        all_contexts["repeated_identities"] += repeated
        all_contexts["occurrences"] += sum(identities.values())

        rows.append([project.name, len(contexts), *[best[k] for k in columns], repeated,
                     *[best["labels"][s] for s in (*STEREOTYPES, "UNLABELED")]])
        
        selected.append((project.name, best["file"]))

        for key in (*columns, "beans", "app", "invalid", "reflection", "real_reflection"):
            total[key] += best[key]

        labels.update(best["labels"])
        edge_types.update(best["edge_types"])
        injection_types.update(best["injection_types"])
        pairs.update(best["pairs"])
        
    print_table(rows)
    print(f"\nProjects with readable contexts: {len(selected)}/{len(projects)}")
    print("\nSelected contexts (one per project):")
    for project, filename in selected:
        print(f"  {project}: {filename}")
    print("\nSelected context totals:")
    for key in ("beans", "app", "real", "excluded", "edges", "app_edges", "boundary",
                "isolated", "invalid", "reflection", "real_reflection"):
        print(f"  {key}: {total[key]}")
    print(f"  labeled: {sum(labels[s] for s in STEREOTYPES)}")
    for s in (*STEREOTYPES, "UNLABELED"):
        print(f"  {s}: {labels[s]}")
    print("\nEdge kinds (real application -> real application):")
    for kind, count in sorted(edge_types.items()):
        print(f"  {kind}: {count}")
    print("\nInjection types (real application -> real application):")
    for kind, count in sorted(injection_types.items()):
        print(f"  {kind}: {count}")
    print("\nDirected INJECTION label pairs (source -> dependency):")
    names = (*STEREOTYPES, "UNLABELED")
    print_table([["source / target", *names],
                 *[[source, *[pairs[(source, target)] for target in names]] for source in names]])
    print("\nAll readable contexts (identity = project directory + bean ID + class name):")
    for key in ("contexts", "unreadable", "unique_identities", "repeated_identities",
                "occurrences", "invalid", "reflection", "real_reflection"):
        print(f"  {key}: {all_contexts[key]}")
    print("\ncomponents and isolated: weak connectivity within real application nodes only")
    print("boundary: edges with exactly one real application endpoint (including excluded beans)")
    print("repeat: identities appearing in multiple contexts of the same project")
    print("largest: largest weakly connected component size")
    print("Counts are observations, not a deduplicated cross-project training dataset.")
    return 0 if selected and not all_contexts["unreadable"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
