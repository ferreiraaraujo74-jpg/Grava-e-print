set -e
A=com.leitorshorts.app
O=leitor-shorts/app/build/outputs/apk
adb install -r $O/debug/app-debug.apk
adb install -r $O/androidTest/debug/app-debug-androidTest.apk
adb shell run-as $A mkdir -p files
for f in original narracao1 mudo narracao2; do
  adb push $f.mp4 /data/local/tmp/$f.mp4 >/dev/null
  adb shell "cat /data/local/tmp/$f.mp4 | run-as $A sh -c 'cat > files/$f.mp4'"
done
adb shell am instrument -w $A.test/androidx.test.runner.AndroidJUnitRunner | tee teste.txt
grep -q "OK (" teste.txt || { adb logcat -d | grep -iE "transformer|ExportException|AndroidRuntime" | tail -40; exit 1; }
for c in react mudo; do adb exec-out run-as $A cat files/saida_$c.mp4 > saida_$c.mp4; done
python3 leitor-shorts/teste/videos.py conferir react mudo
# o app abre sem fechar sozinho
adb logcat -c
adb shell am start -W -n $A/.MainActivity
sleep 8
adb shell pidof $A
! adb logcat -d | grep -A15 "FATAL EXCEPTION"
echo "APP ABRIU"
