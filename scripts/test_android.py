import os
import shutil
import subprocess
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
        for key in ("ANDROID_SERIAL", "ANDROID_SDK_ROOT", "ACCEPT_ANDROID_LICENSES"):
            self.env.pop(key, None)
        self.write(self.jdk / "release", 'JAVA_VERSION="17.0.19"\n')
        self.write(self.jdk / "bin/javac", "#!/bin/sh\nexit 0\n", True)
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


if __name__ == "__main__":
    unittest.main()
