#!/usr/bin/env bash
# Resolve a JDK 25 installation and export JAVA_HOME/PATH for scripts that build or run the backend.
# Usage: source scripts/java-env.sh

_java_major() {
  local java_bin="$1"
  "$java_bin" -version 2>&1 | awk -F'[" .]' '/version/ { print $3; exit }'
}

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  _current_major="$(_java_major "$JAVA_HOME/bin/java" || true)"
  if [ "${_current_major:-0}" -ge 25 ] 2>/dev/null; then
    export PATH="$JAVA_HOME/bin:$PATH"
    return 0 2>/dev/null || exit 0
  fi
fi

if [ "$(uname -s)" = "Darwin" ] && [ -x /usr/libexec/java_home ]; then
  _detected="$(/usr/libexec/java_home -v 25 2>/dev/null || true)"
  if [ -n "$_detected" ] && [ -x "$_detected/bin/java" ]; then
    export JAVA_HOME="$_detected"
    export PATH="$JAVA_HOME/bin:$PATH"
    return 0 2>/dev/null || exit 0
  fi
fi

echo "Java 25 is required for the backend. Set JAVA_HOME to a JDK 25 installation and retry." >&2
echo "Detected: $(command -v java || echo 'no java on PATH') $(java -version 2>&1 | head -1)" >&2
return 1 2>/dev/null || exit 1
