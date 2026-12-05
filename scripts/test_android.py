import hashlib
import json
import os
import shutil
import subprocess
import sys
import tarfile
import tempfile
import unittest
from pathlib import Path


class AndroidScriptTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="musichub test ")
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        (self.root / "scripts").mkdir()
        shutil.copy(Path(__file__).with_name("android.sh"), self.root / "scripts")
        shutil.copy(Path(__file__).parents[1] / "Makefile", self.root)
        self.sdk = self.root / "sdk"
        self.jdk = self.root / "jdk"
        self.log = self.root / "calls"
        self.home = self.root / "home"
        self.home.mkdir()
        self.gradle_home = self.home / ".gradle"
        self.unity = self.root / "Unity Editors"
        self.studio = self.root / "Android Studio"
        self.env = dict(os.environ, JAVA_HOME=str(self.jdk), ANDROID_HOME=str(self.sdk),
                        HOME=str(self.home), GRADLE_USER_HOME=str(self.gradle_home),
                        UNITY_EDITOR_ROOT=str(self.unity), ANDROID_STUDIO_HOME=str(self.studio),
                        CALLS=str(self.log), DEVICES="phone\tdevice", STATE="device", START="Status: ok",
                        GRADLE_EXIT="0", INSTALL_EXIT="0")
        for key in ("ANDROID_SERIAL", "ANDROID_SDK_ROOT", "ACCEPT_ANDROID_LICENSES", "MUSICHUB_LIVE_QUERY",
                    "OFFLINE", "GRADLE_HOME", "UNITY_ANDROID_PLAYER", "ADB", "APK", "XDG_CACHE_HOME"):
            self.env.pop(key, None)
        self.write(self.jdk / "release", 'JAVA_VERSION="17.0.19"\n')
        self.write(self.jdk / "bin/javac", "#!/bin/sh\nexit 0\n", True)
        self.write(self.jdk / "bin/java", "#!/bin/sh\nexit 0\n", True)
        self.write(self.root / "gradlew", '#!/bin/sh\nprintf "gradle %s\\n" "$*" >> "$CALLS"\nexit "$GRADLE_EXIT"\n', True)
        self.adb_body = '''#!/bin/sh
printf 'adb %s\\n' "$*" >> "$CALLS"
if [ "$1" = devices ]; then printf 'List of devices attached\\n%b\\n' "$DEVICES"; exit 0; fi
case "$3" in
    get-state) printf '%s\\n' "$STATE" ;;
    install) exit "$INSTALL_EXIT" ;;
    shell) printf '%s\\n' "$START" ;;
esac
'''
        # Isolate tests from the host toolchain and network.
        self.bin = self.root / "bin"
        self.bin.mkdir()
        for command in ("bash", "make", "dirname", "grep", "sed", "head", "awk", "mkdir", "mktemp",
                        "rm", "mv", "cp", "tar", "gzip", "unzip", "sha256sum", "shasum", "yes", "touch"):
            executable = shutil.which(command)
            if executable:
                (self.bin / command).symlink_to(executable)
        (self.bin / "python3").symlink_to(sys.executable)
        self.write(self.bin / "uname", '#!/bin/sh\ncase "$1" in -s) echo Linux ;; -m) echo x86_64 ;; esac\n', True)
        self.write(self.bin / "java", '#!/bin/sh\necho "    java.home = /nonexistent" >&2\n', True)
        self.write(self.bin / "curl", '#!/bin/sh\necho "unexpected curl" >> "$CALLS"\nexit 99\n', True)
        self.env["PATH"] = str(self.bin)
        self.install_fake_sdk()
        self.write(self.root / "gradle/wrapper/gradle-wrapper.properties",
                   "distributionUrl=https\\://services.gradle.org/distributions/gradle-8.13-bin.zip\n")
        self.write(self.root / "app/build/outputs/apk/debug/app-debug.apk", "fixture")

    def write(self, path, body, executable=False):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(body)
        if executable:
            path.chmod(0o755)

    def install_fake_sdk(self, root=None):
        root = root or self.sdk
        self.write(root / "platform-tools/adb", self.adb_body, True)
        self.write(root / "platforms/android-36.1/android.jar", "")
        self.write(root / "build-tools/35.0.0/aapt2", "#!/bin/sh\n", True)

    def run_make(self, target, success=True, **env):
        result = subprocess.run(["make", target], cwd=self.root, env=dict(self.env, **env),
                                text=True, capture_output=True, timeout=10)
        self.assertEqual(result.returncode == 0, success, result.stdout + result.stderr)
        return result.stdout + result.stderr, self.log.read_text() if self.log.exists() else ""

    def test_run(self):
        _, log = self.run_make("run")
        self.assertEqual(log.splitlines(), ["adb devices", "adb -s phone get-state",
            "gradle :core:test :extractor:test :app:testDebugUnitTest :app:assembleDebug",
            "adb -s phone install -r app/build/outputs/apk/debug/app-debug.apk",
            "adb -s phone shell am start -W -n com.musichub/.MainActivity"])

    def test_setup(self):
        _, log = self.run_make("setup")
        self.assertEqual(log, "gradle --version\n")

    def test_check(self):
        _, log = self.run_make("check")
        self.assertIn(":app:lintDebug :app:assembleDebug", log)
        self.assertNotIn("adb ", log)

    def test_no_device(self):
        message, log = self.run_make("run", False, DEVICES="")
        self.assertIn("Connect and authorize", message)
        self.assertNotIn("gradle", log)

    def test_multiple_devices(self):
        _, log = self.run_make("run", False, DEVICES="phone\tdevice\nother\tdevice")
        self.assertNotIn("gradle", log)

    def test_selected_device(self):
        _, log = self.run_make("device-test", ANDROID_SERIAL="other")
        self.assertEqual(log, "adb -s other get-state\ngradle :app:connectedDebugAndroidTest\n")

    def test_unauthorized(self):
        _, log = self.run_make("run", False, ANDROID_SERIAL="phone", STATE="unauthorized")
        self.assertNotIn("gradle", log)

    def test_failed_build_stops_install(self):
        _, log = self.run_make("run", False, GRADLE_EXIT="1")
        self.assertNotIn(" install ", log)

    def test_failed_install_stops_launch(self):
        _, log = self.run_make("run", False, INSTALL_EXIT="1")
        self.assertNotIn("shell am", log)

    def test_failed_launch(self):
        message, _ = self.run_make("run", False, START="Error: activity missing")
        self.assertIn("Activity did not start", message)

    def test_sdk_install(self):
        (self.sdk / "platforms/android-36.1/android.jar").unlink()
        self.write(self.sdk / "cmdline-tools/latest/bin/sdkmanager", '''#!/bin/sh
printf 'sdkmanager %s\\n' "$*" >> "$CALLS"
touch "$ANDROID_HOME/platforms/android-36.1/android.jar"
''', True)
        _, log = self.run_make("setup")
        self.assertIn("--install platforms;android-36.1", log)
        self.assertNotIn("--install platform-tools", log)
        self.assertNotIn("build-tools;35.0.0", log)
        self.assertTrue(log.endswith("gradle --version\n"))

    def test_missing_sdk_fails(self):
        (self.sdk / "platforms/android-36.1/android.jar").unlink()
        self.write(self.sdk / "cmdline-tools/latest/bin/sdkmanager", "#!/bin/sh\nexit 0\n", True)
        message, log = self.run_make("setup", False)
        self.assertIn("SDK packages are missing", message)
        self.assertNotIn("gradle", log)

    def test_sdk_conflict(self):
        self.write(self.root / "local.properties", "sdk.dir=/wrong/path\n")
        message, log = self.run_make("setup", False)
        self.assertIn("conflicts", message)
        self.assertEqual(log, "")

    def test_sdk_checksum_mismatch(self):
        (self.sdk / "platforms/android-36.1/android.jar").unlink()
        mock = self.root / "bin"
        self.write(mock / "curl", '#!/bin/sh\nfor arg; do last="$arg"; done\nprintf bad > "$last"\n', True)
        message, log = self.run_make("setup", False, PATH=str(mock) + os.pathsep + self.env["PATH"])
        self.assertIn("SHA-256 mismatch", message)
        self.assertEqual(log, "")

    def test_live_test_is_explicit(self):
        message, log = self.run_make("live-test", False)
        self.assertIn("Set MUSICHUB_LIVE_QUERY", message)
        self.assertEqual(log, "")

    def test_live_test_forces_execution(self):
        _, log = self.run_make("live-test", MUSICHUB_LIVE_QUERY="fixture")
        self.assertEqual(log, "gradle :extractor:test --tests com.musichub.extractor.LiveExtractionTest --rerun-tasks\n")

    def prepare_jdk_download(self, bad_checksum=False):
        mock = self.root / "bin"
        archive = self.root / "jdk.tar.gz"
        with tarfile.open(archive, "w:gz") as tar:
            tar.add(self.jdk, arcname="temurin-17")
        checksum = hashlib.sha256(archive.read_bytes()).hexdigest()
        metadata = self.root / "assets.json"
        metadata.write_text(json.dumps([{"binary": {"package": {
            "link": "https://example.test/jdk.tar.gz", "checksum": "0" * 64 if bad_checksum else checksum
        }}}]))
        self.write(mock / "uname", '#!/bin/sh\ncase "$1" in -s) echo Linux ;; -m) echo x86_64 ;; esac\n', True)
        self.write(mock / "java", '#!/bin/sh\necho "    java.home = /nonexistent" >&2\n', True)
        self.write(mock / "curl", '''#!/bin/sh
for arg; do
    case "$arg" in https://*) url="$arg" ;; esac
    last="$arg"
done
case "$url" in
    https://api.adoptium.net/*) cp "$METADATA" "$last" ;;
    https://example.test/*) cp "$ARCHIVE" "$last" ;;
    *) exit 1 ;;
esac
''', True)
        return dict(JAVA_HOME="/nonexistent", XDG_CACHE_HOME=str(self.root / "cache"),
                    PATH=str(mock) + os.pathsep + self.env["PATH"], METADATA=str(metadata), ARCHIVE=str(archive))

    def test_jdk_install_and_reuse(self):
        env = self.prepare_jdk_download()
        _, log = self.run_make("setup", **env)
        self.assertEqual(log, "gradle --version\n")
        self.assertTrue((self.root / "cache/musichub/jdk17-linux-x64/bin/java").is_file())
        Path(env["ARCHIVE"]).unlink()
        _, log = self.run_make("setup", **env)
        self.assertEqual(log, "gradle --version\ngradle --version\n")

    def test_jdk_checksum_mismatch(self):
        message, log = self.run_make("setup", False, **self.prepare_jdk_download(bad_checksum=True))
        self.assertIn("SHA-256 mismatch", message)
        self.assertEqual(log, "")


    def unity_player(self):
        return self.unity / "6000.0.1f1/Unity.app/Contents/PlaybackEngines/AndroidPlayer"

    def cached_gradle(self, kind="bin"):
        url = f"https://services.gradle.org/distributions/gradle-8.13-{kind}.zip"
        value = int(hashlib.md5(url.encode()).hexdigest(), 16)
        digest = ""
        while value:
            value, digit = divmod(value, 36)
            digest = "0123456789abcdefghijklmnopqrstuvwxyz"[digit] + digest
        root = self.gradle_home / f"wrapper/dists/gradle-8.13-{kind}" / digest
        self.write(root / f"gradle-8.13-{kind}.zip.ok", "")
        gradle = root / "gradle-8.13"
        self.write(gradle / "lib/gradle-launcher-8.13.jar", "")
        self.write(gradle / "bin/gradle", '#!/bin/sh\nprintf "cached gradle %s\\n" "$*" >> "$CALLS"\nexit "$GRADLE_EXIT"\n', True)
        return gradle

    def test_plan_is_read_only_when_everything_missing(self):
        shutil.rmtree(self.jdk)
        shutil.rmtree(self.sdk)
        message, log = self.run_make("plan", ANDROID_HOME="", JAVA_HOME="")
        self.assertIn("JDK 17: MISSING", message)
        self.assertIn("platforms;android-36.1: MISSING", message)
        self.assertIn("Gradle: MISSING", message)
        self.assertIn("No downloads performed", message)
        self.assertEqual(log, "")
        self.assertFalse((self.home / "Android/Sdk").exists())
        self.assertFalse(self.gradle_home.exists())

    def test_plan_existing_cache(self):
        self.cached_gradle()
        (self.gradle_home / "caches/modules-2/files-2.1").mkdir(parents=True)
        message, log = self.run_make("plan")
        self.assertIn(str(self.jdk), message)
        self.assertIn("SDK manager: not needed", message)
        self.assertIn("completeness unknown", message)
        self.assertNotIn("MISSING", message)
        self.assertEqual(log, "")

    def test_unity_jdk_and_complete_sdk_are_reused(self):
        player = self.unity_player()
        shutil.copytree(self.jdk, player / "OpenJDK")
        self.install_fake_sdk(player / "SDK")
        shutil.rmtree(self.jdk)
        shutil.rmtree(self.sdk)
        message, log = self.run_make("plan", ANDROID_HOME="", JAVA_HOME="")
        self.assertIn(str(player / "OpenJDK"), message)
        self.assertIn(str(player / "SDK"), message)
        self.assertEqual(log, "")
        _, log = self.run_make("run", ANDROID_HOME="", JAVA_HOME="")
        self.assertIn("adb -s phone install", log)
        self.assertFalse((self.home / "Android/Sdk").exists())

    def test_studio_jbr_is_reused(self):
        shutil.copytree(self.jdk, self.studio / "jbr/Contents/Home")
        shutil.rmtree(self.jdk)
        message, log = self.run_make("plan", JAVA_HOME="")
        self.assertIn(str(self.studio / "jbr/Contents/Home"), message)
        self.assertEqual(log, "")

    def test_partial_unity_sdk_is_copied_without_download(self):
        donor = self.unity_player() / "SDK"
        self.write(donor / "platforms/android-36.1/android.jar", "donor data")
        (self.sdk / "platforms/android-36.1/android.jar").unlink()
        (self.sdk / "platforms/android-36.1").rmdir()
        message, log = self.run_make("plan")
        self.assertIn("copy locally from", message)
        self.assertEqual(log, "")
        self.assertFalse((self.sdk / "platforms/android-36.1").exists())
        self.cached_gradle()
        _, log = self.run_make("build", OFFLINE="1")
        self.assertEqual((self.sdk / "platforms/android-36.1/android.jar").read_text(), "donor data")
        self.assertEqual((donor / "platforms/android-36.1/android.jar").read_text(), "donor data")
        self.assertIn("cached gradle --offline", log)

    def test_offline_never_invokes_wrapper_when_gradle_missing(self):
        message, log = self.run_make("run", False, OFFLINE="1")
        self.assertIn("Gradle distribution not cached", message)
        self.assertEqual(log, "")

    def test_offline_missing_jdk_fails_without_network(self):
        self.cached_gradle()
        shutil.rmtree(self.jdk)
        message, log = self.run_make("run", False, OFFLINE="1")
        self.assertIn("JDK 17 is missing", message)
        self.assertEqual(log, "")

    def test_offline_missing_sdk_fails_without_network(self):
        self.cached_gradle()
        (self.sdk / "platforms/android-36.1/android.jar").unlink()
        message, log = self.run_make("run", False, OFFLINE="1")
        self.assertIn("Missing SDK packages (offline): platforms;android-36.1", message)
        self.assertEqual(log, "")

    def test_offline_uses_cached_all_distribution(self):
        self.cached_gradle("all")
        _, log = self.run_make("run", OFFLINE="1")
        self.assertIn("cached gradle --offline -Pandroid.builder.sdkDownload=false -Porg.gradle.java.installations.auto-download=false", log)
        self.assertIn("adb -s phone install", log)
        self.assertNotIn("unexpected curl", log)

    def test_offline_does_not_run_live_test(self):
        message, log = self.run_make("live-test", False, OFFLINE="1", MUSICHUB_LIVE_QUERY="fixture")
        self.assertIn("Live test requires network access", message)
        self.assertEqual(log, "")

    def test_install_uses_only_adb_and_apk(self):
        shutil.rmtree(self.jdk)
        shutil.rmtree(self.sdk)
        self.write(self.bin / "adb", self.adb_body, True)
        self.write(self.root / "local.properties", "sdk.dir=/wrong/path\n")
        self.write(self.root / "my music.apk", "fixture")
        _, log = self.run_make("install", APK="my music.apk", OFFLINE="1")
        self.assertEqual(log.splitlines(), ["adb devices", "adb -s phone get-state",
            "adb -s phone install -r my music.apk", "adb -s phone shell am start -W -n com.musichub/.MainActivity"])

    def test_install_requires_existing_apk(self):
        message, log = self.run_make("install", False, APK="missing.apk")
        self.assertIn("APK not found", message)
        self.assertEqual(log, "")

    def test_install_missing_adb_does_not_download(self):
        shutil.rmtree(self.sdk)
        message, log = self.run_make("install", False)
        self.assertIn("ADB not found", message)
        self.assertEqual(log, "")

    def test_reuses_explicit_gradle_home(self):
        gradle = self.root / "installed gradle"
        self.write(gradle / "bin/gradle", '#!/bin/sh\nprintf "local gradle %s\\n" "$*" >> "$CALLS"\n', True)
        self.write(gradle / "lib/gradle-launcher-8.13.jar", "")
        _, log = self.run_make("build", GRADLE_HOME=str(gradle))
        self.assertEqual(log, "local gradle :app:assembleDebug\n")


if __name__ == "__main__":
    unittest.main()
