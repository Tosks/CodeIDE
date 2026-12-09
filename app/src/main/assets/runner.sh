#!/data/data/com.termux/files/usr/bin/bash
set -u

SESSION_DIR="$1"
SOURCE_FILE="$2"
LANGUAGE="$3"
SESSION_ID="${SESSION_DIR##*/}"
BIN_DIR="$HOME/.codeide"
BINARY="$BIN_DIR/$SESSION_ID"
MANIFEST="$SESSION_DIR/manifest.tsv"
STATUS="$SESSION_DIR/status.properties"
COMPILE_LOG="$SESSION_DIR/compile.log"
RESULTS="$SESSION_DIR/results.tsv"
OUTPUT_DIR="$SESSION_DIR/outputs"
mkdir -p "$BIN_DIR" "$OUTPUT_DIR"
: > "$RESULTS"

write_status() {
  local tmp="$STATUS.tmp"
  printf 'state=%s\nmessage=%s\n' "$1" "$2" > "$tmp"
  mv "$tmp" "$STATUS"
}

now_ms() {
  date +%s%3N
}

write_status "COMPILING" "正在编译 C/C++ 源码"
START_COMPILE="$(now_ms)"
if [ "$LANGUAGE" = "c" ]; then
  timeout -s KILL 20s clang "$SOURCE_FILE" -std=c11 -O2 -Wall -Wextra -fdiagnostics-color=never -o "$BINARY" > "$COMPILE_LOG" 2>&1
else
  timeout -s KILL 20s clang++ "$SOURCE_FILE" -std=c++11 -O2 -Wall -Wextra -fdiagnostics-color=never -o "$BINARY" > "$COMPILE_LOG" 2>&1
fi
COMPILE_RC=$?
END_COMPILE="$(now_ms)"
COMPILE_MS=$((END_COMPILE - START_COMPILE))

if [ "$COMPILE_RC" -ne 0 ]; then
  if [ "$COMPILE_RC" -eq 124 ] || [ "$COMPILE_RC" -eq 137 ]; then
    write_status "COMPILE_ERROR" "编译超时（20 秒）"
  else
    write_status "COMPILE_ERROR" "编译失败，退出码 $COMPILE_RC"
  fi
  printf '\n[Code IDE] 编译退出码：%s，耗时：%s ms\n' "$COMPILE_RC" "$COMPILE_MS" >> "$COMPILE_LOG"
  exit "$COMPILE_RC"
fi

printf '\n[Code IDE] 编译成功，耗时：%s ms\n' "$COMPILE_MS" >> "$COMPILE_LOG"
while IFS=$'\t' read -r SAMPLE_ID SAMPLE_NAME; do
  [ -n "${SAMPLE_ID:-}" ] || continue
  INPUT="$SESSION_DIR/inputs/$SAMPLE_ID.in"
  STDOUT="$OUTPUT_DIR/$SAMPLE_ID.out"
  STDERR="$OUTPUT_DIR/$SAMPLE_ID.err"
  write_status "RUNNING" "正在运行：$SAMPLE_NAME"
  START_RUN="$(now_ms)"
  timeout -s KILL 2s "$BINARY" < "$INPUT" > "$STDOUT" 2> "$STDERR"
  RUN_RC=$?
  END_RUN="$(now_ms)"
  RUN_MS=$((END_RUN - START_RUN))
  RUN_STATE="SUCCESS"
  if [ "$RUN_RC" -eq 124 ] || [ "$RUN_RC" -eq 137 ]; then
    RUN_STATE="TIMEOUT"
  elif [ "$RUN_RC" -ne 0 ]; then
    RUN_STATE="FAILED"
  fi
  printf '%s\t%s\t%s\t%s\t%s\n' "$SAMPLE_ID" "$SAMPLE_NAME" "$RUN_RC" "$RUN_MS" "$RUN_STATE" >> "$RESULTS"
done < "$MANIFEST"

write_status "DONE" "全部样例运行完成"
rm -f "$BINARY"

