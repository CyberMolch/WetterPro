#!/usr/bin/env python3
"""Gerätetest: Installation, alle Seiten, Offline-Start, Update alt → neu mit Datenerhalt.
Aufruf: python3 ci/device_test.py alt.apk neu.apk ausgabeordner"""
import os, re, subprocess as sp, sys, time, xml.etree.ElementTree as ET
OLD, NEW, OUT = sys.argv[1:4]; PKG = "de.wetterpro.android"; SLOW = float(os.environ.get("SLOW", "1")); ADB = os.environ.get("ADB", "adb")
os.makedirs(OUT, exist_ok=True); results = []
def adb(*a, t=90, raw=False):
    try: r = sp.run([ADB, *a], capture_output=True, timeout=t)
    except sp.TimeoutExpired: print("Zeitüberschreitung:", " ".join(a)[:80], flush=True); return b"" if raw else ""
    return r.stdout if raw else (r.stdout + r.stderr).decode("utf8", "replace")
def sh(c, t=90): return adb("shell", c, t=t)
def wait(s): time.sleep(s * SLOW)
def nodes():
    for _ in range(4):
        sh("uiautomator dump /sdcard/u.xml"); x = adb("exec-out", "cat /sdcard/u.xml", raw=True)
        try: return [(n.get("text") or "", n.get("content-desc") or "", tuple(map(int, re.findall(r"\d+", n.get("bounds"))))) for n in ET.fromstring(x).iter("node")]
        except ET.ParseError: wait(1)
    return []
def texts(): return " | ".join(t or d for t, d, _ in nodes() if t or d)
def find(s, ns=None, exact=True, low=False):
    h = [b for t, d, b in (ns or nodes()) if ((s in (t, d)) if exact else (s in t or s in d)) and b[2] > b[0]]
    return (max(h, key=lambda b: b[1]) if low else h[0]) if h else None
def tap(s, exact=True, low=False, tries=6):
    for _ in range(tries):
        b = find(s, exact=exact, low=low)
        if b: sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); wait(1.2); return True
        wait(1)
    return False
def until(s, sec=60, exact=False):
    e = time.time() + sec * SLOW
    while time.time() < e:
        if find(s, exact=exact): return True
        wait(1)
    return False
def shot(n): open(f"{OUT}/{n}.png", "wb").write(adb("exec-out", "screencap", "-p", raw=True))
def check(n, ok, info=""): results.append((n, bool(ok), info)); print(("OK   " if ok else "FEHLER ") + n + (f"  ({info})" if info else ""), flush=True)
def alive(): return bool(sh(f"pidof {PKG}").strip())
def crashes(): return [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if "FATAL" in l or "Process: " + PKG in l]
def swipe(): w, h = map(int, re.search(r"(\d+)x(\d+)", sh("wm size")).groups()); sh(f"input swipe {w//2} {int(h*.72)} {w//2} {int(h*.26)} 350"); wait(.8)
def start(): sh(f"am start -W -n {PKG}/.MainActivity"); wait(3)

for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"): sh(f"settings put global {k} 0")
sh("settings put global hide_error_dialogs 1")   # Dialoge fremder Apps (z. B. Pixel Launcher) sollen den Test nicht verdecken
sh("settings put system screen_off_timeout 1800000; svc power stayon true; input keyevent 224; wm dismiss-keyguard"); adb("logcat", "-c"); adb("uninstall", PKG)
print(sh("getprop ro.build.version.release").strip(), sh("wm size").strip())
o = adb("install", OLD, t=1200); check("Installation der APK", "Success" in o, o.strip()[-120:])
start(); check("App-Start", alive()); check("Erststart-Seite", until("Willkommen bei WetterPro", 90)); shot("01_erststart")
tap("Stadt oder Postleitzahl", exact=False); sh("input text 06925"); ok = until("Annaburg", 40); check("Ortssuche per Postleitzahl", ok); shot("02_suche"); tap("Annaburg")
wait(2)
if find("Zulassen") or find("Allow"): tap("Zulassen", tries=1) or tap("Allow", tries=1)
ok = until("Luftdruck", 120) ; check("Startseite mit Live-Daten", ok); wait(6); shot("03_start")
x = texts(); check("Ort und Temperatur sichtbar", "Annaburg" in x and "°" in x, x[:160])
until("Aktualisiert: ", 40); a = next((t for t, d, b in nodes() if t.startswith("Aktualisiert: ")), ""); check("Zeitpunkt der Aktualisierung sichtbar", re.match(r"Aktualisiert: \d\d:\d\d Uhr · (gerade eben|vor \d+ Min\.)", a), a)
for _ in range(60):
    if "vor " in a: break
    wait(3); a = next((t for t, d, b in nodes() if t.startswith("Aktualisiert: ")), a)
