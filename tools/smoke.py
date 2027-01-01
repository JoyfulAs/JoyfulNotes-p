"""Installs the release APK on a running emulator and walks the main path, with screenshots."""
import base64
import io
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from PIL import Image

APP = "app.inkpdf"
os.makedirs("shots", exist_ok=True)


def adb(*args, check=True):
    return subprocess.run(["adb", *args], check=check, capture_output=True).stdout


def shot(name):
    with open(f"shots/{name}.png", "wb") as out:
        out.write(adb("exec-out", "screencap", "-p"))
    # Also a small copy in the log, for looking at the screens where the artifact cannot be fetched.
    small = io.BytesIO()
    picture = Image.open(f"shots/{name}.png").convert("RGB")
    picture.thumbnail((960, 960))  # keeps a sideways screen sideways
    picture.save(small, "JPEG", quality=55)
    print(f"IMG {name} {base64.b64encode(small.getvalue()).decode()}", flush=True)


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
    return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml")).iter("node"))


def find(label, wait=60, soft=False):
    end = time.time() + wait
    while time.time() < end:
        try:
            seen = nodes()
            # A slow emulator's home screen can raise "isn't responding" over the app under test.
            if any("Pixel Launcher isn't responding" == n.get("text") for n in seen):
                for n in seen:
                    if n.get("text") == "Wait":
                        x0, y0, x1, y1 = map(int, re.findall(r"\d+", n.get("bounds")))
                        adb("shell", "input", "tap", str((x0 + x1) // 2), str((y0 + y1) // 2))
                time.sleep(2)
                continue
            for node in seen:
                if label in (node.get("text"), node.get("content-desc")):
                    x0, y0, x1, y1 = map(int, re.findall(r"\d+", node.get("bounds")))
                    return (x0 + x1) // 2, (y0 + y1) // 2
        except ET.ParseError:
            pass
        time.sleep(1)
    if soft:
        return None
    shot("failed")
    fail(f"'{label}' never appeared")


def tap(label):
    x, y = find(label)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1)


def layout(name):
    """Screenshot, plus where every control sits, so the log shows the layout too."""
    shot(name)
    seen = [(n.get("text") or n.get("content-desc"), n.get("bounds")) for n in nodes()]
    print(f"LAYOUT {name}: " + " | ".join(f"{t} {b}" for t, b in seen if t))


def menu():
    """Opens the wheel of the three dots, then every tool from the paper tag under it."""
    tap("Menu")
    if find("More", wait=10, soft=True) is None:
        # Says which it was: the dots not answering at all, or only this once.
        print("MENU did not open on the first tap", flush=True)
        layout("menu-missed")
        tap("Menu")
        tap("More")
        fail("the menu needed a second tap")
    tap("More")


def red_ink(name):
    """Counts pen-coloured pixels where the test stroke is drawn."""
    shot(name)
    box = Image.open(f"shots/{name}.png").convert("RGB").crop((220, 870, 830, 1130))
    w, h = box.size
    pixels = box.load()
    found = [(x, y) for x in range(w) for y in range(h)
             for r, g, b in [pixels[x, y]] if r > 225 and 20 < g < 75 and 55 < b < 115]
    count = len(found)
    span = (min(p[0] for p in found) + 220, min(p[1] for p in found) + 870,
            max(p[0] for p in found) + 220, max(p[1] for p in found) + 870) if found else None
    print(f"INK {name}: {count} span {span}")
    return count, span


def tape_pixels(name):
    """Counts solid tape (highlighter yellow) where the test tape is drawn."""
    shot(name)
    box = Image.open(f"shots/{name}.png").convert("RGB").crop((220, 1360, 830, 1440))
    pixels = box.tobytes()
    count = sum(1 for i in range(0, len(pixels), 3)
                if pixels[i] > 240 and pixels[i + 1] > 220 and pixels[i + 2] < 170)
    print(f"TAPE {name}: {count}")
    return count


def expect(ok, why):
    if not ok:
        fail(why)


def fail(why):
    # Screenshots are attached to the run; this puts the same facts in the log.
    print("FOCUS:", adb("shell", "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'", check=False).decode())
    try:
        seen = [n.get("text") or n.get("content-desc") for n in nodes()]
        print("ON SCREEN:", [t for t in seen if t])
    except ET.ParseError:
        print("ON SCREEN: unreadable")
    log = adb("logcat", "-d", check=False).decode(errors="replace").splitlines()
    keep = [l for l in log if re.search(r"AndroidRuntime|app\.inkpdf|FATAL|ANR in| DEBUG ", l)]
    # A long trace pushes its own first lines, which name the error, out of the tail.
    for at, line in enumerate(log):
        if "FATAL EXCEPTION" in line or "Fatal signal" in line:
            print("CRASH:")
            print("\n".join(log[at:at + 30]))
            break
    print("APPLOG:")
    print("\n".join(keep[-80:]))
    sys.exit("SMOKE TEST FAILED: " + why)


def view(name):
    adb("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW",
        "-d", f"file:///sdcard/Download/{name}", "-t", "application/pdf", "-n", f"{APP}/.MainActivity")


def alive():
    log = adb("logcat", "-d").decode(errors="replace")
    if "FATAL EXCEPTION" in log or "Fatal signal" in log and APP in log:
        fail("the app crashed")


# A freshly booted emulator can show "not responding" boxes from system apps.
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
# Android's own "Viewing full screen" note would cover the app the first time.
adb("shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
def ink_low():
    """Pen-coloured pixels around a second test line lower on the page."""
    shot("0-upgrade")
    box = Image.open("shots/0-upgrade.png").convert("RGB").crop((220, 1180, 830, 1320))
    pixels = box.tobytes()
    return sum(1 for i in range(0, len(pixels), 3)
               if pixels[i] > 225 and 20 < pixels[i + 1] < 75 and 55 < pixels[i + 2] < 115)


def wait_ink_low(enough, wait=30):
    """Polls until the line is on screen: a slow emulator can take a while to render it."""
    end = time.time() + wait
    while True:
        count = ink_low()
        if count > enough or time.time() > end:
            return count
        time.sleep(1)


def start():
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")


def skip_tutorial_if_shown():
    """Keep the first-run tutorial intact while letting the smoke test reach the library."""
    if find("Skip", wait=12, soft=True) is not None:
        shot("first-run-tutorial")
        tap("Skip")


def walk_tutorial():
    """Goes through every page of the first-run tour, so a broken page fails the build."""
    titles = ["Meet JoyfulNotes", "Every book in its place", "Read your way", "Write like on paper",
              "Highlight and self-test", "Lists that add themselves up", "Change your mind", "More than ink", "Work with the words",
              "Never lose a page", "Shape the document", "Paper to PDF",
              "Your work stays yours", "Maths at hand", "You're ready"]
    for i, title in enumerate(titles):
        find(title)
        time.sleep(1)
        shot(f"tutorial-{i + 1:02}")
        print(f"TUTORIAL {i + 1}/{len(titles)}: {title}")
        tap("Get started" if i == len(titles) - 1 else "Next")


# Updating from the last release must keep the drawings.
if os.path.exists("old.apk"):
    adb("install", "-r", "old.apk")
    adb("push", "testdata/smoke.pdf", "/sdcard/Download/smoke.pdf")
    adb("shell", "appops", "set", APP, "MANAGE_EXTERNAL_STORAGE", "allow")
    view("smoke.pdf")
    find("/ 5")
    time.sleep(3)
    tap("Pen")
    adb("shell", "input", "swipe", "250", "1200", "800", "1300", "600")
    time.sleep(3)
    # Measure after a restart, like the check below: a fresh stroke may not be in a screenshot yet.
    adb("shell", "am", "force-stop", APP)
    start()
    tap("Resume")
    find("/ 5")
    before = wait_ink_low(800)
    print(f"UPGRADE old version drew {before}")
    expect(before > 800, "the old version did not show the test line")
    adb("shell", "am", "force-stop", APP)
    adb("install", "-r", "JoyfulNotes.apk")
    start()
    skip_tutorial_if_shown()
    tap("Resume")
    find("/ 5")
    after = wait_ink_low(before * 0.8)
    print(f"UPGRADE new version shows {after}")
    expect(after > before * 0.8, "the drawings did not survive the update")
    adb("shell", "pm", "clear", APP)

adb("install", "-r", "JoyfulNotes.apk")
adb("push", "testdata/smoke.pdf", "/sdcard/Download/smoke.pdf")
adb("push", "locked.pdf", "/sdcard/Download/locked.pdf")
adb("shell", "appops", "set", APP, "MANAGE_EXTERNAL_STORAGE", "allow")
adb("logcat", "-c")

adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
walk_tutorial()
find("Choose a PDF")
shot("1-start")

view("smoke.pdf")
find("/ 5")
time.sleep(3)
shot("2-open")

tap("Pen")
find("Pen style")
time.sleep(1)
expect(red_ink("3a-before")[0] < 100, "the test area is not clean before drawing")
adb("shell", "input", "swipe", "250", "900", "800", "1100", "600")
time.sleep(2)
drawn, span = red_ink("3b-ink")
expect(drawn > 800, "the pen line did not appear")
expect(b"front buffer drew" in adb("logcat", "-d", "-s", "JoyfulNotes"), "the front buffer never drew")
expect(span[2] > 740 and span[3] > 1060, "the pen line was cut short")
tap("Undo")
time.sleep(1)
expect(red_ink("3c-undone")[0] < 100, "undo did not remove the line")
tap("Redo")
time.sleep(1)
expect(red_ink("3d-redone")[0] > drawn * 0.8, "redo did not bring the line back")

# Tape hides what is under it, and a tap peels it back.
tap("Highlight")
tap("Highlight")
tap("Tape")
adb("shell", "input", "keyevent", "4")
time.sleep(1)
adb("shell", "input", "swipe", "250", "1365", "800", "1435", "600")
time.sleep(2)
taped = tape_pixels("3e-tape")
expect(taped > 8000, "the tape did not appear")
tap("Read")
adb("shell", "input", "tap", "525", "1400")
time.sleep(2)
expect(tape_pixels("3f-peeled") < taped * 0.2, "tapping the tape did not show what is behind it")
adb("shell", "input", "tap", "525", "1400")
time.sleep(2)
expect(tape_pixels("3g-covered") > taped * 0.8, "tapping again did not cover the answer")

tap("Search")
adb("shell", "input", "text", "zebra")
find("1/5")
time.sleep(2)
shot("4-search")
alive()

# Ink and place must survive the app being killed.
adb("shell", "am", "force-stop", APP)
adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
find("Continue reading")
time.sleep(3)
shot("5-library")
tap("Resume")
find("/ 5")
time.sleep(3)
expect(red_ink("6-reopened")[0] > drawn * 0.8, "the ink was not there after a restart")

# Removing a book keeps its ink for when the file is added again.
tap("Read")
adb("shell", "input", "keyevent", "4")
adb("shell", "input", "swipe", "540", "1700", "540", "700", "400")  # the cards above the list push it down
time.sleep(1)
tap("Book options")
tap("Remove from list")
find("Choose a PDF")
view("smoke.pdf")
find("/ 5")
time.sleep(3)
expect(red_ink("6a-added-again")[0] > drawn * 0.8, "removing the book lost its ink")

# Page edits: the ink must follow its page.
def editor():
    tap("Pages")
    tap("Edit pages")
    find("Close page controls")
    time.sleep(2)


def open_page(number):
    """Opens a page from the Pages sheet. The page thumbnails sit below the controls, so scroll to them."""
    tap("Pages")
    label = f"Page {number}"
    for _ in range(5):
        if find(label, wait=3, soft=True):
            tap(label)
            return
        adb("shell", "input", "swipe", "540", "1900", "540", "800", "350")
        time.sleep(1.5)
    fail(f"the '{label}' thumbnail never appeared in the Pages sheet")


def leave_editor():
    tap("Close page controls")
    time.sleep(3)


before_count, before_span = red_ink("7a-before-edit")
menu()
tap("Bookmark")
editor()
tap("Page 1")
tap("Turn right")
time.sleep(4)
tap("Turn left")
time.sleep(4)
leave_editor()
after_count, after_span = red_ink("7b-rotated-back")
expect(after_count > before_count * 0.8, "rotating and rotating back lost the ink")
expect(after_span and all(abs(a - b) < 15 for a, b in zip(after_span, before_span)), "the ink moved after rotating back")

editor()
tap("Page 1")
tap("Add page")
find("Page 1 / 6")
time.sleep(2)
# The arrows move the chosen page, and the choice goes with it.
tap("Page 2")
tap("Move page later")
find("Page 3 / 6")
time.sleep(3)
tap("Move page earlier")
find("Page 2 / 6")
time.sleep(3)
tap("Page 1")
leave_editor()
find("/ 6")
expect(red_ink("7c-blank-added")[0] > before_count * 0.8, "adding a page lost the ink")

editor()
# The new page is second. Select the original first page and confirm it cannot be deleted.
tap("Page 1")
delete_action = [n for n in nodes() if n.get("text") == "Delete"]
expect(not delete_action or all(n.get("enabled") == "false" for n in delete_action),
       "an original PDF page was incorrectly enabled for deletion")
# Select the second page (the one JoyfulNotes added) and delete it.
tap("Page 2")
delete_action = [n for n in nodes() if n.get("text") == "Delete"]
expect(bool(delete_action) and any(n.get("enabled") != "false" for n in delete_action),
       "a JoyfulNotes-added page was not enabled for deletion")
tap("Delete")
find("Confirm?")
layout("7d-confirm-page")
tap("Confirm?")
find("Page 2 / 5")
time.sleep(4)
leave_editor()
find("/ 5")
# Deleting the selected blank page advances to the next page; return to page 1 before
# checking that the original page's ink survived.
open_page(1)
time.sleep(3)
expect(red_ink("7d-deleted")[0] > before_count * 0.8, "deleting a page lost the ink")

# Hold page 1 and drop it on page 3: the page with the ink is now third and the view follows it.
editor()
x0, y0 = find("Page 1")
x1, y1 = find("Page 3")
adb("shell", "input", "draganddrop", str(x0), str(y0), str(x1), str(y1), "1500")
time.sleep(5)
find("Page 1")
leave_editor()
find("/ 5")
expect(red_ink("7e-moved")[0] > before_count * 0.8, "the ink did not follow its page when it was moved")

# The bookmark made on page 1 moved with it to page 3.
tap("Pages")
tap("Bookmarks")
find("Remove the bookmark of this page")
tap("Contents")
find("This file has no contents list.")
adb("shell", "input", "keyevent", "4")
time.sleep(1)

# Export asks what to keep and where to send it.
menu()
find("Export PDF")
layout("5b-menu")
tap("Export PDF")
find("Save to a folder")
find("Share")
tap("Cancel")

# Full screen hides the controls and the dot brings them back.
menu()
tap("Full screen")
find("Show controls")
time.sleep(2)
shot("6b-fullscreen")
tap("Show controls")
find("/ 5")

# Swipe view turns pages sideways.
tap("Switch between swipe and scroll view")
time.sleep(2)
for attempt in range(3):
    adb("shell", "input", "swipe", "900", "1200", "150", "1200", "300")
    if find("4", wait=10, soft=True):
        break
find("4")
time.sleep(1)
tap("Page number")
find("Go to page")
layout("8b-keypad")
tap("Key 1")
tap("Go")
# The button leaves after five seconds, so tap where it was found without looking again.
x, y = find("Back to page 4")
adb("shell", "input", "tap", str(x), str(y))
time.sleep(1)
alive()

adb("shell", "am", "force-stop", APP)
view("locked.pdf")
find("This PDF is locked. Enter the password.")
adb("shell", "input", "text", "secret")
time.sleep(1)
tap("Open")
find("/ 5")
time.sleep(3)
shot("7-locked")
alive()

# The About page and its tutorial.
menu()
tap("Settings")
find("AlSayedAzzam")
shot("8-about")
tap("Close about")
find("/ 5")
alive()
# The wheel of the three dots, a button kept outside, and the calculator window.
tap("Menu")
find("More")
layout("8c-wheel")
tap("More")
find("Color picker")
layout("8c-wheel-all")
x, y = find("Calculator")
adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "900")
tap("Keep outside")
adb("shell", "input", "keyevent", "4")
time.sleep(1)
tap("Calculator")
find("Close calculator")
layout("8d-calculator")
for key in ("7", "×", "8", "Equals"):
    tap(key)
find("Answer 56")
find("Copy result")
tap("AC")
for key in ("Fraction", "3", "Down", "4", "Equals"):
    tap(key)
find("Answer 0.75")
layout("8e-fraction")
# The power key on an empty line leaves a place for the number as well as for its power.
tap("AC")
tap("Power")
layout("8e-power-empty")
for key in ("5", "Right", "3", "Equals"):
    tap(key)
find("Answer 125")
for page in ("Graph", "Convert", "Solve", "Stats", "More", "Calc"):
    tap(f"Tab {page}")
    time.sleep(1)
    shot(f"8f-{page}")
# The simple keypad.
tap("Simple keys")
for key in ("AC", "7", "÷", "2", "Equals"):
    tap(key)
find("Answer 3.5")
layout("8f-simple")
# A power and a fraction must be whole on the small screen.
for key in ("AC", "5", "Power", "3"):
    tap(key)
layout("8f-simple-power")
tap("Equals")
find("Answer 125")
layout("8f-simple-answer")
# (Right, not Down: the small pad's 48 dp touch areas hide Down from the screen reader tree.)
for key in ("AC", "Fraction", "3", "Right", "4", "Equals"):
    tap(key)
find("Answer 0.75")
layout("8f-simple-fraction")
# Every key but the five left out, and no phone keyboard anywhere in the calculator.
for key in ("Fraction", "SHIFT", "CALC", "MODE", "Power"):
    find(key)
expect(not any(n.get("content-desc") in ("Integral", "Log of a base", "2nd") for n in nodes()), "a key that was to go is still there")
tap("MODE")
tap("Equations")
tap("c")
tap("Pad 5")
layout("8f-solve-keys")
tap("Tab Calc")
tap("All keys")
# Graph and Convert are typed with the calculator's own keys.
tap("Tab Graph")
tap("y = f(x)")
find("Pad 7")
layout("8f-graph-keys")
tap("Tab Convert")
tap("Pad 5")
layout("8f-convert-keys")
tap("Tab Calc")
# The smallest window still shows every key.
x, y = find("Resize calculator")
adb("shell", "input", "swipe", str(x), str(y), str(x - 700), str(y - 1600), "900")
time.sleep(1)
for key in ("Integral", "Fraction", "Equals", "0"):
    find(key)
layout("8f-smallest")
tap("Make larger")
tap("Make smaller")
x, y = find("Move calculator")
adb("shell", "input", "swipe", str(x), str(y), str(x), str(y - 300), "600")
time.sleep(1)
moved = y - find("Move calculator")[1]
expect(moved > 220, f"the calculator lagged behind the finger: {moved} of 300")
x, y = find("Resize calculator")
adb("shell", "input", "swipe", str(x), str(y), str(x - 80), str(y + 120), "600")
time.sleep(1)
layout("8g-moved-resized")
tap("Make larger")
expect(find("Close calculator")[0] < 1060, "the larger calculator ran off the screen")
layout("8h-larger")
tap("Make smaller")
tap("Minimize calculator")
find("/ 5")
layout("8i-minimized")
tap("Open the calculator again")
# Sideways, then on a screen the size of a tablet; the answer and the book must still be there.
adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
adb("shell", "settings", "put", "system", "user_rotation", "1")
time.sleep(4)
find("Close calculator")
layout("8j-sideways")
adb("shell", "settings", "put", "system", "user_rotation", "0")
time.sleep(3)
adb("shell", "wm", "size", "1600x2560")
adb("shell", "wm", "density", "320")
time.sleep(5)
find("Close calculator")
layout("8k-tablet")
tap("Dock to the side")
layout("8l-docked")
tap("Float")
adb("shell", "wm", "size", "reset")
adb("shell", "wm", "density", "reset")
time.sleep(5)
alive()
tap("Close calculator")
find("/ 5")
# Tabs stay away unless asked for.
expect(not any(n.get("content-desc") == "Close tab" for n in nodes()), "tabs showed although they are off")
# A phone can show two pages at once.
menu()
tap("Two pages")
find("1-2")
layout("8m-two-pages")
tap("Show one or two pages")
expect(not find("1-2", wait=3, soft=True), "two pages stayed on")
# On a tablet the second PDF floats from the start.
adb("shell", "wm", "size", "1600x2560")
adb("shell", "wm", "density", "320")
time.sleep(5)
menu()
tap("Second PDF")
find("smoke.pdf")
layout("8m-chooser")
tap("smoke.pdf")
find("Move second PDF")
layout("8m-floating")
x, y = find("Move second PDF")
adb("shell", "input", "swipe", str(x), str(y), str(x - 200), str(y + 300), "600")
time.sleep(1)
moved = find("Move second PDF")[1] - y
expect(moved > 220, f"the floating PDF did not follow the finger: {moved} of 300")
# Only one floating window at a time: the calculator asks first.
# (Checked after the drag: where the window first opens, it covers that button.)
tap("Calculator")
find("One floating window at a time")
layout("8m-one-floating")
tap("Cancel")
find("Move second PDF")
x, y = find("Resize second PDF")
adb("shell", "input", "swipe", str(x), str(y), str(x - 100), str(y - 200), "600")
tap("Next page of second PDF")
tap("See-through")
find("75%")
tap("Touch through")
layout("8n-through")
tap("Touch through")
tap("Minimize second PDF")
find("Open the second PDF again")
layout("8n-minimized")
tap("Open the second PDF again")
# The tools move into the window: the pen writes there, and undo takes it back.
tap("Use tools here")
find("The tools work on this file")
tap("Pen")
x, y = find("Move second PDF")
rx, ry = find("Resize second PDF")
adb("shell", "input", "swipe", str(rx - 450), str(ry - 350), str(rx - 150), str(ry - 200), "600")
time.sleep(1)
layout("8n-tools-here")
tap("Undo")
tap("Read")
# Back hands the tools to the page underneath before anything closes.
adb("shell", "input", "keyevent", "4")
time.sleep(2)
find("Use tools here")
tap("Use tools here")
tap("Done")
find("Use tools here")
layout("8o-handed-back")
tap("Close second PDF")
find("/ 5")
adb("shell", "wm", "size", "reset")
adb("shell", "wm", "density", "reset")
time.sleep(5)
alive()
# Holding the ruler offers to delete it.
print("STEP ruler", flush=True)
menu()
tap("Ruler")
print("STEP ruler on", flush=True)
x, y = find("Ruler angle")
adb("shell", "input", "swipe", str(x - 190), str(y), str(x - 190), str(y), "900")
tap("Delete ruler")
find("Confirm?")
layout("8p-confirm-ruler")
tap("Confirm?")
time.sleep(1)
expect(not find("Ruler angle", wait=3, soft=True), "the ruler was not deleted")
print("STEP ruler deleted", flush=True)
# The colour picker reads the page under the finger.
menu()
tap("Color picker")
find("Touch a colour on the page")
adb("shell", "input", "tap", "540", "1000")
find("Use as pen")
layout("8p-eyedropper")
tap("Use as highlighter")
# The picked colour (the white of the page) is now a choice of the highlighter and of the pen.
find("Bar color ffffff")
tap("Pen")
find("Bar color ffffff")
tap("Read")
alive()
# The options that give the page more room.
def scroll_to(label):
    for _ in range(6):
        if find(label, wait=3, soft=True):
            return
        adb("shell", "input", "swipe", "540", "1700", "540", "900", "400")
        time.sleep(1.5)
    fail(f"'{label}' is not in the settings")


tap("Pen")
time.sleep(1)
layout("9a-default")
find("Pen settings", wait=5)
menu()
tap("Settings")
scroll_to("Move earlier: Pen")
layout("9b-bar-preview")
for label in ("Hide the top bar (Back and Menu float in the corners)", "Short page bar (swipe and fit move to Menu)"):
    scroll_to(label)
    if label.startswith("Short page bar"):
        shot("9b-settings")
    tap(label)
# A phone keeps its tools at a side.
scroll_to("Left side")
shot("9b-tool-side")
tap("Close about")
find("Pen style")
time.sleep(2)
layout("9c-more-room")
tap("Pen style")
find("Fountain")
shot("9d-styles")
tap("Fountain")
tap("Line width")
find("Size 2", wait=15)
layout("9f-sizes")
adb("shell", "input", "keyevent", "4")
time.sleep(1)
# The settings sheet keeps a working copy of the pen bar at its head.
tap("Pen settings")
find("Customize the top bar", soft=True)
time.sleep(1)
shot("9g-preview")
# Arranging the bar keeps it right above the choices.
scroll_to("Customize the top bar")
tap("Customize the top bar")
find("Your bar, as it is now")
tap("Ruler")
time.sleep(1)
shot("9g-customize")
adb("shell", "input", "keyevent", "4")
time.sleep(1)
menu()
find("Swipe pages")
layout("9e-menu")
adb("shell", "input", "keyevent", "4")
alive()
# A note on dotted paper, and one more page at its end.
tap("Back")
tap("New note")
tap("Dots")
tap("Create")
find("/ 1")
time.sleep(3)
shot("10-dots-note")
# Typing straight onto the page.
tap("Type")
adb("shell", "input", "tap", "300", "700")
find("Finish writing")
time.sleep(2)
tap("Bold")
adb("shell", "input", "text", "zebra")
time.sleep(1)
layout("10c-typing")
tap("Fonts")
pick = find("Young Serif", wait=5, soft=True)
layout("10c-fonts")
if pick:
    tap("Young Serif")
else:
    tap("Fonts")  # the menu is its own window and may not be listed; shut it again
tap("Finish writing")
time.sleep(2)
shot("10d-typed")
alive()
tap("New page")
find("/ 2")
time.sleep(3)
shot("10b-new-page")
alive()
# The pages show four to a row.
tap("Pages")
find("Page 2")
layout("11-pages")
# Holding a page added here offers to delete it.
x, y = find("Page 2")
adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "900")
tap("Delete")
find("Confirm?")
layout("11b-confirm-grid")
adb("shell", "input", "keyevent", "4")  # closes the small menu, deleting nothing
time.sleep(1)
find("Page 2")
adb("shell", "input", "keyevent", "4")
time.sleep(1)
# Scanning is reached from PDF tools only, and opens the app's own camera.
tap("Back")
find("PDF tools")
expect(not find("Scan document", wait=3, soft=True), "the camera button is still on the home page")
layout("12-home")
tap("PDF tools")
tap("Scan to PDF")
allow = find("While using the app", wait=15, soft=True)
if allow:
    adb("shell", "input", "tap", str(allow[0]), str(allow[1]))
