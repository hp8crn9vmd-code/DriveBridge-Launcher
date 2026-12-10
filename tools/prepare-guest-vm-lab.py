#!/usr/bin/env python3
"""Prepare an opt-in Launcher module from the verified QubeVM lab sources."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET


ANDROID = "http://schemas.android.com/apk/res/android"
TOOLS = "http://schemas.android.com/tools"
ET.register_namespace("android", ANDROID)
ET.register_namespace("tools", TOOLS)


def android(name):
    return f"{{{ANDROID}}}{name}"


def replace_once(source, before, after):
    if source.count(before) != 1:
        raise ValueError("Unexpected pinned source at: " + before.splitlines()[0])
    return source.replace(before, after, 1)


def add_document_import(preset, java):
    source = replace_once(preset.read_text(), "import android.os.Environment;", "import android.net.Uri;")
    start = source.index("    private static void verifyArchive(")
    end = source.index("    private static ZipEntry diskEntry(", start)
    source = source[:start] + source[end:]
    start = source.index("    private static void importDisks(")
    end = source.index("    private static File copyVerified(", start)
    source = source[:start] + """    private static void importDisks(Context context, Uri document, File diskA, File diskB) throws Exception {
        File archive = new File(diskA.getParentFile(), "android17-import.zip");
        try {
            try (InputStream selected = context.getContentResolver().openInputStream(document)) {
                if (selected == null) throw new IllegalStateException("Unable to read the selected archive");
                copyVerified(selected, archive, ARCHIVE_BYTES, ARCHIVE_SHA);
            }
            try (ZipFile zip = new ZipFile(archive)) {
                ZipEntry a = diskEntry(zip, "vda.qcow2", DISK_A_BYTES);
                ZipEntry b = diskEntry(zip, "vdb.qcow2", DISK_B_BYTES);
                try (InputStream stream = zip.getInputStream(a)) {
                    copyVerified(stream, diskA, DISK_A_BYTES, DISK_A_SHA);
                }
                try (InputStream stream = zip.getInputStream(b)) {
                    copyVerified(stream, diskB, DISK_B_BYTES, DISK_B_SHA);
                }
            }
        } finally {
            if (archive.exists() && !archive.delete()) {
                throw new IllegalStateException("Unable to remove the staged archive");
            }
        }
    }

""" + source[end:]
    source = replace_once(source, "void prepare(Context c) throws Exception",
                          "void prepare(Context c, Uri document) throws Exception")
    source = replace_once(
        source,
        '        if (!Environment.isExternalStorageManager()) throw new IllegalStateException("Storage consent required");',
        '        if (document == null || !"content".equals(document.getScheme()))\n'
        '            throw new IllegalStateException("Select the Android 17 archive from the file picker");',
    )
    source = replace_once(
        source,
        '        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);\n'
        '        File input = new File(downloads, "DriveBridge-Android17-ARM64");\n',
        "",
    )
    # Bring up the complete guest with more headroom before measuring a smaller configuration.
    for before, after in (
        ("machine.setMemory(2048);", "machine.setMemory(4096);"),
        ("machine.setCpuNum(2);", "machine.setCpuNum(4);"),
        ("saved.getMemory() != 2048", "saved.getMemory() != 4096"),
        ("saved.getCpuNum() != 2", "saved.getCpuNum() != 4"),
    ):
        source = replace_once(source, before, after)
    source = replace_once(source, "    public static synchronized void prepare(Context c, Uri document)",
        """    public static boolean isPreparedWorkspace(Context context, Machine machine) {
        if (!isAvailable(context) || machine == null || !NAME.equals(machine.getName())) return false;
        File work = new File(context.getFilesDir(), "drivebridge-arm64-guest");
        File diskA = new File(work, "vda.qcow2");
        File diskB = new File(work, "vdb.qcow2");
        String extra = machine.getExtraParams();
        String shared = machine.getSharedFolderPath();
        return diskA.isFile() && diskB.isFile()
                && diskA.getAbsolutePath().equals(machine.getHdaImagePath())
                && diskB.getAbsolutePath().equals(machine.getHdbImagePath())
                && "aarch64".equals(machine.getArch()) && machine.getEnableKVM() == 0
                && machine.getRenderer() == 0 && machine.getEnableVNC() == 0
                && "None".equals(machine.getNetwork())
                && (shared == null || shared.trim().isEmpty())
                && (extra == null || extra.trim().isEmpty());
    }

    public static synchronized void prepare(Context c, Uri document)""")
    preset.write_text(replace_once(source, "importDisks(downloads, input, diskA, diskB);",
                                   "importDisks(c, document, diskA, diskB);"))

    activity = java / "main/QubeActivity.java"
    source = activity.read_text()
    start = source.index("        if (item.getItemId() == com.max2idea.android.qube.machine.DriveBridgeLabPreset.MENU_ID")
    end = source.index("        super.onOptionsItemSelected(item);", start)
    source = source[:start] + """        if (item.getItemId() == com.max2idea.android.qube.machine.DriveBridgeLabPreset.MENU_ID
                && com.max2idea.android.qube.machine.DriveBridgeLabPreset.isAvailable(this)) {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            picker.addCategory(Intent.CATEGORY_OPENABLE);
            picker.setType("*/*");
            picker.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/octet-stream"});
            picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(picker, 0x4442);
            return true;
        }

