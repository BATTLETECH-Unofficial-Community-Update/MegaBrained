#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CONVERTER_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"

if [[ -f "${CONVERTER_ROOT}/build/libs/hbs2mekhq.jar" ]]; then
    JAR_PATH="${CONVERTER_ROOT}/build/libs/hbs2mekhq.jar"
elif [[ -f "${CONVERTER_ROOT}/hbs2mekhq.jar" ]]; then
    JAR_PATH="${CONVERTER_ROOT}/hbs2mekhq.jar"
else
    echo "Could not find hbs2mekhq.jar. Build it first with: ./gradlew jar" >&2
    exit 1
fi

MEKHQ_DIR="${MEKHQ_HOME:-}"
if [[ -z "${MEKHQ_DIR}" && -f "${CONVERTER_ROOT}/MekHQ.jar" ]]; then
    MEKHQ_DIR="${CONVERTER_ROOT}"
elif [[ -z "${MEKHQ_DIR}" && -f "${CONVERTER_ROOT}/../MekHQ.jar" ]]; then
    MEKHQ_DIR="$(cd "${CONVERTER_ROOT}/.." && pwd)"
fi

if [[ -z "${MEKHQ_DIR}" || ! -f "${MEKHQ_DIR}/MekHQ.jar" ]]; then
    echo "Could not find MekHQ.jar. Set MEKHQ_HOME to your MekHQ installation directory and try again." >&2
    exit 1
fi

CP="${JAR_PATH}:${MEKHQ_DIR}/MekHQ.jar"

exec java -Xmx2g \
    --add-opens java.base/java.util=ALL-UNNAMED \
    --add-opens java.base/java.util.concurrent=ALL-UNNAMED \
    -XX:-UseBASE64Intrinsics \
    -cp "${CP}" \
    io.github.megabrained.converter.HbsToMekHqCli "$@"
