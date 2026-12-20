#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

if [[ -z "${TEAM_ID:-}" ]]; then
  echo "Apple Developer Team ID gerekli. Örnek:"
  echo "  TEAM_ID=ABCDE12345 ./build.sh"
  exit 1
fi

if ! command -v xcodegen >/dev/null 2>&1; then
  echo "XcodeGen kuruluyor..."
  brew install xcodegen
fi

python3 - "$TEAM_ID" <<'PY'
import sys
p = "project.yml"
s = open(p, encoding="utf-8").read().replace("TEAMID", sys.argv[1])
open(p, "w", encoding="utf-8").write(s)
PY

xcodegen generate
if [[ -z "${CI:-}" ]]; then
  open OzgurNet.xcodeproj
  echo "Xcode açıldı. Hedef: OzgurNet (bir iPhone/iSimülatör seçip Run)."
else
  echo "CI modu: Xcode açılmadı, proje oluşturuldu."
fi
echo "Not: Gerçek cihazda VPN yetkisi için Apple Developer hesabı ve Network Extension entitlement onayı gerekir."