""" + source[end:]
    source = replace_once(
        source,
        "        handleActivityResult(requestCode, resultCode, data);",
        """        if (requestCode == 0x4442) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri document = data.getData();
                new Thread(() -> {
                    try {
                        com.max2idea.android.qube.machine.DriveBridgeLabPreset.prepare(this, document);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            populateMachines(com.max2idea.android.qube.machine.DriveBridgeLabPreset.NAME);
                            new MaterialAlertDialogBuilder(this)
                                    .setTitle("Android 17 ready")
                                    .setMessage("The verified guest disks are ready.")
                                    .setPositiveButton("Open Android 17", (dialog, which) -> {
                                        openWorkspaceWhenReady = true;
                                        startPreparedWorkspace();
                                    })
                                    .setNegativeButton("Later", null).show();
                        });
                    } catch (Exception failure) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            new MaterialAlertDialogBuilder(this)
                                    .setTitle("Android 17 import failed")
                                    .setMessage(failure.getMessage())
                                    .setPositiveButton(android.R.string.ok, null).show();
                        });
                    }
                }, "launcher-guest-import").start();
            }
            return;
        }
        handleActivityResult(requestCode, resultCode, data);""",
    )
    source = replace_once(source, "import com.max2idea.android.qube.machine.ArchDefinitions;",
        """import com.max2idea.android.qube.machine.ArchDefinitions;
