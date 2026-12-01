#!/usr/bin/env python3
# Сводка по выгруженному датасету: сколько контекстов у проекта, какой из них самый полный,
# сколько в нем бинов приложения, меток каждого стереотипа и бинов без метки.
# Только стандартная библиотека Python.
#
#   python3 summarize.py [dataset-dir]

import json
import sys
from collections import Counter
from pathlib import Path

STEREOTYPES = ["CONTROLLER", "SERVICE", "REPOSITORY", "CONFIGURATION"]


def is_application_bean(bean):
    # та же формула, что в стартере и в BeanFeatures.isApplicationBean
    return bean["className"] is not None and bean["inApplicationPackages"] and bean["role"] == "APPLICATION"


def context_stats(path):
    data = json.loads(path.read_text(encoding="utf-8"))
    app = [b for b in data["beans"] if is_application_bean(b)]
    labels = Counter(b["label"]["stereotype"] for b in app if b["label"])
    return {
        "file": path.name,
        "beans": len(data["beans"]),
        "edges": len(data["edges"]),
        "app": len(app),
        "labels": labels,
        "unlabeled": sum(1 for b in app if not b["label"]),
        "springData": sum(1 for b in app if b["label"] and b["label"]["source"] == "SPRING_DATA"),
        "mocks": sum(1 for b in app if b["mock"]),
        "reflectionErrors": sum(1 for b in data["beans"] if b["reflectionError"]),
        "springBoot": data["project"]["springBootVersion"],
    }


def fullest(contexts):
    # больше бинов приложения, затем меньше заглушек
    return max(contexts, key=lambda c: (c["app"], -c["mocks"], c["beans"]))


def main():
    root = Path(sys.argv[1] if len(sys.argv) > 1 else "dataset")
    projects = sorted(p for p in root.iterdir() if (p / "contexts").is_dir())
    if not projects:
        print(f"no projects in {root}")
        return

    header = ["project", "boot", "ctx", "err", "app", *[s[:4] for s in STEREOTYPES], "none", "data", "mock"]
    print("\t".join(header))
    total = Counter()
    for project in projects:
        files = sorted((project / "contexts").glob("*.json"))
        errors_dir = project / "contexts" / "errors"
        errors = len(list(errors_dir.iterdir())) if errors_dir.is_dir() else 0
        if not files:
            print("\t".join([project.name, "-", "0", str(errors)]))
            continue
        best = fullest([context_stats(f) for f in files])
        row = [project.name, best["springBoot"] or "?", str(len(files)), str(errors), str(best["app"]),
               *[str(best["labels"][s]) for s in STEREOTYPES],
               str(best["unlabeled"]), str(best["springData"]), str(best["mocks"])]
        print("\t".join(row))
        total["app"] += best["app"]
        total["unlabeled"] += best["unlabeled"]
        for s in STEREOTYPES:
            total[s] += best["labels"][s]

    print()
    print("fullest contexts total:", f"app beans {total['app']},",
          ", ".join(f"{s.lower()} {total[s]}" for s in STEREOTYPES) + f", unlabeled {total['unlabeled']}")


if __name__ == "__main__":
    main()
