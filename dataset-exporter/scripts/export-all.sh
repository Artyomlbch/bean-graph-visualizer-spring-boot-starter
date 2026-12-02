#!/usr/bin/env bash

set -uo pipefail

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
LIST=${1:-$SCRIPT_DIR/projects.txt}

while read -r name url commit java; do
    [[ -z "${name:-}" || "$name" == \#* ]] && continue
    "$SCRIPT_DIR/export-project.sh" "$name" "$url" "${commit:--}" ${java:-} < /dev/null \
        || echo "$name: export failed" >&2
done < "$LIST"
