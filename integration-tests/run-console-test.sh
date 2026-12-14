#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cp -R "$root/backend/src" "$root/backend/pom.xml" "$work/"
cp "$root/integration-tests/ConsoleTransportTest.java" "$work/src/test/java/com/proxmox/manager/"
mvn -f "$work/pom.xml" -Dtest=ConsoleTransportTest test
