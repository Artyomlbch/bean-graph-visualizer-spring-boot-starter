#!/usr/bin/env bash
# Выгружает все проекты из списка (по умолчанию projects.txt рядом со скриптом).
# Строка списка: <name> <git-url> [commit] [java], строки с # пропускаются.
# Если нужна только java, вместо коммита ставится прочерк.
# Ошибка одного проекта не останавливает остальные
set -uo pipefail

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
LIST=${1:-$SCRIPT_DIR/projects.txt}

while read -r name url commit java; do
    [[ -z "${name:-}" || "$name" == \#* ]] && continue
    "$SCRIPT_DIR/export-project.sh" "$name" "$url" "${commit:--}" ${java:-} < /dev/null \
        || echo "$name: export failed" >&2
done < "$LIST"
