import unittest
from verify_apk import check_manifest


class BinaryManifestTest(unittest.TestCase):
    app_id = "com.expressive.offline.keyboard"
    badge = f"package: name='{app_id}'\napplication-label:'Expressive Offline'\n"
    permissions = ("uses-permission: name='android.permission.VIBRATE'\n"
                   f"uses-permission: name='{app_id}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'\n")
    tree = ("E: uses-permission\nE: uses-permission\n"
            "A: android:allowBackup(0x1)=(type 0x12)0x0\n"
            "A: android:usesCleartextTraffic(0x2)=(type 0x12)0x0\n")

    def test_expected(self):
        check_manifest(self.badge, self.permissions, self.tree)

    def test_forbidden_permissions(self):
        for name in ("INTERNET", "ACCESS_NETWORK_STATE", "RECORD_AUDIO"):
            with self.subTest(name=name), self.assertRaises(ValueError):
                check_manifest(self.badge, self.permissions.replace("VIBRATE", name), self.tree)

    def test_hidden_permission_or_invalid_package(self):
        with self.assertRaises(ValueError):
            check_manifest(self.badge, self.permissions, self.tree + "E: uses-permission-sdk-23\n")
        with self.assertRaises(ValueError):
            check_manifest(self.badge.replace(".offline", ""), self.permissions, self.tree)

    def test_backup_or_debuggable(self):
        with self.assertRaises(ValueError):
            check_manifest(self.badge, self.permissions, self.tree.replace("0x0", "0xffffffff"))
        with self.assertRaises(ValueError):
            check_manifest(self.badge + "application-debuggable", self.permissions, self.tree)
