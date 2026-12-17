#!/usr/bin/env bash
# Builds the stand-in app and applies the real patch bundle to it: harness/build/standin-patched.apk
# Needs ANDROID_HOME, MORPHE_JAR (morphe-desktop), and the bundle and test classes that Gradle built.
set -euo pipefail
cd "$(dirname "$0")"

android="$ANDROID_HOME/platforms/android-36/android.jar"
tools="$ANDROID_HOME/build-tools/36.0.0"
out="$PWD/build"
rm -rf "$out"
mkdir -p "$out/gen" "$out/classes" "$out/dex" "$out/assets/web/pitxyqq/spicetify-motion/main/examples"

cp -r assets/web "$out/assets/"
cp -r ../examples/israel "$out/assets/web/pitxyqq/spicetify-motion/main/examples/"
"$tools/aapt2" compile --dir res -o "$out/res.zip"
"$tools/aapt2" link -I "$android" --manifest AndroidManifest.xml -A "$out/assets" --java "$out/gen" -o "$out/app.apk" "$out/res.zip"
javac --release 11 -Xlint:-options -classpath "$android" -d "$out/classes" $(find src "$out/gen" -name '*.java')
jar cf "$out/classes.jar" -C "$out/classes" .
java -cp "$tools/lib/d8.jar" com.android.tools.r8.D8 --min-api 30 --lib "$android" --output "$out/dex" "$out/classes.jar"
(cd "$out/dex" && zip -q ../app.apk classes.dex)
"$tools/zipalign" -f 4 "$out/app.apk" "$out/aligned.apk"
keytool -genkeypair -keystore "$out/test.jks" -storepass harness -alias test -keyalg RSA -validity 30 -dname CN=harness 2>/dev/null
"$tools/apksigner" sign --ks "$out/test.jks" --ks-pass pass:harness --out "$out/standin.apk" "$out/aligned.apk"

# "Theme colors" also adds Spicetify's entry to Spotify's settings, which needs Spotify's own code. The
# stand-in has none, so a test-only patch does everything else Theme colors does, with the same code.
bundles=(../patches/build/libs/*.mpp)
cp "${bundles[0]}" "$out/standin.mpp"
zip -q -d "$out/standin.mpp" META-INF/morphe/patch-classes || true # an index that wouldn't name the test patch
(cd ../patches/build/classes/kotlin/test && zip -q -r "$out/standin.mpp" harness)

java -jar "$MORPHE_JAR" patch -p "$out/standin.mpp" --exclusive -e "Stand-in" --force \
    -t "$out/tmp" -o "$out/standin-patched.apk" "$out/standin.apk" 2>&1 | tee "$out/patch.log"
grep -q 'Stand-in' "$out/patch.log"
[ "$(grep -c 'ComposeTheme hook:' "$out/patch.log")" -ge 7 ]
"$tools/dexdump" -l plain "$out/standin-patched.apk" | grep -q 'Lapp/spicetify/extension/spotify/motion/Motion;'
