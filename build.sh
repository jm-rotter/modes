#!/bin/bash
# Builds modes.apk. Usage: ./build.sh   (then: adb install -r modes.apk)
set -e; cd "$(dirname "$0")"
BT=~/Android/Sdk/build-tools/35.0.0; AJ=~/Android/Sdk/platforms/android-35/android.jar
export JAVA_HOME=$HOME/.local/opt/jdk-17.0.21.1+2; export PATH=$JAVA_HOME/bin:$PATH
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias key -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Modes" >/dev/null
P=src/dev/rotj/modes/Private.java; [ -f $P ] || { cp Private.example.java $P; echo "fill in your places in $P"; }
rm -rf build; mkdir -p build/classes build/dex
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I $AJ --manifest AndroidManifest.xml --java build/gen build/res.zip
javac -nowarn -source 17 -target 17 -classpath $AJ -d build/classes build/gen/dev/rotj/modes/R.java $(find src -name '*.java')
$BT/d8 --min-api 34 --lib $AJ --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk; (cd build/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f 4 build/unsigned.apk build/aligned.apk
$BT/apksigner sign --ks debug.keystore --ks-pass pass:android --out modes.apk build/aligned.apk
echo "built $(pwd)/modes.apk"