find("Take picture")
time.sleep(4)
shot("13-camera")
# The camera may already have taken a picture by itself.
if not find("Done", wait=3, soft=True):
    tap("Take picture")
tap("Done")
if find("Save PDF", wait=5, soft=True):
    tap("Crop")
    done = find("Done")
    height = int(re.findall(rb"\d+", adb("shell", "wm", "size"))[1])
    print(f"SCAN crop confirm button at y={done[1]} of {height}")
    expect(done[1] < height - 150, "the crop confirm button is under the system bar")
    layout("14-scan-crop")
    tap("Done")
    tap("Save PDF")
    # The camera can take a second picture on its own, so one page or two are both right.
    if not find("/ 1", wait=15, soft=True):
        find("/ 2")
    print("SCAN saved")
else:
    fail("the scanner did not reach the review screen")
alive()


def heavy(name):
    """A one-page PDF that is mostly one large picture, so compressing it has something to do."""
    Image.effect_noise((2400, 3200), 30).convert("RGB").save(f"{name}.pdf", quality=95, resolution=300)
    adb("push", f"{name}.pdf", f"/sdcard/Download/{name}.pdf")
    adb("shell", "am", "force-stop", APP)
    view(f"{name}.pdf")
    find("/ 1")
    time.sleep(3)
    menu()
    tap("Compress file")
    find("Recommended")
    layout(f"15-{name}-levels")
    tap("Compress")
    find("Keep compressed", wait=90)
    time.sleep(2)
    layout(f"15-{name}-result")


