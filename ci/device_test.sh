#!/bin/bash
# Runs on a booted emulator. Screenshots and logs end up in screens/.
set -x
PKG=com.ahmadksa.music.debug
OUT=$PWD/screens; mkdir -p $OUT
APK=$(find app/build/outputs/apk/debug -name '*.apk' | head -1)
TEST=$(find app/build/outputs/apk/androidTest -name '*.apk' | head -1)
adb root; adb wait-for-device
adb shell settings put global hidden_api_policy 1
adb push media/Music /sdcard/ >/dev/null; adb push media/Movies /sdcard/ >/dev/null
adb shell content call --uri content://media --method scan_volume --arg external_primary
adb install -r $APK; adb install -r $TEST
adb logcat -G 8M; adb logcat -c
adb shell wm size 1080x2340; adb shell wm density 420
adb shell settings put secure immersive_mode_confirmations confirmed
# First launch, before any permission.
adb shell cmd locale set-app-locales $PKG --locales ar
adb shell am start -W -n $PKG/com.ahmadksa.music.MainActivity; sleep 4; adb exec-out screencap -p > $OUT/00_welcome_ar.png
adb shell am force-stop $PKG
for p in READ_MEDIA_AUDIO READ_MEDIA_VIDEO POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p; done
# Each run deletes one copy, so put one back first.
run() { adb push "media/Movies/Clips/Fractal.mp4" "/sdcard/Movies/Clips/A copy.mp4" >/dev/null; adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null; adb shell am instrument -w -e run $1 ${2:+-e class $2} $PKG.test/androidx.test.runner.AndroidJUnitRunner | tee $OUT/result_$1.txt; }
T=com.ahmadksa.music.WalkthroughTest
adb shell cmd uimode night no
adb shell cmd locale set-app-locales $PKG --locales en; run en_light
adb shell cmd uimode night yes
adb shell cmd locale set-app-locales $PKG --locales ar-SA; run ar_dark
# The queue must survive a killed process.
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/com.ahmadksa.music.MainActivity; sleep 4; adb exec-out screencap -p > $OUT/30_restored_queue.png
adb shell am force-stop $PKG
# Tablet and a short landscape window.
adb shell cmd uimode night no
adb shell wm size 2560x1600; adb shell wm density 320; run tablet "$T#a_homeAndPlayback,$T#c_libraryAndPlaylists"
adb shell wm size 2340x1080; adb shell wm density 420; run landscape "$T#b_lyricsQueueAndModes"
adb shell wm size 1080x2340
# Large text.
adb shell settings put system font_scale 1.5; run large_text "$T#a_homeAndPlayback"; adb shell settings put system font_scale 1.0
for r in en_light ar_dark tablet landscape large_text; do adb pull /sdcard/Android/data/$PKG/files/shots/$r $OUT/$r; done
# The app updates itself: serve a newer build and go through the dialogs.
adb shell cmd uimode night yes; adb shell cmd locale set-app-locales $PKG --locales ar-SA
python3 ci/make_manifest.py update/new.apk http://10.0.2.2:8123/new.apk 1000001 1.0.1000001 update/update.json
(cd update && python3 -m http.server 8123 >/dev/null 2>&1) & SERVER=$!
adb shell am force-stop $PKG
timeout 300 python3 ci/update_test.py $PKG $OUT 1000001 2>&1 | tee $OUT/result_update.txt
kill $SERVER
# The minified release build, signed with a throw-away key only for this check.
REL=$(find app/build/outputs/apk/release -name '*.apk' | head -1)
keytool -genkeypair -keystore /tmp/t.jks -storepass tttttt -keypass tttttt -alias t -keyalg RSA -dname CN=t
BT=$(ls -d $ANDROID_HOME/build-tools/*/ | sort -V | tail -1)
$BT/apksigner sign --ks /tmp/t.jks --ks-pass pass:tttttt --out /tmp/rel.apk $REL
R=com.ahmadksa.music; adb install -r /tmp/rel.apk
for p in READ_MEDIA_AUDIO READ_MEDIA_VIDEO POST_NOTIFICATIONS; do adb shell pm grant $R android.permission.$p; done
adb shell am start -W -a com.ahmadksa.music.SHUFFLE_ALL -n $R/.MainActivity; sleep 5; adb exec-out screencap -p > $OUT/40_release.png
adb shell dumpsys media_session | grep -A12 "$R/" | head -40 > $OUT/release_session.txt
adb shell am start -a com.ahmadksa.music.OPEN_PLAYER -n $R/.MainActivity; sleep 3; adb exec-out screencap -p > $OUT/41_release_player.png
V=$(adb shell content query --uri content://media/external/video/media --projection _id | head -1 | sed 's/.*_id=//' | tr -d '\r')
adb shell am start -a android.intent.action.VIEW -d content://media/external/video/media/$V -t video/mp4 -n $R/.video.VideoPlayerActivity; sleep 4; adb exec-out screencap -p > $OUT/42_release_video.png
adb logcat -d > /tmp/log.txt
grep -E "FATAL EXCEPTION|E AndroidRuntime|ANR in" -A25 /tmp/log.txt | head -400 > $OUT/crashes.txt
grep -E " E .*(ahmadksa|Nagham)|ExoPlayer|MediaSession|Equalizer" /tmp/log.txt | head -200 > $OUT/app_log.txt
for f in $(find $OUT -name '*.png'); do convert $f -resize 50% -quality 82 ${f%.png}.jpg && rm $f; done
grep -q "UPDATE OK" $OUT/result_update.txt || exit 1
! grep -lE "FAILURES|Process crashed|INSTRUMENTATION_FAILED" $OUT/result_*.txt