import com.max2idea.android.qube.machine.DriveBridgeLabPreset;""")
    source = replace_once(source, "    private boolean machineLoaded;",
        "    private boolean machineLoaded;\n    private boolean openWorkspaceWhenReady;")
    source = replace_once(source, "        createListeners();\n        populateAttributesUI();\n        checkFirstLaunch();",
        """        createListeners();
        Intent launch = getIntent();
        openWorkspaceWhenReady = savedInstanceState == null && launch != null
                && Intent.ACTION_MAIN.equals(launch.getAction()) && launch.hasCategory(Intent.CATEGORY_LAUNCHER)
                && DriveBridgeLabPreset.isAvailable(this);
        populateAttributesUI();
        checkFirstLaunch();""")
    source = replace_once(source, """                        if (machineValue != null)
                            SpinnerAdapter.setDiskAdapterValue(mMachine, machineValue);""",
        """                        if (machineValue != null) {
                            SpinnerAdapter.setDiskAdapterValue(mMachine, machineValue);
                        } else if (openWorkspaceWhenReady) {
                            if (machinesDB.contains(DriveBridgeLabPreset.NAME)) {
                                SpinnerAdapter.setDiskAdapterValue(mMachine, DriveBridgeLabPreset.NAME);
                            } else {
                                openWorkspaceWhenReady = false;
                            }
                        }""")
    source = replace_once(source, """        machineLoaded = false;
        mMachine.setEnabled(!MachineController.getInstance().isRunning());""",
        """        machineLoaded = false;
        mMachine.setEnabled(!MachineController.getInstance().isRunning());
        startPreparedWorkspace();""")
    source = replace_once(source, "    private void onStartButton() {",
        """    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) startPreparedWorkspace();
    }

    private void startPreparedWorkspace() {
        if (!openWorkspaceWhenReady || machineLoaded || !hasWindowFocus() || isFinishing() || isDestroyed()
                || !mStart.isEnabled() || MachineController.getInstance().isRunning()
                || !DriveBridgeLabPreset.NAME.equals(mMachine.getSelectedItem())
                || !DriveBridgeLabPreset.isPreparedWorkspace(this, getMachine())) return;
        openWorkspaceWhenReady = false;
        mStart.performClick();
    }

    private void onStartButton() {""")
    source = replace_once(source, "        checkUpdate();\n", "")
    activity.write_text(replace_once(source, "    private void checkStoragePermission() {",
        """    private void checkStoragePermission() {
        if (com.max2idea.android.qube.machine.DriveBridgeLabPreset.isAvailable(this)) return;"""))

    application = java / "main/QubeApplication.java"
    application.write_text(replace_once(application.read_text(),
        "Config.storagedir = Environment.getExternalStorageDirectory().toString();",
        "Config.storagedir = getFilesDir().getAbsolutePath();"))
    logger = java / "log/Logger.java"
    logger.write_text(replace_once(logger.read_text(),
        'new File(Environment.getExternalStorageDirectory(), Config.APP_NAME + "/logs")',
        'new File(context.getFilesDir(), "guest-logs")'))


def prepare(upstream, launcher_manifest):
    module = upstream / "qube-android-lib"
    frontend = upstream / "qube-android-app" / "src/main"
    preset = module / "src/main/java/com/max2idea/android/qube/machine/DriveBridgeLabPreset.java"
    source = preset.read_text()
    old_package = '"com.qubevm.main.lab".equals(c.getPackageName())'
    if source.count(old_package) != 1:
        raise ValueError("Expected the pinned ARM64 lab preset")
    preset.write_text(source.replace(old_package, '"com.drivebridge.launcher.guestvmlab".equals(c.getPackageName())'))
    java = module / "src/main/java/com/max2idea/android/qube"
    add_document_import(preset, java)

    library_manifest = module / "src/main/AndroidManifest.xml"
    source = replace_once(library_manifest.read_text(),
                          '    <uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE" />\n', "")
    library_manifest.write_text(replace_once(source, '\n        android:requestLegacyExternalStorage="true"', ""))

    library_build = module / "build.gradle"
    source = library_build.read_text()
    old_plugin = "apply plugin: 'com.android.library'"
    old_ndk = "ndkVersion = rootProject.ext.ndkVersion"
    if source.count(old_plugin) != 1 or source.count(old_ndk) != 1:
        raise ValueError("Unexpected upstream library build configuration")
    source = source.replace(old_plugin, "plugins { id 'com.android.library' }")
    source = source.replace(old_ndk, "ndkVersion = '30.0.16248370'")
    library_build.write_text(source + """
android {
    sourceSets {
        main {
            java.srcDir '../qube-android-app/src/main/java'
            assets.srcDir '../qube-android-app/src/main/assets'
            jniLibs.srcDir '../qube-android-app/src/main/jniLibs'
        }
    }
}
""")

    manifest = ET.parse(launcher_manifest)
    application = manifest.getroot().find("application")
    application.set(f"{{{TOOLS}}}replace", "android:icon,android:theme")
    phone_settings = next(activity for activity in application.findall("activity")
                          if activity.get(android("name")) == ".PhoneSettingsActivity")
    phone_entry = next(f for f in phone_settings.findall("intent-filter")
                       if any(c.get(android("name")) == "android.intent.category.LAUNCHER"
                              for c in f.findall("category")))
    upstream_app = ET.parse(frontend / "AndroidManifest.xml").getroot().find("application")
    vm_entry = next(activity for activity in upstream_app.findall("activity")
                    if activity.get(android("name")) == "com.qubevm.main.QubeEmuActivity")
    vm_entry.set(android("label"), "@string/app_name")
    phone_settings.remove(phone_entry)
    application.append(vm_entry)
    manifest.write(module / "launcher-manifest.xml", encoding="utf-8", xml_declaration=True)


if __name__ == "__main__":
    prepare(Path(sys.argv[1]), Path(sys.argv[2]))
