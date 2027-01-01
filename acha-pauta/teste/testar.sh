set -e
cd acha-pauta
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.achapauta.app.test/androidx.test.runner.AndroidJUnitRunner | tee /tmp/r.txt
adb logcat -d -s AchaPauta
grep -q "OK (1 test)" /tmp/r.txt
