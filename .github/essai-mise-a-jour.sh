#!/usr/bin/env bash
# Sur l'émulateur : ancienne version, puis nouvelle par-dessus, puis ouverture sans plantage.
set -euo pipefail
adb install -g ancienne.apk   # -g : autorisations accordées, sinon la demande de notification masque l'application
adb shell am start -W -n com.okapi.manager/.MainActivity
sleep 5
adb shell am force-stop com.okapi.manager
adb shell input keyevent 3
adb install -r -g OkapiManager.apk
adb logcat -c || true   # échoue parfois sur Android 8
adb shell am start -W -n com.okapi.manager/.MainActivity
sleep 8
if adb logcat -d | grep -A12 "FATAL EXCEPTION" | grep -q "com.okapi.manager"; then
  adb logcat -d | grep -A30 "FATAL EXCEPTION"; exit 1
fi
adb shell pidof com.okapi.manager
echo "Mise à jour par-dessus réussie."