# Compress the open file and keep it under its own name, after asking twice.
heavy("keepme")
tap("Keep compressed")
find("Confirm?")
expect(not find("Save as a copy", wait=2, soft=True), "the other choice stayed beside Confirm?")
layout("15-keep-confirm")
tap("Confirm?")
if find("Compressed and saved", wait=20, soft=True):
    shot("15-saved-notice")
find("/ 1", wait=60)
time.sleep(3)
shot("15-kept")
alive()
# Or keep both.
heavy("copyme")
tap("Save as a copy")
find("Confirm?")
expect(not find("Keep compressed", wait=2, soft=True), "the other choice stayed beside Confirm?")
layout("15-copy-confirm")
tap("Confirm?")
find("/ 1", wait=60)
time.sleep(3)
tap("Back")
time.sleep(2)
layout("15-shelf")
names = [n.get("text") or n.get("content-desc") or "" for n in nodes()]
expect(any("(compressed)" in n for n in names), "the compressed copy is not on the shelf")
alive()
# PDF tools compress has the same pages: sizes in the list and the preview.
adb("shell", "appops", "set", APP, "MANAGE_EXTERNAL_STORAGE", "allow")
tap("PDF tools")
tap("Compress PDF")
find("keepme.pdf")
layout("15-tools-files")
tap("keepme.pdf")
find("Recommended")
layout("15-tools-levels")
tap("Compress")
# Changes collect in one place, are looked at, and are saved once.
find("Changes", wait=90)
layout("15-tools-result")
tap("Rotate")
find("Tap a page to turn it.")
tap("Turn all")
time.sleep(2)
layout("15-tools-rotate")
tap("Save the turns (1)")
find("Turned 1 page", wait=60)
time.sleep(2)
layout("15-tools-two")
tap("Preview")
find("Back to the changes", wait=30)
time.sleep(2)
layout("15-tools-preview")
tap("Back to the changes")
tap("Remove pages")
find("Tap the pages to delete.")
time.sleep(2)
layout("15-tools-delete")
tap("Close without saving")
tap("Save")
find("Same name, delete the old one")
layout("15-tools-save")
tap("Cancel")
tap("Back")
tap("Leave")
find("Compress PDF")
alive()
# Merging shows the joined pages first, and joins only on the button.
tap("Merge PDF")
tap("keepme.pdf")
tap("copyme.pdf")
tap("Continue (2)")
find("Merge preview")
find("Join (2 pages)")
time.sleep(3)
layout("16-merge-preview")
tap("Move down")
time.sleep(2)
layout("16-merge-moved")
tap("Join (2 pages)")
find("Joined 1 more", wait=60)
time.sleep(2)
layout("16-merge-done")
tap("Back")
tap("Leave")
find("Compress PDF")
alive()
adb("shell", "input", "keyevent", "4")
time.sleep(1)
# A structured note: records, the grid, sorting, filtering, deleting and undoing, columns, pages.
def put(label, words):
    tap(label)
    adb("shell", "input", "text", words)
    time.sleep(1)


