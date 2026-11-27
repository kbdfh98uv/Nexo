#!/bin/sh
set -eu
cd "$(dirname "$0")"
gradle :app:assembleDebug
printf '\nAPK: app/build/outputs/apk/debug/app-debug.apk\n'
