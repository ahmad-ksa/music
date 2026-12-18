"""Updates the installed debug app to a newer build through its own dialog, the way a user would."""
import re, subprocess, sys, time
from pathlib import Path

PKG, OUT, NEW = sys.argv[1], Path(sys.argv[2]), sys.argv[3]

def adb(*a, binary=False):
    r = subprocess.run(["adb", *a], capture_output=True)
    return r.stdout if binary else r.stdout.decode(errors="replace")

def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))

def find(*texts, timeout=40):
    end = time.time() + timeout
    while time.time() < end:
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        xml = adb("shell", "cat", "/sdcard/ui.xml")
        for t in texts:
            m = re.search(r'text="%s"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(t), xml, re.I)
            if m:
                a, b, c, d = map(int, m.groups())
                return (a + c) // 2, (b + d) // 2
        time.sleep(1)
    shot("update_FAILED")
    sys.exit(f"Not on screen: {texts}")

def tap(*texts, **k):
    x, y = find(*texts, **k)
    adb("shell", "input", "tap", str(x), str(y))

def version():
    m = re.search(r"versionCode=(\d+)", adb("shell", "dumpsys", "package", PKG))
    return m and m.group(1)

def open_app(): adb("shell", "am", "start", "-W", "-n", f"{PKG}/com.ahmadksa.music.MainActivity")

print("before", version())
open_app()
find("تحديث الآن"); shot("50_update_available")
tap("تحديث الآن")
find("فتح الإعدادات"); shot("51_update_permission")
tap("فتح الإعدادات"); time.sleep(3); shot("52_update_settings")
adb("shell", "appops", "set", PKG, "REQUEST_INSTALL_PACKAGES", "allow")
adb("shell", "input", "keyevent", "BACK")
time.sleep(2); shot("53_update_progress")
# Android may or may not ask once more itself, depending on who installed the app before.
end = time.time() + 120
while version() != NEW and time.time() < end:
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    m = "packageinstaller" in xml and re.search(r'text="(?:Update|Install)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if m:
        a, b, c, d = map(int, m.groups())
        shot("53_system_question")
        adb("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2))
    time.sleep(1)
print("after", version())
if version() != NEW:
    shot("update_FAILED"); sys.exit("The new version was not installed")
time.sleep(2); adb("shell", "cmd", "statusbar", "expand-notifications"); time.sleep(2); shot("54_update_done")
adb("shell", "cmd", "statusbar", "collapse"); open_app(); time.sleep(5); shot("55_after_update")
print("UPDATE OK")
