#!/bin/sh
# Run ParallelRangeCheck on the connected device with the classes of the debug APK.
# Needs JAVA_HOME, ANDROID_HOME and a finished :app:assembleDebug. Installs nothing.
set -e
cd "$(dirname "$0")/.."
apk=app/build/outputs/apk/debug/app-debug.apk
lib=$ANDROID_HOME/platforms/android-36/android.jar
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
media=$(find .gradle-user-home -name 'media3-common-1.4.1.aar' -o -name 'media3-datasource-1.4.1.aar')
cp="$lib:app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
for aar in $media; do
  jar=$work/$(basename "$aar" .aar).jar
  unzip -p "$aar" classes.jar > "$jar"; cp="$cp:$jar"
done
"$JAVA_HOME/bin/javac" -nowarn --release 8 -cp "$cp" -d "$work" tools/tests/ParallelRangeCheck.java
"$ANDROID_HOME/build-tools/36.0.0/d8" --lib "$lib" --min-api 24 --output "$work/check.jar" "$work"/*.class
adb push "$work/check.jar" "$apk" /data/local/tmp/ >/dev/null
adb shell 'cd /data/local/tmp; CLASSPATH=check.jar:app-debug.apk app_process /data/local/tmp ParallelRangeCheck; rm check.jar app-debug.apk'
