#!/usr/bin/env bash
set -euo pipefail

VERSION=1.23.8
MODE="${1:-gate}"
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
JAR="${DETEKT_JAR:-$ROOT/.detekt/detekt-cli-$VERSION.jar}"
INPUT="$ROOT/app/src/main/java/com/kitchino/app/dishbatch/data,$ROOT/app/src/main/java/com/kitchino/app/dishbatch/domain,$ROOT/app/src/main/java/com/kitchino/app/dishbatch/ui/DishBatchViewModel.kt,$ROOT/app/src/main/java/com/kitchino/app/experiment/DishBatchProcessing.kt"

if [ ! -f "$JAR" ]; then
  mkdir -p "$(dirname "$JAR")"
  curl -fL -o "$JAR" "https://github.com/detekt/detekt/releases/download/v$VERSION/detekt-cli-$VERSION-all.jar"
fi

run() {
  local config="$1"
  shift
  java -jar "$JAR" --input "$INPUT" --config "$ROOT/config/detekt/$config" "$@" --report "txt:$REPORT"
}

case "$MODE" in
  gate)
    REPORT="${2:-$ROOT/build/reports/detekt/gate.txt}"
    mkdir -p "$(dirname "$REPORT")"
    run dishbatch-gate.yml
    ;;
  full)
    REPORT="${2:-$ROOT/build/reports/detekt/full.txt}"
    mkdir -p "$(dirname "$REPORT")"
    run dishbatch-full.yml --build-upon-default-config
    ;;
  *)
    echo "usage: $0 [gate|full] [report.txt]" >&2
    exit 2
    ;;
esac
