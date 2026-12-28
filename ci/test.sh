#!/bin/bash
# Runs the real app on an Android 5 x86 emulator, as close to the tablet as we can get.
set +x; mkdir -p shots; A="adb shell am start -n app.xiaobao/.MainActivity"
shot() { adb shell screencap -p /data/local/tmp/s.png; adb pull /data/local/tmp/s.png shots/$1.png >/dev/null; }
waitlog() { for i in $(seq $2); do timeout 8 adb logcat -d -s xiaobao:I | grep -v beat | LC_ALL=C grep -aq "$1" && return 0; sleep 1; done; echo "MISSING: $1"; FAIL=1; }
python3 ci/mock.py > shots/mock.txt 2>&1 &
python3 ci/faketv.py > shots/tv.txt 2>&1 &
python3 ci/fakeyt.py > shots/yt.txt 2>&1 &
adb shell wm size 1280x800; adb shell wm density 213
adb root; sleep 3; adb wait-for-device
adb shell "mount -o bind /dev/null /sys/power/state; ls -la /sys/power/; stop; start"; sleep 8
for i in $(seq 40); do [ "$(adb shell service check package | tr -d '\r')" = "Service package: [android.content.pm.IPackageManager]" ] && [ -n "$(adb shell getprop init.svc.bootanim | grep stopped)" ] && break; sleep 2; done; sleep 8; adb shell input keyevent 82
python3 -c "
import wave;w=wave.open('app/src/main/res/raw/selftest.wav');d=w.readframes(w.getnframes());o=wave.open('name4.wav','wb');o.setparams(w.getparams());o.writeframes(bytes(32000*5)+d+bytes(32000*5));o.close()"
adb push name4.wav /data/local/tmp/name4.wav; adb shell chmod 644 /data/local/tmp/name4.wav
adb install -r out-test.apk; adb push app/src/main/res/raw/selftest.wav /data/local/tmp/name.wav; adb shell chmod 644 /data/local/tmp/name.wav
adb shell dumpsys battery set level 50; adb logcat -c; $A --es ws ws://10.0.2.2:8765; waitlog "認名字的程式準備好了" 120; sleep 3; shot 1-home; adb logcat -d -s xiaobao:I | grep -a "找最快"
if [ -n "$FAIL" ]; then adb logcat -d | grep -E "AndroidRuntime|xiaobao|DEBUG|linker|dex2oat|art " | tail -80 | tee shots/crash.txt; echo "RESULT 1" > shots/result.txt; kill %1; exit 0; fi
$A --ez tls true; waitlog "TLS answer" 30
$A --es cmd test; waitlog "自我檢查" 60
$A --es page set; sleep 2; shot 2-settings; adb shell input swipe 640 600 640 230 1500; sleep 2; shot 2-settings-b; $A --es page home; sleep 1
$A --es wav /data/local/tmp/name.wav; waitlog "沒有金鑰" 30; sleep 2; shot 4-nokey
$A --es key TESTKEY12345678901234567890 --es page home; sleep 2
echo "--- screen off, then call the name"
$A --es wav /data/local/tmp/name4.wav; adb shell input keyevent 26; sleep 1
adb shell dumpsys power | grep -E 'mWakefulness=|Display Power' > shots/before.txt
for i in $(seq 25); do [ $(adb logcat -d -s xiaobao:I | grep -c "聽到「小寶小寶」") -ge 2 ] && break; sleep 1; done; sleep 0.4; adb shell dumpsys power | grep -E 'mWakefulness=|Display Power' > shots/after.txt; shot 5-wake
waitlog "連線成功" 25; sleep 4; shot 6-chat; sleep 3; shot 7-listen; waitlog "回去等名字" 40; sleep 2; shot 8-idle
waitlog "新聲音準備好了" 30
sleep 3; $A --es page voice; sleep 2; adb shell input tap 1040 370; sleep 4; shot 16-voice; grep -q "Sulafat" shots/mock.txt || { echo "MISSING voice choice"; FAIL=1; }
echo "--- the TV: find, pair, buttons, tools"
tool() { $A --es tool "$1" --es args "'$2'"; waitlog "TOOL $1 → .*$3" ${4:-40}; }
$A --es page tv; sleep 2; shot 10-find; sleep 10; shot 11-found; $A --ez pick true; sleep 4; shot 12-code
$A --es code 000000; sleep 2; shot 13-wrong
$A --es code $(cat tvcode.txt); waitlog "電視配對成功" 15; sleep 3; shot 14-remote
adb shell input tap 1120 350; adb shell input tap 632 203; sleep 1; adb shell input swipe 1120 350 1120 350 1800; sleep 1; adb shell input tap 876 497; sleep 1
adb shell input tap 1120 497; sleep 2; shot 15-arrows; adb shell input tap 876 424; sleep 1; $A --es page home; sleep 1
tool tv_volume '{"action":"set","value":50}' '音量現在是 50'
tool tv_volume '{"action":"set","value":10}' '音量現在是 10'
tool tv_off '{}' '電視關了'; T0=$(grep -cE "^(KEY|LINK)" shots/tv.txt)
tool tv_open_app '{"app":"netflix"}' '請先用遙控器開電視'; tool tv_key '{"key":"home"}' '請先用遙控器開電視'; tool tv_volume '{"action":"up","value":2}' '請先用遙控器開電視'; tool tv_timer '{"action":"on","minutes":5,"at":""}' '不能開電視'
sleep 9; [ $(grep -cE "^(KEY|LINK)" shots/tv.txt) = $T0 ] || { echo "MISSING never wakes the TV"; FAIL=1; }; touch tvon; sleep 1
tool tv_key '{"key":"right","times":3}' '好了'; sleep 4; tool tv_open_app '{"app":"netflix"}' '已經叫'
tool tv_open_app '{"app":"disney"}' '已經叫'; sleep 1; grep -q "www.disneyplus.com" shots/tv.txt || { echo "MISSING disney"; FAIL=1; }
M1=$(grep -c KEYCODE_DPAD_UP shots/tv.txt); $A --es tool tv_key --es args "'{\"key\":\"up\",\"times\":3}'"; $A --es tool tv_key --es args "'{\"times\":3,\"key\":\"up\"}'"; waitlog "tv_key 剛做過，不重複" 15; sleep 2; [ $(( $(grep -c KEYCODE_DPAD_UP shots/tv.txt) - M1 )) = 3 ] || { echo "MISSING once only"; FAIL=1; }
tool tv_play_show '{"title":"魷魚遊戲","app":"any"}' '《魷魚遊戲》'; grep -q "netflix.com/title/81040344?source=30" shots/tv.txt || { echo "MISSING netflix title"; FAIL=1; }
tool tv_play_show '{"title":"Severance","app":"appletv"}' 'Apple TV 打開'
tool tv_status '{}' '音量'; tool tv_timer '{"action":"off","minutes":0.1,"at":""}' '會關電視'; waitlog "電視定時到了：電視關了" 30; touch tvon; sleep 1; tool tv_timer '{"action":"off","at":"23:30"}' '23:30 會關電視'
$A --es page set; sleep 1; adb shell input swipe 640 600 640 400 800; sleep 1; shot 34-timer; tool tv_timer '{"action":"cancel"}' '取消了'
tool screen '{"state":"on"}' '螢幕開了'
echo "--- films by actor, old films, taste"
tool tv_find_films '{"titles":"阿甘正傳|Forrest Gump|1994；搶救雷恩大兵|Saving Private Ryan|1998；浩劫重生|Cast Away|2000；綠色奇蹟|The Green Mile|1999；航站情緣|The Terminal|2004；達文西密碼|The Da Vinci Code|2006；怒海劫|Captain Phillips|2013；間諜橋|Bridge of Spies|2015；手足情深|A Man Called Otto|2022","app":"any"}' '阿甘正傳.*元'
adb logcat -d -s xiaobao:I | grep -a "TOOL tv_find" > shots/films.txt; tool tv_play_number '{"number":1}' '好了'; $A --es page chat; sleep 1; shot 35-films
tool tv_find_films '{"titles":"羅馬假期|Roman Holiday|1953；北非諜影|Casablanca|1943；摩登時代|Modern Times|1936","app":"appletv"}' '羅馬假期'; tool tv_play_number '{"number":9}' '清單只有'
tool tv_youtube_search '{"query":"摩登時代 Modern Times 卓別林 Chaplin","length":"long"}' '影片代號'; adb logcat -d -s xiaobao:I | grep -a "TOOL tv_youtube_search" >> shots/films.txt; $A --es page chat; sleep 1; shot 36-old
N1=$(grep -c "KEYCODE_DPAD_LEFT" shots/tv.txt); tool remember_profiles '{"list":"1 我；2 媽媽；3 Jay"}' '記住了'; tool tv_netflix_profile '{"number":3}' '好了'; sleep 1; tail -9 shots/tv.txt | cut -c1-40; [ $(( $(grep -c "KEYCODE_DPAD_LEFT" shots/tv.txt) - N1 )) = 6 ] || { echo "MISSING profile"; FAIL=1; }
tool tv_open_app '{"app":"youtube"}' '已經叫'; tool tv_pick_on_screen '{"number":7}' '好了'; sleep 4; grep -a "^KEY" shots/tv.txt | tail -4 | awk '{print $2}' | tr '\n' ' ' | tee shots/pick.txt; grep -q "KEYCODE_DPAD_DOWN KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_CENTER" shots/pick.txt || { echo "MISSING pick"; FAIL=1; }
tool tv_key '{"key":"back"}' '好了'; tool tv_pick_on_screen '{"number":0,"row":1,"place":2}' '好了'; sleep 4; grep -a "^KEY" shots/tv.txt | tail -5 | awk '{print $2}' | tr '\n' ' ' | tee shots/pick2.txt; grep -q "DPAD_LEFT KEYCODE_DPAD_LEFT KEYCODE_DPAD_UP KEYCODE_DPAD_RIGHT KEYCODE_DPAD_CENTER" shots/pick2.txt || { echo "MISSING pick 2"; FAIL=1; }
tool remember_taste '{"text":"不看恐怖片","action":"add"}' '記住了'; $A --es page set; sleep 1; adb shell input swipe 640 600 640 200 800; sleep 1; shot 37-taste; $A --es page home
tool tv_youtube_search '{"query":"鄧麗君 月亮代表我的心"}' '影片代號'
tool tv_youtube_play '{"video_id":"dQw4w9WgXcQ"}' '播放'
echo "--- live information from the real sites"
tool get_weather '{"place":"新店","latitude":24.97,"longitude":121.54}' '濕度'
for t in top us world sports; do tool get_news "{\"topic\":\"$t\"}" '標題'; adb logcat -d -s xiaobao:I | grep "TOOL get_news" | tail -1 >> shots/news.txt; done
tool get_news '{"topic":"top","query":"Japan earthquake"}' '標題'; tool search_web '{"query":"今天 汽油 價格"}' '摘要.*油價'
tool get_price '{"symbol":"GOLD_TW"}' '銀樓'; tool get_price '{"symbol":"TWD=X"}' '價格'; tool get_price '{"symbol":"BTC-USD"}' '價格'
F0=$FAIL; tool get_price '{"symbol":"2330.TW"}' '' ; tool read_page '{"url":"https://zh.wikipedia.org/wiki/%E9%84%A7%E9%BA%97%E5%90%9B"}' '內容'; FAIL=$F0
tool read_page '{"url":"http://192.168.1.1/"}' '不能開'
echo "--- louder and softer, understood by the tablet itself"
for w in loud soft; do adb push ci/$w.wav /data/local/tmp/$w.wav; adb shell chmod 644 /data/local/tmp/$w.wav; done
rm -f long twice spanish voice english half screenoff; touch hold; $A --es wav /data/local/tmp/loud.wav --es cmd talk; waitlog "平板自己聽懂：大聲" 15; sleep 1
$A --es wav /data/local/tmp/soft.wav; waitlog "平板自己聽懂：小聲" 12; shot 17-soft; waitlog "回去等名字" 30; rm hold
echo "--- YouTube: link with the TV code, skip the advertisement when it may be skipped"
$A --es cmd stop; sleep 2; $A --es page yt --es yt http://10.0.2.2:8770; sleep 1; $A --es digits 111111; sleep 1; shot 30-digits; $A --es digits 111111; waitlog "代碼不對" 15; shot 31-wrong
$A --es digits 123456789012; waitlog "YouTube 連接成功" 15; waitlog "略過廣告" 30; sleep 1; tool tv_seek '{"seconds":60,"from":"now"}' "好了"; grep -a "seekTo" shots/yt.txt | grep -qE "1[2-4][0-9]" || { echo "MISSING seek"; FAIL=1; }; tool tv_status '{}' "播到"; shot 32-linked; grep -q "COMMAND \['skipAd'\]" shots/yt.txt || { echo "MISSING skip"; FAIL=1; }
echo "--- the same answer twice, the wrong language"
$A --es page home; touch twice; $A --es cmd talk; waitlog "同一個答案又來一次" 30; sleep 3; shot 33-once; rm twice; $A --es cmd stop; sleep 2
touch spanish; $A --es cmd talk; waitlog "說錯語言了" 30; sleep 3; rm spanish; grep -q "SAY （剛才說錯語言了" shots/mock.txt || { echo "MISSING again"; FAIL=1; }; $A --es cmd stop; sleep 2
echo "--- a long English answer is spoken to the end; a broken one is completed"
touch english; D0=$(adb logcat -d -s xiaobao:I | grep -ac REDRAW); $A --es cmd talk; waitlog "說完：6[0-9] 字，聲音 20" 50; rm english; sleep 3; shot 46-long; sleep 9; D=$(( $(adb logcat -d -s xiaobao:I | grep -ac REDRAW) - D0 )); echo "REDRAWN $D"; [ $D -le 8 ] || { echo "MISSING calm screen"; FAIL=1; }; $A --es cmd stop; sleep 2
touch screenoff; $A --es cmd talk; waitlog "螢幕關閉" 30; rm screenoff; sleep 18; [ $(adb logcat -d -s xiaobao:I | grep -a "關螢幕不是聊完了" -A40 | grep -acE "聊完了$|回去等名字") = 0 ] || { echo "MISSING stays after screen off"; FAIL=1; }; waitlog "回去等名字" 60; $A --es cmd stop; sleep 1; $A --es tool screen --es args "'{\"state\":\"on\"}'"; sleep 2
touch half; $A --es cmd talk; waitlog "中間斷了" 30; sleep 3; rm half; grep -a "SAY （你的聲音中途斷了" shots/mock.txt || { echo "MISSING rest"; FAIL=1; }; $A --es cmd stop; sleep 2
echo "--- a person who talks for 35 seconds is listened to until the end"
python3 -c "
import wave;w=wave.open('ci/talk1.wav');P=w.getparams();d=w.readframes(w.getnframes());o=wave.open('talk.wav','wb');o.setparams(P);o.writeframes(bytes(96000)+(d+bytes(16000))*8);o.close()"
adb push talk.wav /data/local/tmp/talk.wav; adb shell chmod 644 /data/local/tmp/talk.wav; touch hold; N=$(adb logcat -d -s xiaobao:I | grep -ac "回去等名字"); $A --es cmd talk --es wav /data/local/tmp/talk.wav; sleep 33
[ $(adb logcat -d -s xiaobao:I | grep -ac "回去等名字") = $N ] || { echo "MISSING patience"; FAIL=1; }; $A --es cmd stop; sleep 2; rm hold
echo "--- charging reminders (one minute lasts two seconds here)"
adb push ci/ok.wav /data/local/tmp/ok.wav; adb shell chmod 644 /data/local/tmp/ok.wav; $A --es page home --ei hour 14; B="adb shell dumpsys battery"
count() { adb logcat -d -s xiaobao:I | LC_ALL=C grep -ac "$1"; }
$B set ac 0; $B set usb 0; $B set level 19; waitlog "充電提醒：19%，請插電" 20; sleep 2; shot 26-low; sleep 25; [ $(count "19%，請插電") -ge 2 ] || { echo "MISSING repeat"; FAIL=1; }
$A --es wav /data/local/tmp/ok.wav; waitlog "知道了，先安靜" 40; sleep 2; N=$(count "19%，請插電"); sleep 15; [ $(count "19%，請插電") = $N ] || { echo "MISSING snooze"; FAIL=1; }; shot 27-quiet
$B set ac 1; waitlog "充電提醒：已經插上" 15; $A --ei hour 23; $B set level 86; sleep 8; [ $(count "86%，請拔線") = 0 ] || { echo "MISSING night"; FAIL=1; }; shot 28-full
$A --ei hour 9; waitlog "充電提醒：86%，請拔線" 20; adb shell input tap 640 300; sleep 2; [ $(count "知道了，先安靜") -ge 2 ] || { echo "MISSING tap"; FAIL=1; }; shot 29-tapped
tool get_battery '{}' '86%'; $B set level 50; sleep 3
echo "--- the app is closed and opened again: still paired"
adb logcat -d -v time -s xiaobao:I AndroidRuntime:E > shots/first.txt; adb logcat -d -v time | grep -iE "audio|mediaserver" | tail -60 > shots/audio.txt; adb shell am force-stop app.xiaobao; sleep 1; adb logcat -c; $A --es page tv; waitlog "認名字的程式準備好了" 60; sleep 3; shot 18-again
tool tv_volume '{"action":"set","value":70}' '音量現在是 70'; tool tv_off '{}' '電視關了'; touch tvon; sleep 1
echo "--- two taps close the screen, a call is answered in the dark, two taps open it"
$A --es page home; sleep 1; shot 19-home; adb shell input tap 300 76 & sleep .15; adb shell input tap 300 76; waitlog "螢幕關閉" 5; sleep 1; shot 20-dark
adb shell input tap 640 400 & sleep .15; adb shell input tap 640 400; waitlog "螢幕打開" 5; sleep 1; shot 21-open
sleep 1; rm -f long twice spanish voice english half screenoff; touch hold; $A --es wav /data/local/tmp/name4.wav; adb shell input tap 300 76 & sleep .15; adb shell input tap 300 76; sleep .5; adb shell input keyevent 26
waitlog "聽到「小寶小寶」" 20; sleep 2; adb shell dumpsys power | grep "Display Power" > shots/dark.txt; grep -q "state=OFF" shots/dark.txt || { echo "MISSING dark answer"; FAIL=1; }
adb shell input keyevent 26; sleep 2; shot 22-woken; waitlog "回去等名字" 25; rm hold
echo "--- Hi BoBo answers in English, a long answer is stopped by voice, the voice is changed"
for w in bobo hixb stop; do adb push ci/$w.wav /data/local/tmp/$w.wav; adb shell chmod 644 /data/local/tmp/$w.wav; done
$A --es wav /data/local/tmp/bobo.wav; waitlog "聽到「Hi BoBo」" 15; sleep .3; shot 23-bobo; sleep 2; $A --es cmd stop; sleep 2; touch long; $A --es cmd talk; for i in $(seq 40); do adb shell input tap 640 640; adb logcat -d -s xiaobao:I | grep -aq "點了螢幕" && break; sleep .5; done; waitlog "點了螢幕，先閉嘴聽你說" 5; adb shell input tap 640 640 & sleep .1; adb shell input tap 640 640; sleep .6; shot 24-stopped; rm long; adb logcat -d -s xiaobao:I | tail -5
$A --es cmd stop; sleep 2; touch voice; $A --es wav /data/local/tmp/hixb.wav; waitlog "聽到「小寶小寶」" 15; waitlog "換聲音" 40; sleep 5; $A --es cmd stop; sleep 2
grep -q ENGLISH shots/mock.txt || { echo "MISSING english"; FAIL=1; }
$A --es page tv; sleep 1; $A --es cmd talk; sleep 6; $A --es cmd stop; waitlog "按了停止" 10
$A --es cmd mic; sleep 2; $A --es page home; sleep 2; shot 9-micoff; $A --es cmd mic
$A --es page set; sleep 1; adb shell input swipe 640 600 640 100 300; sleep 2; shot 25-settings-end
echo "--- reading back, and down again"
$A --es say 14 --es page chat; sleep 2; shot 40-bottom; $A --ez late true; sleep 1; adb shell input swipe 640 350 640 720 400; sleep 1; shot 41-up; sleep 7; shot 42-still-up; adb shell input tap 1100 718; sleep 1; shot 43-newest
$A --es page home; sleep 1; adb shell input tap 1044 160; sleep 2; shot 44-ask; adb shell input keyevent 4; sleep 1
echo "--- the WiFi says connected but nothing comes in"
$A --es net stuck --es ws ws://10.255.255.1:9; sleep 1; $A --es cmd talk; waitlog "把它關掉再打開" 30; shot 47-wifi; waitlog "WiFi 重開好了" 20; sleep 3; shot 48-back; $A --es cmd stop; sleep 2
$A --es net ok --es ws ws://10.255.255.1:9; sleep 1; $A --es cmd talk; waitlog "網路是好的，但 Google 沒有回應" 30; sleep 1; shot 49-google
$A --es net dead; sleep 1; $A --es cmd talk; waitlog "對話中止：WiFi 連著，但收不到資料" 40; sleep 1; shot 50-stuck
$A --es net dead; $A --es cmd talk; sleep 13; $A --es cmd stop; waitlog "按了停止" 8; shot 51-stopped; $A --es net real; sleep 1; $A --ez wifi true; waitlog "WIFI renew" 60; adb shell dumpsys wifi | head -3; $A --es ws ws://10.0.2.2:8765; sleep 1
adb logcat -d -s xiaobao:I | grep -aE "WIFI|WiFi" | tail -14
$A --ez quit true; sleep 4; adb shell ps | grep app.xiaobao && { echo "MISSING full quit"; FAIL=1; }; adb shell dumpsys activity services app.xiaobao | grep -c EarService
$A --es page home; sleep 6; adb shell ps | grep -q app.xiaobao || { echo "MISSING back after quit"; FAIL=1; }
adb logcat -d -v time -s xiaobao:I AndroidRuntime:E > shots/second.txt; cat shots/first.txt shots/second.txt > shots/log.txt; adb shell dumpsys meminfo app.xiaobao | grep -E 'TOTAL|Native Heap' > shots/mem.txt
cat shots/*.txt; grep -q "SECRET True" shots/tv.txt || FAIL=1; grep -q "ERROR" shots/tv.txt && FAIL=1; grep -q "FATAL" shots/log.txt && FAIL=1
grep -q "state=ON" shots/after.txt || FAIL=1
echo "RESULT ${FAIL:-0}" | tee shots/result.txt
kill %1 %2 %3; exit 0
