#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
javac -d "$OUT" app/src/main/java/com/mylibrary/tv/NameParser.java app/src/main/java/com/mylibrary/tv/TitleMatcher.java tests/NameParserTest.java
java -cp "$OUT" com.mylibrary.tv.NameParserTest
