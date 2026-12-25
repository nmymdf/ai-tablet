#!/bin/bash
# Runs the real app on an Android 5 x86 emulator, as close to the tablet as we can get.
set +x; mkdir -p shots; A="adb shell am start -n app.xiaobao/.MainActivity"
shot() { adb shell screencap -p /data/local/tmp/s.png; adb pull /data/local/tmp/s.png shots/$1.png >/dev/null; }
waitlog() { for i in $(seq $2); do timeout 8 adb logcat -d -s xiaobao:I | grep -v beat | grep -q "$1" && return 0; sleep 1; done; echo "MISSING: $1"; FAIL=1; }
python3 ci/mock.py > shots/mock.txt 2>&1 &
adb shell wm size 1280x800; adb shell wm density 213
adb root; sleep 3; adb wait-for-device
adb shell "mount -o bind /dev/null /sys/power/state; ls -la /sys/power/; stop; start"; sleep 8
for i in $(seq 40); do [ "$(adb shell service check package | tr -d '\r')" = "Service package: [android.content.pm.IPackageManager]" ] && [ -n "$(adb shell getprop init.svc.bootanim | grep stopped)" ] && break; sleep 2; done; sleep 8; adb shell input keyevent 82
python3 -c "
import wave;w=wave.open('app/src/main/res/raw/selftest.wav');d=w.readframes(w.getnframes());o=wave.open('name4.wav','wb');o.setparams(w.getparams());o.writeframes(bytes(32000*5)+d+bytes(32000*5));o.close()"
adb push name4.wav /data/local/tmp/name4.wav; adb shell chmod 644 /data/local/tmp/name4.wav
adb install -r out-test.apk; adb push app/src/main/res/raw/selftest.wav /data/local/tmp/name.wav; adb shell chmod 644 /data/local/tmp/name.wav
adb logcat -c; $A --es ws ws://10.0.2.2:8765; waitlog "認名字的程式準備好了" 60; sleep 3; shot 1-home
if [ -n "$FAIL" ]; then adb logcat -d | grep -E "AndroidRuntime|xiaobao|DEBUG|linker|dex2oat|art " | tail -80 | tee shots/crash.txt; echo "RESULT 1" > shots/result.txt; kill %1; exit 0; fi
$A --ez tls true; waitlog "TLS answer" 30
$A --es cmd test; waitlog "自我檢查" 60
$A --es page set; sleep 2; shot 2-settings; $A --es page tv; sleep 2; shot 3-tv; $A --es page home; sleep 1
$A --es wav /data/local/tmp/name.wav; waitlog "沒有金鑰" 30; sleep 2; shot 4-nokey
$A --es key TESTKEY12345678901234567890 --es page home; sleep 2
echo "--- screen off, then call the name"
$A --es wav /data/local/tmp/name4.wav; adb shell input keyevent 26; sleep 1
adb shell dumpsys power | grep -E 'mWakefulness=|Display Power' > shots/before.txt
for i in $(seq 25); do [ $(adb logcat -d -s xiaobao:I | grep -c "聽到「小寶小寶」") -ge 2 ] && break; sleep 1; done; sleep 0.4; adb shell dumpsys power | grep -E 'mWakefulness=|Display Power' > shots/after.txt; shot 5-wake
waitlog "連線成功" 25; sleep 4; shot 6-chat; sleep 3; shot 7-listen; waitlog "回去等名字" 40; sleep 2; shot 8-idle
$A --es page chat; $A --es cmd talk; sleep 6; $A --es cmd stop; waitlog "按了停止" 10
$A --es cmd mic; sleep 2; $A --es page home; sleep 2; shot 9-micoff; $A --es cmd mic
adb logcat -d -v time -s xiaobao:I AndroidRuntime:E > shots/log.txt; adb shell dumpsys meminfo app.xiaobao | grep -E 'TOTAL|Native Heap' > shots/mem.txt
cat shots/*.txt; grep -q "FATAL" shots/log.txt && FAIL=1
grep -q "state=ON" shots/after.txt || FAIL=1
echo "RESULT ${FAIL:-0}" | tee shots/result.txt
kill %1; exit 0