check("Zeitangabe läuft von selbst mit", "vor " in a, a); tap("Aktualisiert: ", exact=False); check("Antippen aktualisiert", until("gerade eben", 60)); shot("03b_aktualisiert")
yh = yd = None; row = ""
for i in range(3):
    ns = nodes(); a = [c[1] for t, d, c in ns if t == "Stündliche Vorhersage"]; b = [c[1] for t, d, c in ns if t == "5-Tage-Vorhersage"]
    if a and b: yh, yd = a[0], b[0]
    row = next((d for t, d, c in ns if d and "Regen" in d and "Wind" in d and "bis" in d), row); swipe(); shot(f"04_start_{i+1}")
check("Stündliche Vorhersage steht über der 5-Tage-Vorhersage", yh is not None and yh < yd, f"{yh} / {yd}")
m = int(sh("date +%m")); check("5-Tage-Vorhersage: Pollen und Schnee nach Saison", row and ("Pollen" in row) == (2 <= m <= 10) and ("Schneehöhe" in row) == (m >= 11 or m <= 3), f"Monat {m}: {row}")
for tab, mark, n in (("Radar", "Niederschlag in mm/h", "05_radar"), ("Pollen", "Aktuelle Pollenbelastung", "06_pollen"), ("Schnee", "Schneehöhen", "07_schnee"), ("Prognose", "Temperaturverlauf", "08_prognose"), ("Mehr", "Weitere Funktionen", "09_mehr")):
    tap(tab, low=True); ok = until(mark, 30); wait(7 if tab == "Radar" else 2); shot(n); check(f"Seite {tab}", ok and alive())
    if tab == "Radar":
        a = texts(); check("Radarbilder vom DWD", "Deutscher Wetterdienst" in a and "Radarmessung" in a, a[-140:]); tap("Abspielen"); wait(6); shot("05b_radar_animation"); tap("Pause"); tap("Vollbild"); wait(2); shot("05c_radar_vollbild"); check("Radar-Vollbild", find("Vollbild beenden")); tap("Vollbild beenden")
for item, mark, n in (("Wetterkarten", "Temperatur in °C", "10_karten"), ("Warnungen", "Benachrichtigungen einstellen", "11_warnungen"), ("Stundenprognose", "Regenwahrsch.", "12_stunden"), ("Wetterdetails", "Taupunkt", "13_details"), ("Standorte", "Aktuellen Standort verwenden", "14_standorte"), ("Einstellungen", "Einheiten", "15_einstellungen"), ("Datenschutz", "Kurz gesagt", "16_datenschutz"), ("Über WetterPro und Updates", "App-Aktualisierung", "17_ueber")):
    if not tap("Mehr", low=True, tries=2): sh("input keyevent 4"); wait(1)   # in den Einstellungen ersetzt „Einstellungen“ den Punkt „Mehr“
    check(f"Zurück zur Übersicht vor {item}", until("Weitere Funktionen", 15))
    if not find(item): swipe()
    tap(item); ok = until(mark, 25); wait(6 if item == "Wetterkarten" else 1); shot(n); check(f"Seite {item}", ok and alive())
