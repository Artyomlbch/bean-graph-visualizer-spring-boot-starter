#!/usr/bin/env bash
# Выгружает датасет одного проекта: клонирует репозиторий, запускает его тесты
# с выгрузчиком в classpath и складывает JSON по контекстам.
#
#   export-project.sh <name> <git-url> [commit] [java]
#
# java - версия JDK для проекта (17, 21, 25). Путь берется из переменной JDK_<версия>,
# например JDK_17=/opt/jdk17. Без нее используется текущая java.
# Проекты на Spring Boot 2 надежнее всего идут на 17, Boot 3 и 4 тоже требуют минимум 17
#
# Результат в $DATASET_DIR/<name>/:
#   contexts/*.json    по файлу на каждый поднятый контекст Spring
#   contexts/errors/   ошибки выгрузчика, если были
#   build.log          вывод сборки
#   run.json           как прошел запуск
#
# Переменные:
#   EXPORTER_JAR    jar выгрузчика (по умолчанию из ../build/libs)
#   WORK_DIR        куда клонировать проекты (./work)
#   DATASET_DIR     куда класть датасет (./dataset)
#   BUILD_TOOL      gradle или maven, если в проекте есть оба
#   EXPORT_TIMEOUT  ограничение на сборку в секундах (1800)
#   MAVEN_CMD, GRADLE_CMD  чем собирать вместо ./mvnw и ./gradlew проекта,
#                   если обертка сломана или слишком старая для нужной Java
#
# Тесты чужого проекта - это чужой код, поэтому запускать лучше в Docker (см. README.md)
set -euo pipefail

