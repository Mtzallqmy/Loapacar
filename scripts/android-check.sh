set -eu
case "$1" in
    touch|touch-oreo)
        adb install emulator-apks/touch.apk
        adb shell am instrument -w com.masalik.yemen.preview.test/com.masalik.yemen.TouchDriveProbe | tee journey-captures/touch.txt
        grep -q 'PASS two pointers' journey-captures/touch.txt
        adb exec-out run-as com.masalik.yemen.preview cat files/cabin-passenger.png > journey-captures/cabin-passenger.png
        adb exec-out run-as com.masalik.yemen.preview cat files/cabin-pedals.png > journey-captures/cabin-pedals.png
        test -s journey-captures/cabin-passenger.png
        test -s journey-captures/cabin-pedals.png
        for picture in prado-night lc79-night garage-interior mukalla-wheel mukalla-side mukalla-bumper; do
            adb exec-out run-as com.masalik.yemen.preview cat "files/$picture.png" > "journey-captures/$picture.png"
            test -s "journey-captures/$picture.png"
        done
        ;;
    migration)
        adb install emulator-apks/touch.apk
        adb install emulator-apks/legacy.apk
        python3 scripts/backup-handoff.py
        ;;
    benchmark) python3 scripts/drive-benchmark.py ;;
    journeys) python3 scripts/smoke-journeys.py ;;
    soak) bash scripts/soak-package.sh ;;
    *) exit 2 ;;
esac
