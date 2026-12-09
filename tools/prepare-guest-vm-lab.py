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


def prepare(upstream, launcher_manifest):
    module = upstream / "qube-android-lib"
    frontend = upstream / "qube-android-app" / "src/main"
    preset = module / "src/main/java/com/max2idea/android/qube/machine/DriveBridgeLabPreset.java"
    source = preset.read_text()
    old_package = '"com.qubevm.main.lab".equals(c.getPackageName())'
    if source.count(old_package) != 1:
        raise ValueError("Expected the pinned ARM64 lab preset")
    preset.write_text(source.replace(old_package, '"com.drivebridge.launcher.guestvmlab".equals(c.getPackageName())'))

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
