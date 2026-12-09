#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="${FOLIA_SMOKE_DIR:-$ROOT/target/folia-smoke}"
FOLIA_JAR="${FOLIA_JAR:-$WORK/folia.jar}"
VERSION="$(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' "$ROOT/pom.xml" | head -n 1)"

mkdir -p "$WORK/server/plugins"
if [ ! -f "$FOLIA_JAR" ]; then
  if [ -z "${FOLIA_DOWNLOAD_URL:-}" ]; then
    echo "Set FOLIA_DOWNLOAD_URL or place a Folia server JAR at $FOLIA_JAR." >&2
    echo "Folia's download endpoint changes between release trains; the URL is deliberately not hardcoded." >&2
    exit 1
  fi
  curl --fail --location --retry 3 "$FOLIA_DOWNLOAD_URL" --output "$FOLIA_JAR"
fi
cp "$ROOT/distributions/distribution-universal/target/UltiKits-Zero-${VERSION}.jar" "$WORK/server/plugins/"
cp "$ROOT/examples/zero-demo/target/zero-demo-${VERSION}.jar" "$WORK/server/plugins/"
printf 'eula=true\n' > "$WORK/server/eula.txt"
cat > "$WORK/server/server.properties" <<'PROPS'
online-mode=false
level-type=flat
spawn-protection=0
max-players=1
view-distance=4
PROPS

(
  cd "$WORK/server"
  printf 'zero-smoke\nstop\n' | timeout 300 java -Xms512M -Xmx1G -jar "$FOLIA_JAR" --nogui
) 2>&1 | tee "$WORK/folia.log"

grep -q 'ZERO-SMOKE OK' "$WORK/folia.log"
echo "Folia smoke test passed"
