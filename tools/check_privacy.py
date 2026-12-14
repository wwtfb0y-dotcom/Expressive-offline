"""Run directly, or supply the AGP merged release manifest and optionally the R8 APK."""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from zipfile import ZipFile

if not __debug__:
    sys.exit("Privacy assertions require Python without -O")

root = Path(__file__).resolve().parents[1]
main = root / "app/src/main"
a = "{http://schemas.android.com/apk/res/android}"
t = "{http://schemas.android.com/tools}"
package = "com.expressive.offline.keyboard"
signature_permission = package + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
merged = len(sys.argv) > 1
manifest = ET.parse(sys.argv[1] if merged else main / "AndroidManifest.xml")
app = manifest.find("application")
assert app.get(a + "allowBackup") == "false"
assert app.get(a + "usesCleartextTraffic") == "false"
assert app.get(a + "fullBackupContent") == "@xml/backup_rules"
assert app.get(a + "dataExtractionRules") == "@xml/data_extraction_rules"
if merged:
    assert manifest.getroot().get("package") == package
    for permission in manifest.findall("permission"):
        assert permission.get(a + "name") == signature_permission
        assert permission.get(a + "protectionLevel") == "signature"
else:
    removed = {p.get(a + "name") for p in manifest.findall("uses-permission") if p.get(t + "node") == "remove"}
    assert {"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"} <= removed

allowed = {"android.permission.VIBRATE", signature_permission}
permissions = {p.get(a + "name") for p in manifest.getroot() if p.tag.startswith("uses-permission")
               and (merged or p.get(t + "node") != "remove")}
assert permissions <= allowed, permissions - allowed
ime = "com.expressive.keyboard.ComposeKeyboardService"
activity = "com.expressive.keyboard.MainActivity"
exported = {n.get(a + "name") for n in app if n.get(a + "exported") == "true"}
assert exported == {ime, activity}, exported
for node in app:
    if node.get(t + "node") == "remove" and not merged:
        continue
    if node.tag == "service":
        assert node.get(a + "name") == ime
        assert node.get(a + "permission") == "android.permission.BIND_INPUT_METHOD"
    if merged and node.tag in {"provider", "receiver", "activity-alias"}:
        assert node.get(a + "exported") == "false"
    if merged:
        assert not any("EmojiCompatInitializer" in entry.get(a + "name", "") for entry in node)
assert ET.parse(main / "res/xml/method.xml").getroot().get(a + "supportsInlineSuggestions") == "false"

domains = set("root file database sharedpref external device_root device_file device_database device_sharedpref".split())
legacy = ET.parse(main / "res/xml/backup_rules.xml").getroot()
modern = ET.parse(main / "res/xml/data_extraction_rules.xml")
for rule in [legacy, modern.find("cloud-backup"), modern.find("device-transfer")]:
    assert {e.get("domain") for e in rule.findall("exclude") if e.get("path") == "."} == domains
    assert rule.find("include") is None

banned = re.compile(
    r'java\.net\.|javax\.net\.|okhttp|retrofit|android\.webkit|ClassLoader|SocketChannel|LocalSocket|'
    r'SpeechRecognizer|SpellCheckerSession|ClipboardManager|LocalClipboard|setPrimaryClip|getPrimaryClip|'
    r'getTextBeforeCursor|getTextAfterCursor|getSelectedText|getExtractedText|getSurroundingText|'
    r'getInitialText|getInitialSelectedText|TextToSpeech|ACTION_SEND|ACTION_VIEW|sendBroadcast|bindService|'
    r'android\.util\.Log|\bLog\.[dewiv]\(|printStackTrace|\bprint(?:ln)?\(|'
    r'SQLiteDatabase|putString|ObjectOutputStream|System\.load|FileOutputStream|openFileOutput|writeText|'
    r'firebase|Crashlytics|TextServicesManager|UserDictionary|commitContent|performPrivateCommand')
for source in main.rglob("*"):
    if source.suffix not in {".kt", ".java", ".c", ".cpp"}:
        continue
    content = source.read_text()
    hit = banned.search(content)
    assert hit is None, (source.name, hit.group() if hit else "")
    if "InputConnection" in content:
        assert source.name == "KeyboardService.kt", source.name
    if "getSharedPreferences" in content or ".edit()" in content:
        assert source.name == "KeyboardSettings.kt", source.name
        assert re.findall(r'\.putInt\(([^)]*)\)', content) == [
            "option.name, index", "option.name, value", '"slot$slot.${option.name}", value']
        assert not re.search(r'\.put(?:Float|Long|Boolean)\(', content)
    if re.search(r'\bFile\(|writeBytes|cacheDir|filesDir', content):
        assert source.name in {"KeySounds.kt", "LocalFiles.kt"}, source.name
    if "contentResolver" in content or "putExtra" in content or "noBackupFilesDir" in content:
        assert source.name == "LocalFiles.kt", source.name
        assert re.findall(r'putExtra\((.*)\)', content) == [
            "Intent.EXTRA_LOCAL_ONLY, true", 'Intent.EXTRA_TITLE, "Expressive-Offline.json"']
        assert content.count("checkDocument(uri)") == 2
        assert content.count("contentResolver") == 2
        assert "ThemeFormat.encode(values).toByteArray()" in content
    if source.name in {"LocalFiles.kt", "ThemeFormat.kt", "Skins.kt", "KeyboardSettings.kt", "MainActivity.kt"}:
        assert not re.search(r"currentInput|EditorTyping|Clipboard|InputMethodService|setComposingText", content)
    if "LocalFiles(" in content:
        assert source.name in {"LocalFiles.kt", "MainActivity.kt", "KeyboardUi.kt"}
    if source.name == "KeyboardUi.kt":
        assert "LocalFiles(context).loadBackground()" in content and "contentResolver" not in content
    if "Intent(" in content:
        assert source.name in {"KeyboardService.kt", "MainActivity.kt", "LocalFiles.kt"}, source.name
for path in main.rglob("*"):
    assert path.suffix.lower() not in {".js", ".dex", ".jar", ".wasm", ".so", ".onnx"}, path
print("Privacy checks passed:", "merged manifest" if merged else "source manifest", "and application sources")

if len(sys.argv) > 2:
    # Descriptor and symbol checks on shrunk bytecode. These cannot prove reachability.
    forbidden = re.compile(
        rb'L(?:java/net/|javax/net/|okhttp3/|android/webkit/WebView|android/net/LocalSocket|'
        rb'java/nio/channels/\w*SocketChannel|dalvik/system/\w*DexClassLoader|android/view/textservice/SpellCheckerSession)'
        # Compose checks MIME type via getPrimaryClipDescription. Match exact DEX string names.
        rb'|(?:getPrimaryClip|setPrimaryClip|getTextBeforeCursor|getTextAfterCursor|getSurroundingText|getExtractedText)\x00')
    with ZipFile(sys.argv[2]) as apk:
        assert "classes.dex" in apk.namelist()
        for name in apk.namelist():
            assert not name.lower().endswith((".js", ".jar", ".wasm", ".onnx")), name
            if name.endswith(".so"):
                assert name.endswith("/libandroidx.graphics.path.so"), name
            if name.endswith(".dex"):
                hit = forbidden.search(apk.read(name))
                assert hit is None, (name, hit.group() if hit else "")
    print("Release APK asset and DEX checks passed")