if [[ $# -lt 2 ]]; then
    echo "usage: $0 <name> <git-url> [commit] [java]" >&2
    exit 2
fi

NAME=$1
URL=$2
COMMIT=${3:-}
JAVA_VERSION=${4:-}
# прочерк вместо коммита, когда нужно указать только java
[[ "$COMMIT" == "-" ]] && COMMIT=

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
WORK_DIR=$(mkdir -p "${WORK_DIR:-./work}" && cd "${WORK_DIR:-./work}" && pwd)
DATASET_DIR=$(mkdir -p "${DATASET_DIR:-./dataset}" && cd "${DATASET_DIR:-./dataset}" && pwd)
EXPORT_TIMEOUT=${EXPORT_TIMEOUT:-1800}

if [[ -n "$JAVA_VERSION" ]]; then
    JDK_VAR="JDK_$JAVA_VERSION"
    if [[ -z "${!JDK_VAR:-}" ]]; then
        echo "$NAME: java $JAVA_VERSION requested, but $JDK_VAR is not set" >&2
        exit 2
    fi
    export JAVA_HOME="${!JDK_VAR}"
    export PATH="$JAVA_HOME/bin:$PATH"
fi

# timeout есть в Linux, но не в macOS
TIMEOUT=()
if command -v timeout > /dev/null; then
    TIMEOUT=(timeout "$EXPORT_TIMEOUT")
fi

if [[ -z "${EXPORTER_JAR:-}" ]]; then
    EXPORTER_JAR=$(ls "$SCRIPT_DIR"/../build/libs/bean-graph-dataset-exporter-*.jar 2>/dev/null | head -n 1 || true)
fi
if [[ -z "${EXPORTER_JAR:-}" || ! -f "$EXPORTER_JAR" ]]; then
    echo "exporter jar not found, build it with ./gradlew :dataset-exporter:jar or set EXPORTER_JAR" >&2
    exit 2
fi
EXPORTER_JAR=$(cd "$(dirname "$EXPORTER_JAR")" && pwd)/$(basename "$EXPORTER_JAR")

PROJECT_DIR="$WORK_DIR/$NAME"
OUT_DIR="$DATASET_DIR/$NAME"

if [[ ! -d "$PROJECT_DIR/.git" ]]; then
    git clone --quiet "$URL" "$PROJECT_DIR"
fi
if [[ -n "$COMMIT" ]]; then
    git -C "$PROJECT_DIR" checkout --quiet "$COMMIT"
fi
COMMIT_SHA=$(git -C "$PROJECT_DIR" rev-parse HEAD)

# старая выгрузка того же проекта удаляется целиком, иначе в датасете смешаются коммиты
rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR/contexts"

export BEAN_GRAPH_EXPORTER_JAR="$EXPORTER_JAR"
export BEAN_GRAPH_EXPORT_DIR="$OUT_DIR/contexts"
export BEAN_GRAPH_PROJECT_NAME="$NAME"
export BEAN_GRAPH_PROJECT_SOURCE="$URL"
export BEAN_GRAPH_PROJECT_COMMIT="$COMMIT_SHA"

TOOL=${BUILD_TOOL:-}
if [[ -z "$TOOL" ]]; then
    if [[ -f "$PROJECT_DIR/gradlew" ]]; then
        TOOL=gradle
    elif [[ -f "$PROJECT_DIR/pom.xml" ]]; then
        TOOL=maven
    elif [[ -f "$PROJECT_DIR/build.gradle" || -f "$PROJECT_DIR/build.gradle.kts" ]]; then
        TOOL=gradle
    else
        echo "$NAME: neither Gradle nor Maven build found" >&2
        exit 2
    fi
fi

cd "$PROJECT_DIR"
START=$(date +%s)
set +e
if [[ "$TOOL" == gradle ]]; then
    GRADLE=${GRADLE_CMD:-gradle}
    if [[ -z "${GRADLE_CMD:-}" && -f ./gradlew ]]; then
        chmod +x ./gradlew
        GRADLE=./gradlew
    fi
    # --continue: упавший модуль не мешает тестам остальных
    ${TIMEOUT[@]+"${TIMEOUT[@]}"} "$GRADLE" test --init-script "$SCRIPT_DIR/exporter.init.gradle" \
        --continue --no-daemon --console=plain > "$OUT_DIR/build.log" 2>&1
    EXIT_CODE=$?
else
    MVN=${MAVEN_CMD:-mvn}
    if [[ -z "${MAVEN_CMD:-}" && -f ./mvnw ]]; then
        chmod +x ./mvnw
        MVN=./mvnw
    fi
    # проверки стиля и покрытия к выгрузке отношения не имеют и только роняют сборку
    ${TIMEOUT[@]+"${TIMEOUT[@]}"} "$MVN" -B test -fae \
        -Dmaven.test.additionalClasspath="$EXPORTER_JAR" \
        -Dmaven.test.failure.ignore=true \
        -Dcheckstyle.skip=true -Dspring-javaformat.skip=true -Denforcer.skip=true \
        -Djacoco.skip=true -Dlicense.skip=true -Drat.skip=true -Dspotless.check.skip=true \
        > "$OUT_DIR/build.log" 2>&1
    EXIT_CODE=$?
fi
set -e
DURATION=$(( $(date +%s) - START ))

FILES=$(find "$OUT_DIR/contexts" -maxdepth 1 -name '*.json' | wc -l | tr -d ' ')
ERRORS=0
if [[ -d "$OUT_DIR/contexts/errors" ]]; then
    ERRORS=$(find "$OUT_DIR/contexts/errors" -type f | wc -l | tr -d ' ')
fi

cat > "$OUT_DIR/run.json" <<JSON
{
  "name": "$NAME",
  "source": "$URL",
  "commit": "$COMMIT_SHA",
  "buildTool": "$TOOL",
  "javaVersion": "$(java -version 2>&1 | grep -m 1 ' version ' | sed 's/"/\\"/g')",
  "exitCode": $EXIT_CODE,
  "durationSeconds": $DURATION,
  "contexts": $FILES,
  "errors": $ERRORS
}
JSON

echo "$NAME: $TOOL exit=$EXIT_CODE contexts=$FILES errors=$ERRORS ${DURATION}s"
