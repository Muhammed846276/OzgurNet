#!/usr/bin/env bash
cd "$(dirname "$0")"
if command -v python3 >/dev/null 2>&1; then
  python3 OzgurNet.py
else
  echo "Python 3 bulunamadı. https://www.python.org adresinden kurun."
  read -r -p "Kapatmak için Enter'a basın..."
fi
