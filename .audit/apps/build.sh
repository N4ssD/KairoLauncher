#!/bin/bash
set -e
cd "$(dirname "$0")"; rm -rf w; mkdir -p w
BT=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1); AJ=$(ls -d $ANDROID_HOME/platforms/android-3* | sort -V | tail -1)/android.jar
keytool -genkeypair -keystore w/k.jks -storepass pppppp -keypass pppppp -alias a -keyalg RSA -dname CN=t -validity 30 >/dev/null 2>&1
python3 - <<'P'
from PIL import Image, ImageDraw
import os
for f,c in [('banc/res/drawable/ic.png',(0,150,90)),('icons/res/drawable/red.png',(230,20,20))]:
    os.makedirs(os.path.dirname(f),exist_ok=True); i=Image.new('RGBA',(192,192),(0,0,0,0)); d=ImageDraw.Draw(i); d.rectangle([16,16,176,176],fill=c); d.polygon([(96,40),(150,150),(42,150)],fill=(255,255,0)); i.save(f)
P
build() { # dir out
  $BT/aapt2 compile --dir $1/res -o w/$2.res.zip
  $BT/aapt2 link -o w/$2.un.apk -I $AJ --manifest $1/AndroidManifest.xml --java w/$2.gen -A $1/assets w/$2.res.zip --min-sdk-version 26 --target-sdk-version 34
  if [ -d $1/java ]; then
    mkdir -p w/$2.cls; javac -nowarn -d w/$2.cls -classpath $AJ --release 8 $(find $1/java w/$2.gen -name '*.java') 2>/dev/null
    $BT/d8 --min-api 26 --lib $AJ --output w $(find w/$2.cls -name '*.class'); (cd w && zip -q $2.un.apk classes.dex && rm classes.dex)
  fi
  $BT/zipalign -f 4 w/$2.un.apk w/$2.al.apk; $BT/apksigner sign --ks w/k.jks --ks-pass pass:pppppp --out w/$2.apk w/$2.al.apk
}
mkdir -p banc/assets; build banc banc; build icons icons
