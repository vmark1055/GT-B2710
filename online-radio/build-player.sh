#!/bin/sh
# Build Radio2 MIDlet for Samsung GT-B2710 (MIDP 2.0 / CLDC 1.1).
# Separate build: does not touch ../src/radio, ../build.sh, ../proguard.pro
# or the proven ../player build.
set -e
cd "$(dirname "$0")"

ROOT=$(cd .. && pwd)
PROGUARD="$ROOT/tools/proguard-7.10.0/lib/proguard.jar"
APP_NAME=Radio2v26
MIDLET_CLASS=player.PlayerMIDlet

if [ ! -f "$PROGUARD" ]; then
    echo "ProGuard not found: $PROGUARD" >&2
    exit 1
fi

rm -rf build "dist/$APP_NAME.jar" "dist/$APP_NAME.jad" \
    "dist/Radio.jar" "dist/Radio.jad" "dist/Radio2.jar" "dist/Radio2.jad" "dist/Radio2-2.3.jar" "dist/Radio2-2.3.jad" "dist/Radio2v23.jar" "dist/Radio2v23.jad" "dist/Radio2v24.jar" "dist/Radio2v24.jad" "dist/Radio2v25.jar" "dist/Radio2v25.jad" "dist/Radio2v26.jar" "dist/Radio2v26.jad"
mkdir -p build/classes build/stubs build/obf dist

# 1. API stubs (compile-time only, not included in the JAR).
find ../browser/stubs stubs -name '*.java' > build/stubs.list
javac --release 8 -encoding UTF-8 -d build/stubs @build/stubs.list
jar cf build/midp-stubs.jar -C build/stubs .

# 2. Station list: compile res/stations.txt into classes.  The JAR stays
# class-only, exactly like the working Player build; no extra resource
# entry can confuse the phone's installer.
python3 gen-stations.py res/stations.txt build/gen

# 3. Application classes.
find src build/gen -name '*.java' > build/src.list
javac --release 8 -encoding UTF-8 -cp build/midp-stubs.jar \
    -d build/classes @build/src.list

# 4. Preverification for J2ME + class file version 47 (Java 1.3).
# The Java SE library is required: without the real class hierarchy
# ProGuard guesses StackMap types and produces frames the phone rejects.
JH=$(java -XshowSettings:properties -version 2>&1 \
    | sed -n 's/^ *java.home = //p' | head -n 1)
if [ -z "$JH" ]; then
    JH="$JAVA_HOME"
fi
JAVA_BASE="$JH/jmods/java.base.jmod"
if [ ! -f "$JAVA_BASE" ]; then
    echo "java.base.jmod not found (looked in $JAVA_BASE)" >&2
    exit 1
fi
java -jar "$PROGUARD" @proguard-player.pro -libraryjars "$JAVA_BASE"

# 5. JAR manifest.
cat > build/MANIFEST.MF <<EOF
Manifest-Version: 1.0
MIDlet-Name: $APP_NAME
MIDlet-Version: 2.6
MIDlet-Vendor: Local
MIDlet-1: $APP_NAME, , $MIDLET_CLASS
MIDlet-Permissions: javax.microedition.io.Connector.http, javax.microedition.io.Connector.file.read
MicroEdition-Configuration: CLDC-1.1
MicroEdition-Profile: MIDP-2.0
EOF

# 6. Package JAR (classes + manifest only).
jar cfm "dist/$APP_NAME.jar" build/MANIFEST.MF -C build/obf .

# 7. Package JAD (CRLF line endings, as required by the MIDP spec).
SIZE=$(wc -c < "dist/$APP_NAME.jar" | tr -d ' ')
{
printf 'MIDlet-1: %s, , %s\r\n' "$APP_NAME" "$MIDLET_CLASS"
printf 'MIDlet-Jar-Size: %s\r\n' "$SIZE"
printf 'MIDlet-Jar-URL: %s.jar\r\n' "$APP_NAME"
printf 'MIDlet-Name: %s\r\n' "$APP_NAME"
printf 'MIDlet-Vendor: Local\r\n'
printf 'MIDlet-Version: 2.6\r\n'
printf 'MIDlet-Permissions: javax.microedition.io.Connector.http, javax.microedition.io.Connector.file.read\r\n'
printf 'MicroEdition-Configuration: CLDC-1.1\r\n'
printf 'MicroEdition-Profile: MIDP-2.0\r\n'
} > "dist/$APP_NAME.jad"

echo "OK:"
ls -l "dist/$APP_NAME.jar" "dist/$APP_NAME.jad"