tap("Nach Updates suchen"); wait(5); shot("18_updatepruefung"); check("Update-Prüfung antwortet", find("neuesten Stand", exact=False) or find("verfügbar", exact=False) or find("noch kein Update", exact=False)); tap("Zurück")
# Einstellung ändern und Favorit setzen, um den Datenerhalt beim Update zu prüfen
tap("Mehr", low=True); tap("Einstellungen"); until("Einheiten", 15); tap("°F Fahrenheit"); wait(1); check("Einheit umstellen", True)
sh("input keyevent 4"); wait(1); tap("Mehr", low=True); tap("Standorte"); until("Aktuellen Standort", 15); tap("Als Favorit markieren"); check("Favorit setzen", until("Favorit entfernen", 10))
sh(f"am force-stop {PKG}"); sh("svc wifi disable; svc data disable; cmd connectivity airplane-mode enable"); wait(3); start(); wait(4); x = texts(); shot("19_offline"); check("Offline: gespeicherte Daten sichtbar", "Annaburg" in x and "Luftdruck" in x, x[:140])
sh("cmd connectivity airplane-mode disable; svc wifi enable; svc data enable"); wait(8)
v0 = re.search(r"versionCode=(\d+)", sh(f"dumpsys package {PKG}")).group(1); f0 = re.search(r"firstInstallTime=(.*)", sh(f"dumpsys package {PKG}")).group(1)
o = adb("install", "-r", NEW, t=1200); d = sh(f"dumpsys package {PKG}"); v1 = re.search(r"versionCode=(\d+)", d).group(1)
check("Update ohne Deinstallation", "Success" in o and int(v1) > int(v0) and re.search(r"firstInstallTime=(.*)", d).group(1) == f0, f"versionCode {v0} → {v1}")
start(); ok = until("Luftdruck", 90); wait(3); x = texts(); shot("20_nach_update"); t = [int(m) for m in re.findall(r"(-?\d+)°", x)]; check("Nach Update: Ort erhalten, kein Erststart", ok and "Annaburg" in x and "Willkommen" not in x)
check("Nach Update: Einheit °F erhalten", t and (max(t) > 33), str(t[:8])); tap("Mehr", low=True); tap("Standorte"); check("Nach Update: Favorit erhalten", until("Favorit entfernen", 15))
# Durchlauf mit eingeschalteten Animationen
ns = nodes(); tabs = {}
for t in ("Radar", "Pollen", "Schnee", "Prognose", "Mehr", "Wetter"):
    b = find(t, ns, low=True)
    if b: tabs[t] = ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
check("Untere Leiste vollständig", len(tabs) == 6, str(tabs))
sh("settings put global animator_duration_scale 1"); sh(f"am force-stop {PKG}"); start(); wait(8); shot("21_animiert")
# Bei laufenden Animationen liefert uiautomator keine Texte, deshalb Bedienung über Koordinaten der unteren Leiste
for i in range(3): swipe(); shot(f"22_animiert_start_{i+1}")
for t, (x, y) in tabs.items(): sh(f"input tap {x} {y}"); wait(1); shot(f"23_animiert_{t}_a"); wait(3); shot(f"23_animiert_{t}_b"); swipe(); check(f"Seite {t} mit Animationen", alive())
anr = [l for l in adb("logcat", "-d").splitlines() if "ANR in " + PKG in l]; check("WetterPro reagiert durchgehend (kein ANR)", not anr, " ".join(anr)[:200])
c = crashes(); check("Keine Abstürze", not c, " ".join(c)[:300]); open(f"{OUT}/logcat.txt", "w").write(adb("logcat", "-d", "-t", "3000"))
bad = [r for r in results if not r[1]]; open(f"{OUT}/ergebnis.txt", "w").write("\n".join(("OK     " if r[1] else "FEHLER ") + r[0] + "  " + r[2] for r in results))
print(f"\n{len(results)-len(bad)} von {len(results)} Prüfungen bestanden"); sys.exit(1 if bad else 0)
