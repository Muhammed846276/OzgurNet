#!/usr/bin/env bash
cd "$(dirname "$0")"
python3 ozgurnet_gui.py || python3 ozgurnet.py
