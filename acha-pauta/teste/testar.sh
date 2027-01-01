adb install -r AchaPauta.apk
adb install -r teste.apk
# primeiro abre como uma pessoa abriria
adb shell am start -W -n com.achapauta.app/.MainActivity
sleep 8
echo "tela na frente: $(adb shell dumpsys activity activities | grep -m1 -i resumedactivity)"
adb shell am force-stop com.achapauta.app
timeout 240 adb shell am instrument -w com.achapauta.app.test/androidx.test.runner.AndroidJUnitRunner | tee /tmp/r.txt
adb logcat -d -s AchaPauta AndroidRuntime:E chromium:I ActivityManager:E TestRunner | tail -60
grep -q "OK (1 test)" /tmp/r.txt
