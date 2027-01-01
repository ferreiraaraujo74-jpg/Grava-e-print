T=com.achapauta.app.test/androidx.test.runner.AndroidJUnitRunner; C=com.achapauta.app.AppTest
# instala a versão anterior, guarda um dado e atualiza por cima
adb install anterior/AchaPauta.apk
adb install -r teste.apk
timeout 120 adb shell am instrument -w -e class com.achapauta.app.DadosTest#guardaDado $T | tee /tmp/g.txt; grep -q "OK (1 test)" /tmp/g.txt || exit 1
adb install -r AchaPauta.apk || exit 1
timeout 120 adb shell am instrument -w -e class com.achapauta.app.DadosTest#dadoContinua $T | tee /tmp/d.txt; grep -q "OK (1 test)" /tmp/d.txt || exit 1
echo "atualizou por cima sem perder dados"
adb shell am start -W -n com.achapauta.app/.MainActivity
sleep 8
adb shell am force-stop com.achapauta.app
timeout 400 adb shell am instrument -w -e class $C#buscaDeVerdade $T | tee /tmp/r.txt
adb logcat -d -s AchaPauta AndroidRuntime:E TestRunner | tail -60
grep -q "OK (1 test)" /tmp/r.txt
