#!/usr/bin/env bash
set -e

if [ ! -f "bin/com/rag/Main.class" ]; then
    echo "[INFO] Binaries not found. Building first..."
    ./build.sh
fi

echo "[INFO] Launching AI Answerer Platform Backend..."
java -cp bin com.rag.Main
