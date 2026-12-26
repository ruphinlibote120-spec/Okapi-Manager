#!/usr/bin/env bash
# Sur l'émulateur : ancienne version, puis nouvelle par-dessus, puis ouverture sans plantage.
set -euo pipefail
adb install ancienne.apk
adb shell am start -W -n com.okapi.manager/.MainActivity
sleep 5
adb shell am force-stop com.okapi.manager
adb install -r OkapiManager.apk
adb logcat -c
adb shell am start -W -n com.okapi.manager/.MainActivity
sleep 8
if adb logcat -d | grep -A12 "FATAL EXCEPTION" | grep -q "com.okapi.manager"; then
  adb logcat -d | grep -A30 "FATAL EXCEPTION"; exit 1
fi
adb shell pidof com.okapi.manager
echo "Mise à jour par-dessus réussie."
