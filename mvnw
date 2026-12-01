#!/bin/sh
# ----------------------------------------------------------------------------
# Maven Start Up Shell script for Unix
# ----------------------------------------------------------------------------

BASE_DIR=$(dirname "$0")
DIST_DIR="$HOME/.m2/wrapper/dists/apache-maven-3.9.9"
MVN_BIN="$DIST_DIR/bin/mvn"

if [ -f "$MVN_BIN" ]; then
    exec "$MVN_BIN" "$@"
fi

mkdir -p "$HOME/.m2/wrapper/dists"
echo "Downloading Apache Maven 3.9.9..."
curl -fsSL -o /tmp/apache-maven-3.9.9-bin.zip "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.zip"
unzip -q /tmp/apache-maven-3.9.9-bin.zip -d "$HOME/.m2/wrapper/dists"
rm -f /tmp/apache-maven-3.9.9-bin.zip
chmod +x "$MVN_BIN"

exec "$MVN_BIN" "$@"
