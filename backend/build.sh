#!/usr/bin/env bash
set -e

echo "[INFO] Compiling AI Answerer Platform (Java 21)..."
mkdir -p bin

JAVA_FILES=$(find src -name "*.java")
javac -encoding UTF-8 -d bin $JAVA_FILES
echo "[SUCCESS] Backend compiled successfully into bin/"
