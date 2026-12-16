#!/usr/bin/env bash
# Veröffentlicht dist/WetterPro-<Version>-release.apk im Update-Kanal (Branch "updates").
# Aufruf nach ./gradlew exportRelease:  scripts/publish-update.sh "Änderung 1" "Änderung 2"
set -euo pipefail
cd "$(dirname "$0")/.."
CERT="e83112372ac75786c04597a4e28426a57d072c66a5ec0881a5cd85a8278343e2"   # dauerhaftes Release-Zertifikat
REPO="CyberMolch/WetterPro"
SDK="${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties)}"; BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
CODE=$(sed -n 's/^val wpVersionCode.*?: \([0-9]*\)$/\1/p' app/build.gradle.kts); NAME=$(sed -n 's/^val wpVersionName.*"\([0-9.]*\)"$/\1/p' app/build.gradle.kts)
APK="dist/WetterPro-$NAME-release.apk"; [ -f "$APK" ] || { echo "Fehlt: $APK (erst ./gradlew exportRelease)" >&2; exit 1; }
INFO=$("$BT/aapt2" dump badging "$APK" 2>/dev/null | sed -n 1p)
grep -q "name='de.wetterpro.android' versionCode='$CODE' versionName='$NAME'" <<<"$INFO" || { echo "App-ID oder Version passt nicht: $INFO" >&2; exit 1; }
"$BT/apksigner" verify --print-certs "$APK" 2>/dev/null | grep -q "$CERT" || { echo "ABBRUCH: Die APK ist nicht mit dem dauerhaften WetterPro-Schlüssel signiert." >&2; exit 1; }
OLD=$(curl -fsS "https://raw.githubusercontent.com/$REPO/updates/update.json" 2>/dev/null | sed -n 's/.*"versionCode": *\([0-9]*\).*/\1/p' || true)
if [ -n "$OLD" ] && [ "$CODE" -le "$OLD" ]; then echo "versionCode $CODE muss größer sein als veröffentlichte $OLD." >&2; exit 1; fi
[ $# -gt 0 ] || { echo "Bitte mindestens eine Änderung angeben." >&2; exit 1; }
SHA=$(sha256sum "$APK" | cut -d' ' -f1); TMP=$(mktemp -d); cp "$APK" "$TMP/"
CODE=$CODE NAME=$NAME SHA=$SHA REPO=$REPO python3 - "$@" > "$TMP/update.json" <<'PY'
import json,os,sys,datetime
e=os.environ
print(json.dumps({"versionCode":int(e["CODE"]),"versionName":e["NAME"],"apkUrl":f"https://raw.githubusercontent.com/{e['REPO']}/updates/WetterPro-{e['NAME']}-release.apk","sha256":e["SHA"],"minSdk":29,"publishedAt":str(datetime.date.today()),"changelog":sys.argv[1:]},ensure_ascii=False,indent=2))
PY
cat > "$TMP/README.md" <<MD
# WetterPro herunterladen

**Version $NAME:** [WetterPro-$NAME-release.apk](https://github.com/$REPO/raw/updates/WetterPro-$NAME-release.apk)

SHA-256: \`$SHA\`

Einfach über eine vorhandene WetterPro-Installation installieren. Alle Daten bleiben erhalten.
MD
URL=$(git config --get remote.origin.url); cd "$TMP"; git init -q -b updates; git add -A; git -c user.name="WetterPro Release" -c user.email="release@localhost" commit -qm "WetterPro $NAME"
git push -f "$URL" updates
echo "Veröffentlicht: WetterPro $NAME (versionCode $CODE), SHA-256 $SHA"
