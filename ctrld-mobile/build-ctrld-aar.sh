#!/usr/bin/env bash
# Builds Control D's open-source DNS proxy (ctrld, MIT) as an Android library (AAR)
# with gomobile, for every ABI an Android TV can have.
#
# Output: app/libs/ctrld.aar  (+ app/libs/ctrld.aar.sha256)
#
# Requirements: Go 1.23+, git, an Android SDK with NDK installed.
#   ANDROID_HOME      Android SDK folder               (e.g. ~/Android/Sdk)
#   ANDROID_NDK_HOME  NDK folder (optional; defaults to $ANDROID_HOME/ndk/$NDK_VERSION)
#
# Usage: ./ctrld-mobile/build-ctrld-aar.sh
set -euo pipefail

# ---- pinned versions (bump deliberately, one PR at a time) -----------------
CTRLD_REPO="https://github.com/Control-D-Inc/ctrld.git"
CTRLD_VERSION="v1.4.7"
CTRLD_COMMIT="3ca559e5a44b853b0e51fae5b7f3bcd6bd72b49b"
GOMOBILE_VERSION="v0.0.0-20250808145247-395d808d53cd"   # newest gomobile that targets Go 1.23, like ctrld
NDK_VERSION="28.2.13676358"
ANDROID_API=28                       # same as the app's minSdk (Android 9)
TARGETS="android/arm,android/arm64,android/386,android/amd64"
# -----------------------------------------------------------------------------

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="${WORK_DIR:-$ROOT/build/ctrld-mobile}"
OUT_DIR="$ROOT/app/libs"
OUT="$OUT_DIR/ctrld.aar"

: "${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK folder}"
export ANDROID_HOME
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/$NDK_VERSION}"
[ -d "$ANDROID_NDK_HOME" ] || { echo "NDK not found at $ANDROID_NDK_HOME (install ndk;$NDK_VERSION)"; exit 1; }

echo "==> ctrld $CTRLD_VERSION ($CTRLD_COMMIT)"
rm -rf "$WORK"
mkdir -p "$WORK"
git -c advice.detachedHead=false clone --quiet --depth 1 --branch "$CTRLD_VERSION" "$CTRLD_REPO" "$WORK/ctrld"
cd "$WORK/ctrld"
actual="$(git rev-parse HEAD)"
[ "$actual" = "$CTRLD_COMMIT" ] || { echo "Tag $CTRLD_VERSION points to $actual, expected $CTRLD_COMMIT"; exit 1; }

echo "==> applying patches"
for p in "$ROOT"/ctrld-mobile/patches/*.patch; do
  echo "    $(basename "$p")"
  git apply --whitespace=nowarn "$p"
done

echo "==> gomobile $GOMOBILE_VERSION"
export GOBIN="$WORK/bin"
export PATH="$GOBIN:$PATH"
export GOFLAGS="-mod=mod"
export GOTOOLCHAIN=local   # never let go.mod switch toolchains behind our back
go install "golang.org/x/mobile/cmd/gomobile@$GOMOBILE_VERSION"
go install "golang.org/x/mobile/cmd/gobind@$GOMOBILE_VERSION"
# gobind is installed above at the pinned version; `gomobile init` is only needed for
# OpenAL (audio) and would pull gobind@latest, so it is deliberately not run.
go get "golang.org/x/mobile@$GOMOBILE_VERSION"

echo "==> dependency changes vs ctrld $CTRLD_VERSION:"
git --no-pager diff --stat -- go.mod go.sum || true
git --no-pager diff -- go.mod || true

echo "==> gomobile bind ($TARGETS, API $ANDROID_API)"
gomobile bind \
  -target="$TARGETS" \
  -androidapi "$ANDROID_API" \
  -trimpath \
  -ldflags="-s -w -X github.com/Control-D-Inc/ctrld/cmd/cli.version=$CTRLD_VERSION -X github.com/Control-D-Inc/ctrld/cmd/cli.commit=${CTRLD_COMMIT:0:7}" \
  -o "$WORK/ctrld.aar" \
  ./cmd/ctrld_library

echo "==> collecting licences of every Go module linked into the library"
NOTICE="$ROOT/licenses/ctrld-third-party-licenses.txt"
mkdir -p "$ROOT/licenses"
{
  echo "Third-party licences for app/libs/ctrld.aar"
  echo "Built from ctrld $CTRLD_VERSION ($CTRLD_COMMIT) by ctrld-mobile/build-ctrld-aar.sh"
  echo "Generated file - do not edit by hand."
  for arch in arm arm64 386 amd64; do
    GOOS=android GOARCH=$arch CGO_ENABLED=1 go list -deps \
      -f '{{with .Module}}{{.Path}}@{{.Version}}|{{.Dir}}{{end}}' ./cmd/ctrld_library
  done | sort -u | while IFS='|' read -r mod dir; do
    [ -n "$mod" ] || continue
    lic="$(find "$dir" -maxdepth 1 -iname 'LICEN[CS]E*' -o -maxdepth 1 -iname 'COPYING*' | sort | head -1)"
    echo
    echo "================================================================================"
    echo "$mod"
    echo "================================================================================"
    if [ -n "$lic" ]; then cat "$lic"; else echo "(no licence file found in module root)"; fi
  done
} > "$NOTICE"
echo "    $(grep -c '^====' "$NOTICE" | awk '{print $1/2}') modules -> ${NOTICE#$ROOT/}"

mkdir -p "$OUT_DIR"
cp "$WORK/ctrld.aar" "$OUT"
( cd "$OUT_DIR" && sha256sum ctrld.aar > ctrld.aar.sha256 )
echo "$CTRLD_VERSION" > "$OUT_DIR/ctrld.version"

echo "==> done: $OUT ($(du -h "$OUT" | cut -f1))"
cat "$OUT_DIR/ctrld.aar.sha256"
