#!/usr/bin/env zsh
set -euo pipefail

JAVA_HOME="/Library/Java/JavaVirtualMachines/jdk-22.jdk/Contents/Home"
JAVAC="$JAVA_HOME/bin/javac"
JAVA="$JAVA_HOME/bin/java"

mkdir -p bin
echo "Compiling Java 22 sources..."
"$JAVAC" -d bin $(find src -name '*.java')

case "${1:-all}" in
  pipeline)
    "$JAVA" -cp bin com.socialmedia.Main
    ;;
  dashboard)
    "$JAVA" -cp bin com.socialmedia.DashboardServer
    ;;
  all)
    "$JAVA" -cp bin com.socialmedia.Main
    echo ""
    echo "Opening browser at http://localhost:8080 ..."
    open "http://localhost:8080" >/dev/null 2>&1 || true
    "$JAVA" -cp bin com.socialmedia.DashboardServer
    ;;
  *)
    echo "Usage: ./run.sh [pipeline|dashboard|all]"
    exit 1
    ;;
esac
