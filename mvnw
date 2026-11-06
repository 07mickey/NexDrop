#!/bin/sh
# ----------------------------------------------------------------------------
# Apache Maven Wrapper Startup Batch Script
# ----------------------------------------------------------------------------

set -e

[ -z "$MAVEN_WRAPPER_SKIP_BOOTSTRAP" ] || export MAVEN_WRAPPER_SKIP_BOOTSTRAP=false

WRAPPER_DIR=`dirname "$0"`/.mvn/wrapper
WRAPPER_PROPERTIES_FILE="$WRAPPER_DIR/maven-wrapper.properties"

if [ -f "$WRAPPER_PROPERTIES_FILE" ]; then
  DISTRIBUTION_URL=`grep 'distributionUrl=' "$WRAPPER_PROPERTIES_FILE" | cut -d'=' -f2-`
else
  DISTRIBUTION_URL="https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.zip"
fi

MAVEN_USER_HOME="${MAVEN_USER_HOME:-$HOME/.m2}"
MAVEN_HOME="$MAVEN_USER_HOME/wrapper/dists/`basename "$DISTRIBUTION_URL" .zip`"

if [ ! -d "$MAVEN_HOME" ]; then
  echo "Downloading Maven distribution from $DISTRIBUTION_URL ..."
  TMP_FILE="/tmp/mvn-wrapper-$$.zip"
  mkdir -p "$MAVEN_HOME"
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL "$DISTRIBUTION_URL" -o "$TMP_FILE"
  elif command -v wget >/dev/null 2>&1; then
    wget -qO "$TMP_FILE" "$DISTRIBUTION_URL"
  else
    echo "Error: Neither curl nor wget found to download Maven." >&2
    exit 1
  fi
  unzip -q -o "$TMP_FILE" -d "$MAVEN_HOME"
  rm -f "$TMP_FILE"
  MVN_DIR=`ls -d "$MAVEN_HOME"/apache-maven-* 2>/dev/null | head -n 1`
  if [ -n "$MVN_DIR" ]; then
    mv "$MVN_DIR"/* "$MAVEN_HOME"/ 2>/dev/null || true
  fi
fi

MAVEN_CMD="$MAVEN_HOME/bin/mvn"
if [ ! -x "$MAVEN_CMD" ]; then
  MVN_SUB=`find "$MAVEN_HOME" -name mvn -type f -perm +111 2>/dev/null | head -n 1`
  if [ -n "$MVN_SUB" ]; then
    MAVEN_CMD="$MVN_SUB"
  fi
fi

exec "$MAVEN_CMD" "$@"

