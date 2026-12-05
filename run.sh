#!/usr/bin/env bash
set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

JAVAC_BIN=""
JAVA_BIN=""

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    JAVAC_BIN="$JAVA_HOME/bin/javac"
    JAVA_BIN="$JAVA_HOME/bin/java"
elif command -v javac >/dev/null 2>&1 && command -v java >/dev/null 2>&1; then
    JAVAC_BIN="$(command -v javac)"
    JAVA_BIN="$(command -v java)"
elif [ -d "$HOME/.jdks" ]; then
    for dir in "$HOME/.jdks"/*; do
        if [ -x "$dir/bin/javac" ] && [ -x "$dir/bin/java" ]; then
            JAVAC_BIN="$dir/bin/javac"
            JAVA_BIN="$dir/bin/java"
            break
        fi
    done
fi

if [ -z "$JAVAC_BIN" ] || [ -z "$JAVA_BIN" ]; then
    echo "[ERROR] JDK 17 or newer was not found. Install JDK 17+ or set JAVA_HOME." >&2
    exit 1
fi

CP_SEP=":"
case "$(uname -s)" in
    MINGW*|MSYS*|CYGWIN*) CP_SEP=";" ;;
esac

mkdir -p out/prod
"$JAVAC_BIN" -encoding UTF-8 -cp "lib/gson.jar" -d "out/prod" \
    src/model/*.java src/analytics/*.java src/storage/*.java src/Main.java

exec "$JAVA_BIN" -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 \
    -cp "out/prod${CP_SEP}lib/gson.jar" Main "$@"
