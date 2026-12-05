import hashlib
import json
import os
import shutil
import subprocess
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
        self.env = dict(os.environ, JAVA_HOME=str(self.jdk), ANDROID_HOME=str(self.sdk),
                        CALLS=str(self.log), DEVICES="phone\tdevice", STATE="device", START="Status: ok",
                        GRADLE_EXIT="0", INSTALL_EXIT="0")
        for key in ("ANDROID_SERIAL", "ANDROID_SDK_ROOT", "ACCEPT_ANDROID_LICENSES", "MUSICHUB_LIVE_QUERY"):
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
        self.install_fake_sdk()

    def write(self, path, body, executable=False):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(body)
        if executable:
            path.chmod(0o755)

    def install_fake_sdk(self):
        self.write(self.sdk / "platform-tools/adb", self.adb_body, True)
        self.write(self.sdk / "platforms/android-36.1/android.jar", "")
        self.write(self.sdk / "build-tools/35.0.0/aapt2", "#!/bin/sh\n", True)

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
        self.assertIn("--install platform-tools platforms;android-36.1 build-tools;35.0.0", log)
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


if __name__ == "__main__":
    unittest.main()
