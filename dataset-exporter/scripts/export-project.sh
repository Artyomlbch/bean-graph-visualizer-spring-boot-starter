#!/usr/bin/env bash

set -euo pipefail

if [[ $# -lt 2 ]]; then
    echo "usage: $0 <name> <git-url> [commit] [java]" >&2
    exit 2
fi

NAME=$1
URL=$2
COMMIT=${3:-}
JAVA_VERSION=${4:-}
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

TIMEOUT=()
if command -v timeout > /dev/null; then
    TIMEOUT=(timeout "$EXPORT_TIMEOUT")
fi

# находим относительный путь, если он не заданг
if [[ -z "${EXPORTER_JAR:-}" ]]; then
    EXPORTER_JAR=$(ls "$SCRIPT_DIR"/../build/libs/bean-graph-dataset-exporter-*.jar 2>/dev/null | head -n 1 || true)
fi
# если jar нет
if [[ -z "${EXPORTER_JAR:-}" || ! -f "$EXPORTER_JAR" ]]; then
    echo "exporter jar not found, build it with ./gradlew :dataset-exporter:jar or set EXPORTER_JAR" >&2
    exit 2
fi
# превращаем в абсолютный путь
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

    ${TIMEOUT[@]+"${TIMEOUT[@]}"} "$GRADLE" test --init-script "$SCRIPT_DIR/exporter.init.gradle" \
        --continue --no-daemon --console=plain > "$OUT_DIR/build.log" 2>&1
    EXIT_CODE=$?
else
    MVN=${MAVEN_CMD:-mvn}
    if [[ -z "${MAVEN_CMD:-}" && -f ./mvnw ]]; then
        chmod +x ./mvnw
        MVN=./mvnw
    fi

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
