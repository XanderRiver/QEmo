#!/bin/bash
# QEmo 构建脚本：javac + d8 + aapt + apksigner（全部本地，不依赖 Android SDK）
set -e
cd "$(dirname "$0")"
R8=lib/r8-8.3.37.jar
AJAR=lib/android-4.1.1.4.jar
KS=lib/qemo.keystore
APK=qemo.apk

rm -rf build && mkdir -p build/stub build/classes build/dex build/apk

echo "[1/5] compile stubs + module"
javac -source 8 -target 8 -nowarn -d build/stub $(find stub -name '*.java') 2>&1 | grep -v 'bootstrap class path' || true
javac -source 8 -target 8 -nowarn -cp build/stub:$AJAR -d build/classes $(find src -name '*.java') 2>&1 | grep -v 'bootstrap class path' || true

echo "[2/5] dex"
java -cp $R8 com.android.tools.r8.D8 --min-api 24 --release --output build/dex $(find build/classes -name '*.class') 2>&1 | tail -3

echo "[3/5] package (aapt)"
aapt package -f -M AndroidManifest.xml -S res -I $AJAR -F build/apk/base.apk

echo "[4/5] add classes.dex + assets/xposed_init"
python3 - <<'PY'
import zipfile, shutil
src = 'build/apk/base.apk'
out = 'build/apk/final.apk'
shutil.copy(src, out)
with zipfile.ZipFile(out, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write('build/dex/classes.dex', 'classes.dex')
    z.write('assets/xposed_init', 'assets/xposed_init')
print('zip ok')
PY

echo "[5/5] sign"
if [ ! -f $KS ]; then
  keytool -genkeypair -keystore $KS -storepass qemo123 -keypass qemo123 -alias qemo \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=QEmo" >/dev/null 2>&1
fi
cp build/apk/final.apk $APK
java -jar /opt/apksigner/usr/share/java/apksigner.jar sign --ks $KS --ks-pass pass:qemo123 --key-pass pass:qemo123 --out $APK.signed $APK >/dev/null
mv $APK.signed $APK
java -jar /opt/apksigner/usr/share/java/apksigner.jar verify --print-certs $APK | head -3
ls -l $APK | awk '{print "APK", $5, $9}'
