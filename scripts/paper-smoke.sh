#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="${PAPER_SMOKE_DIR:-$ROOT/target/paper-smoke}"
PAPER_JAR="${PAPER_JAR:-$WORK/paper.jar}"
VERSION="$(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' "$ROOT/pom.xml" | head -n 1)"

mkdir -p "$WORK/server/plugins"
if [ ! -f "$PAPER_JAR" ]; then
  if [ -z "${PAPER_DOWNLOAD_URL:-}" ]; then
    echo "Set PAPER_DOWNLOAD_URL or place a Paper 26.3 server JAR at $PAPER_JAR." >&2
    echo "Paper's download endpoint changes between release trains; the URL is deliberately not hardcoded." >&2
    exit 1
  fi
  curl --fail --location --retry 3 "$PAPER_DOWNLOAD_URL" --output "$PAPER_JAR"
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
  printf 'zero-smoke\nstop\n' | timeout 300 java -Xms512M -Xmx1G -jar "$PAPER_JAR" --nogui
) 2>&1 | tee "$WORK/paper.log"

grep -q 'ZERO-SMOKE OK' "$WORK/paper.log"
echo "Paper smoke test passed"
