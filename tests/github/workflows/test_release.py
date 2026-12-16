"""Exercise the workflow's signing-material guard without real credentials."""

import base64
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[3]
WORKFLOW = ROOT / ".github/workflows/release.yml"


class SigningMaterialGuardTest(unittest.TestCase):
    def test_signing_material_is_rejected_without_logging_values(self):
        block = WORKFLOW.read_text().split("python3 - <<'PY'\n", 1)[1]
        block = block.split("\n          PY", 1)[0]
        code = "\n".join(line[10:] for line in block.splitlines())
        key = b"disposable-fixture-signing-material-for-secret-check"
        password = "disposable-fixture-password-7193"
        encoded = base64.b64encode(key)
        env = dict(
            os.environ,
            ANDROID_KEYSTORE_BASE64=encoded.decode(),
            ANDROID_KEYSTORE_PASSWORD=password,
        )
        cases = [
            ("clean.txt", b"public source", True),
            ("private.jks", b"placeholder", False),
            ("password.txt", b"placeholder", False),
            ("raw.txt", key, False),
            ("encoded.txt", encoded, False),
            ("text.txt", password.encode(), False),
        ]
        with tempfile.TemporaryDirectory(dir=ROOT / "build/tmp") as directory:
            root = Path(directory)
            subprocess.run(["git", "init", "-q", str(root)], check=True)
            for name, payload, accepted in cases:
                with self.subTest(name=name):
                    path = root / name
                    path.write_bytes(payload)
                    subprocess.run(["git", "add", name], cwd=root, check=True)
                    result = subprocess.run(
                        ["python3", "-c", code],
                        cwd=root,
                        env=env,
                        capture_output=True,
                    )
                    self.assertEqual(result.returncode == 0, accepted)
                    output = result.stdout + result.stderr
                    for secret in [key, encoded, password.encode()]:
                        self.assertNotIn(secret, output)
                    subprocess.run(
                        ["git", "rm", "--cached", "-q", name],
                        cwd=root,
                        check=True,
                    )
                    path.unlink()


if __name__ == "__main__":
    unittest.main()