def hide_keys():
    if b"mInputShown=true" in adb("shell", "dumpsys", "input_method"):
        adb("shell", "input", "keyevent", "4")
        time.sleep(1)


def top(label):
    return find(label)[1]


tap("New note")
tap("Table")
tap("Create")
# The walk-through greets the first table.
tap("Close the walk-through")
# It starts with a few empty rows, ready to be filled in.
find("Row 3")
for number, (name, note) in enumerate((("pear", "green"), ("apple", "red")), 1):
    tap(f"Row {number}")
    put("Name", name)
    put("Notes", note)
    hide_keys()
    tap("Done")
find("pear")
find("apple")
layout("17-table-list")
tap("Table")
find("Column Name")
layout("17-table-grid")
# Holding the table offers its colour.
x, y = find("Column Name")
adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "900")
tap("Teal")
tap("Done")
layout("17-table-teal")
tap("Column Name")
tap("Order: A to Z, small first")
expect(top("Name, row 2") < top("Name, row 1"), "sorting did not move apple above pear")
layout("17-table-sorted")
tap("Column Name")
tap("Show only…")
tap("apple")
expect(not find("pear", wait=3, soft=True), "the filter still shows pear")
tap("Remove Name: apple")
find("pear")
tap("Row 1")
tap("Delete")
tap("Confirm?")
expect(not find("pear", wait=3, soft=True), "the deleted row is still there")
tap("Undo")
find("pear")
tap("Add column")
put("Column title", "Qty")
hide_keys()
tap("Number")
tap("Save")
find("Column Qty")
tap("Qty, row 1")
adb("shell", "input", "text", "12")
time.sleep(1)
hide_keys()
find("12")
layout("17-table-number")
tap("Table options")
tap("Group together by…")
tap("Name")
layout("17-table-groups")
tap("Back to editing")
tap("Share or print")
tap("See the pages first")
find("Page 1", wait=30)
layout("17-table-preview")
tap("Page 1")
layout("17-table-preview-near")
tap("Page 1")
tap("Share or print")
layout("17-table-share")
adb("shell", "input", "keyevent", "4")
time.sleep(1)
# Closed and started again, it is all still there.
tap("Back to your books")
time.sleep(3)
layout("17-shelf")
adb("shell", "am", "force-stop", APP)
start()
tap("Resume")
find("Page 1", wait=60)
tap("Table")
find("Column Qty")
find("pear")
find("12")
alive()
# Right to left.
tap("Back to your books")
tap("More")
tap("عربي")
tap("استئناف")
find("العمود Name")
layout("17-table-arabic-grid")
tap("بطاقات")
layout("17-table-arabic-list")
tap("مشاركة أو طباعة")
tap("عاين الصفحات أولاً")
find("صفحة 1", wait=30)
layout("17-table-arabic-preview")
tap("العودة إلى كتبك")
# A table made in Arabic: its names, its title and the printed page run right to left.
tap("ملاحظة")
tap("جدول")
tap("مصروفات")
tap("إنشاء")
find("صف 1")
layout("17-table-arabic-starter")
tap("مشاركة أو طباعة")
tap("عاين الصفحات أولاً")
find("صفحة 1", wait=30)
tap("صفحة 1")
layout("17-table-arabic-new")
tap("العودة إلى كتبك")
tap("المزيد")
tap("English")
time.sleep(1)
# The same main screens in the dark, to look at.
adb("shell", "cmd", "uimode", "night", "yes")
adb("shell", "am", "force-stop", APP)
view("smoke.pdf")
find("/ 5")
time.sleep(3)
layout("16-dark-reader")
menu()
layout("16-dark-wheel")
adb("shell", "input", "keyevent", "4")
time.sleep(1)
tap("Back")
time.sleep(2)
layout("16-dark-home")
adb("shell", "cmd", "uimode", "night", "no")

alive()
print("SMOKE TEST PASSED")
