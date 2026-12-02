"""Exercise the lobby routes and driving controls through Android accessibility."""
import re
import subprocess
import sys
import time
from pathlib import Path
from xml.etree import ElementTree

package = "com.masalik.yemen.preview"
out = Path("journey-captures")
out.mkdir(exist_ok=True)

def adb(*args, timeout=25):
    return subprocess.check_output(["adb", *args], timeout=timeout)

def find_label(label, click=False):
    deadline = time.monotonic() + 100
    while time.monotonic() < deadline:
        try:
            adb("shell", "rm", "-f", "/sdcard/journey-ui.xml")
            adb("shell", "uiautomator", "dump", "--compressed", "/sdcard/journey-ui.xml", timeout=15)
            data = adb("shell", "cat", "/sdcard/journey-ui.xml")
            nodes = ElementTree.fromstring(data).iter("node")
            for node in nodes:
                if not any(value == label or value.startswith(label+" · ")
                           for value in (node.get("text",""),node.get("content-desc",""))):
                    continue
                if click:
                    x1,y1,x2,y2=map(int,re.findall(r"\d+",node.attrib["bounds"]))
                    adb("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2))
                return
        except (subprocess.SubprocessError,ElementTree.ParseError):
            pass
        time.sleep(1)
    raise RuntimeError(f"Missing Android UI label: {label}")

def capture(name):
    (out / f"{name}.png").write_bytes(adb("exec-out","screencap","-p"))

def cockpit(slug, vehicle, weather, city, night=False, quality="LOW", camera=None):
    adb("shell","pm","clear",package)
    adb("shell","am","start","-W","-n",package+"/com.masalik.yemen.MainActivity",
        "--ez","masalik_test_cockpit","true","--es","masalik_test_vehicle",vehicle,
        "--es","masalik_test_city",city,"--es","masalik_test_weather",weather,
        "--ez","masalik_test_night",str(night).lower(),"--es","masalik_test_graphics",quality,
        *(["--es","masalik_test_camera",camera] if camera else []))
    find_label("أدوات المركبة")
    if weather == "HEAVY_RAIN":
        find_label("أدوات المركبة",click=True)
        find_label("المسّاحات · تلقائية",click=True)
        find_label("المسّاحات · تشغيل",click=True)
        find_label("المسّاحات · إيقاف")
        find_label("أدوات المركبة",click=True)
        capture(slug+"-parked")
        find_label("أدوات المركبة",click=True)
        find_label("المسّاحات · إيقاف",click=True)
        find_label("المسّاحات · تلقائية")
        find_label("أدوات المركبة",click=True)
    capture(slug)
    print(f"Rendered {vehicle} cockpit in {weather}",flush=True)

try:
    adb("shell","wm","size","720x1280")
    adb("shell","wm","density","160")
    adb("shell","pm","clear",package)
    adb("shell","am","start","-W","-n",package+"/com.masalik.yemen.MainActivity")
    find_label("قيادة حرة",click=True)
    find_label("تشغيل السائق الآلي",click=True)
    try:
        find_label("إيقاف السائق الآلي")
    except RuntimeError:
        capture("auto-driver-failed")
        print(adb("shell","cat","/sdcard/journey-ui.xml").decode(),flush=True)
        raise
    capture("auto-driver")
    find_label("إيقاف السائق الآلي",click=True)
    find_label("تشغيل السائق الآلي")
    print("Activated and released the automatic driver from the driving HUD",flush=True)
    # Deterministic boarding-intro shot: a debug extra freezes the 1.8 s
    # getting-in timer mid-step, so the capture never races the intro window.
    adb("shell","pm","clear",package)
    adb("shell","am","start","-W","-n",package+"/com.masalik.yemen.MainActivity","--ez","masalik_test_boarding_hold","true","--es","masalik_test_graphics","MEDIUM")
    find_label("قيادة حرة",click=True)
    find_label("تشغيل السائق الآلي")
    time.sleep(1)
    capture("freeroam-boarding")
    print("Captured the frozen boarding intro in free roam",flush=True)
    # The same frozen intro at a mission start (Taiz main-street journey).
    adb("shell","pm","clear",package)
    adb("shell","am","start","-W","-n",package+"/com.masalik.yemen.MainActivity","--ez","masalik_test_boarding_hold","true","--es","masalik_test_graphics","MEDIUM")
    find_label("تعز",click=True)
    find_label("الشارع الرئيسي",click=True)
    find_label("انطلق في الرحلة",click=True)
    find_label("مخزن البن · ادخل الشارع الشرقي الموازي وحمّل الأكياس")
    time.sleep(1)
    capture("mission-boarding")
    print("Captured the frozen boarding intro at a mission start",flush=True)
    # Traffic census + watch: dump the spawned traffic mix to logcat, then capture
    # three stationary frames 12 s apart so moving pickups/minibuses flow past the
    # parked player (a third of the mix renders as the scanned Hilux/minibus).
    adb("shell","pm","clear",package)
    adb("shell","am","start","-W","-n",package+"/com.masalik.yemen.MainActivity","--ez","masalik_test_traffic_dump","true","--es","masalik_test_graphics","MEDIUM")
    find_label("قيادة حرة",click=True)
    # Cruise with the automatic driver: a parked player lets traffic queue right
    # behind it, which collapses the chase camera into its above-roof fallback.
    find_label("تشغيل السائق الآلي",click=True)
    time.sleep(10)
    print(adb("shell","logcat","-d","-s","MasalikTrafficDump:I").decode(),flush=True)
    capture("traffic-watch-1")
    time.sleep(12)
    capture("traffic-watch-2")
    time.sleep(12)
    capture("traffic-watch-3")
    print("Captured the traffic census and three cruising watch frames 12 s apart",flush=True)
    # Keep cruising ~65 s more: at cruise speed the player outruns the whole
    # initial spawn bubble, so the late census (logged at +100 s) can only show
    # recycled respawns, and the late frame must still have live traffic.
    time.sleep(65)
    print(adb("shell","logcat","-d","-s","MasalikTrafficDump:I").decode(),flush=True)
    capture("traffic-watch-late")
    print("Captured the late census and frame after ~100 s of cruising",flush=True)
    # Staged minibus-stop scene: a debug extra parks the player 45 m behind a
    # curbside stop and holds a minibus mid-boarding, two passengers walking in.
    adb("shell","pm","clear",package)
    adb("shell","am","start","-W","-n",package+"/com.masalik.yemen.MainActivity","--ez","masalik_test_minibus_stop_hold","true","--ez","masalik_test_traffic_dump","true","--es","masalik_test_graphics","MEDIUM")
    find_label("قيادة حرة",click=True)
    time.sleep(14)
    capture("minibus-stop")
    print(adb("shell","logcat","-d","-s","MasalikMinibusStop:I").decode(),flush=True)
    print(adb("shell","logcat","-d","-s","MasalikTrafficDump:I").decode(),flush=True)
    capture("minibus-stop-b")
    print("Captured the staged minibus-stop boarding scene",flush=True)
    # Staged goat herd: parks the player ~22 m from a rural shoulder herd.
    adb("shell","pm","clear",package)
    adb("shell","am","start","-W","-n",package+"/com.masalik.yemen.MainActivity","--ez","masalik_test_goats_hold","true","--es","masalik_test_graphics","MEDIUM")
    find_label("قيادة حرة",click=True)
    time.sleep(11)
    capture("goats")
    print(adb("shell","logcat","-d","-s","MasalikGoats:I").decode(),flush=True)
    capture("goats-b")
    print("Captured the staged goat herd scene",flush=True)
    adb("shell","pm","clear",package)
    adb("shell","am","start","-W","-n",package+"/com.masalik.yemen.MainActivity","--ei","masalik_test_settings_tab","4")
    find_label("حول التطبيق: المصادر والمراجع")
    time.sleep(1)
    capture("settings-about-sources")
    print("Captured Settings > About & sources",flush=True)
    cockpit("cockpit-tourer-night","SHAHIQ","CLEAR","city_taiz_sabir",night=True,quality="MEDIUM")
    cockpit("cockpit-taiz-day","SHAHIQ","CLEAR","city_taiz_sabir",quality="MEDIUM")
    cockpit("taiz-park-chase-far","SHAHIQ","CLEAR","city_taiz_sabir",quality="MEDIUM",camera="CHASE_FAR")
    cockpit("ibb-stalls-chase-far","SHAHIQ","CLEAR","city_ibb_green",quality="MEDIUM",camera="CHASE_FAR")
    cockpit("sanaa-stalls-chase-far","SHAHIQ","CLEAR","city_sanaa_old",quality="MEDIUM",camera="CHASE_FAR")
    cockpit("taiz-side","SHAHIQ","CLEAR","city_taiz_sabir",quality="MEDIUM",camera="SIDE")
    cockpit("ibb-stalls-reverse","SHAHIQ","CLEAR","city_ibb_green",quality="MEDIUM",camera="REVERSE")
    # A parked pickup (Hilux scan) sits ~10 m behind the Shibam spawn on road-left.
    cockpit("shibam-hilux-reverse","SHAHIQ","CLEAR","city_shibam_hadramout",quality="MEDIUM",camera="REVERSE")
    cockpit("cockpit-taiz-night-shops","SHAHIQ","CLEAR","city_taiz_sabir",night=True,quality="MEDIUM")
    cockpit("cockpit-pickup-rain","SAQR","HEAVY_RAIN","city_ibb_green")
    cockpit("cockpit-sedan","MADINA","CLEAR","city_sanaa_old")
    for slug, place, objective in [
        ("taiz-market","تعز","مخزن البن · ادخل الشارع الشرقي الموازي وحمّل الأكياس"),
        ("taiz-main","تعز","مخزن البن · ادخل الشارع الشرقي الموازي وحمّل الأكياس"),
        ("ibb","إب","عند المدرجات · ثبّت السيارة وحمّل أكياس البن"),
        ("sanaa","صنعاء","توقّف في الشارع الشرقي الموازي لصعود الركاب"),
        ("aden","عدن","تابع السير بمحاذاة البحر"),
        ("shibam","شبام","محطة الوادي · توقّف لصعود الركاب"),
        ("jibla","جبلة","المطر كثيف · اتبع الحارة حتى المفرق")
    ]:
        # Reset only the disposable test install on the CI emulator.
        adb("shell","pm","clear",package)
        adb("shell","am","start","-W","-n",package+"/com.masalik.yemen.MainActivity")
        find_label(place,click=True)
        if slug == "taiz-main":
            find_label("الشارع الرئيسي",click=True)
            find_label("حمولة صبر · الطريق الرئيسي")
        find_label("انطلق في الرحلة")
        capture("menu-"+slug)
        find_label("انطلق في الرحلة",click=True)
        find_label(objective)
        capture(slug)
        print(f"Opened {slug} from lobby and observed its first objective",flush=True)
finally:
    logs=adb("logcat","-d","MasalikShader:E","AndroidRuntime:E","*:S")
    (out/"android.log").write_bytes(logs)
    if b"Shader compile error" in logs or b"Program link failed" in logs or f"Process: {package}, PID:".encode() in logs:
        sys.exit("Android runtime or shader failure; inspect android.log")
