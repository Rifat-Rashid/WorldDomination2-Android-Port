from pathlib import Path
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from check_android_contract import MODEL_PACK, verify_modules


class AndroidModuleContractTests(unittest.TestCase):
    settings = ('include(":app")\n'
                'val explicitPlayModel = providers.gradleProperty("wd2QwenPlayModel").isPresent\n'
                'val useLocalPlayModel = providers.gradleProperty("wd2UseLocalPlayModel").getOrElse("false") == "true"\n'
                'val localPlayModel = file("local-models/opponent.gguf")\n'
                'if (explicitPlayModel || (useLocalPlayModel && localPlayModel.isFile)) {\n'
                '    include(":qwen_model_pack")\n'
                '}\n')

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.pack = self.root / MODEL_PACK
        self.pack.mkdir()
        self.build = self.pack / "build.gradle.kts"
        self.write_pack("com.android.asset-pack", "install-time")

    def write_pack(self, plugin, delivery):
        self.build.write_text(f'plugins {{ id("{plugin}") }}\n'
                              f'assetPack {{ dynamicDelivery {{ deliveryType.set("{delivery}") }} }}\n',
                              encoding="utf-8")

    def test_android_app_and_conditionally_selected_asset_pack_are_allowed(self):
        verify_modules('include(":app")', self.root)
        assets = self.pack / "src/main/assets"
        assets.mkdir(parents=True)
        (assets / "notice.txt").write_text("notice", encoding="utf-8")
        verify_modules(self.settings, self.root)

    def test_rejects_any_additional_platform_target(self):
        with self.assertRaisesRegex(ValueError, "at most its Android model asset pack"):
            verify_modules(self.settings + 'include(":desktop")', self.root)

    def test_rejects_an_unconditional_pack_or_second_app(self):
        with self.assertRaisesRegex(ValueError, "must require"):
            verify_modules('include(":app", ":qwen_model_pack")', self.root)
        self.write_pack("com.android.application", "install-time")
        with self.assertRaisesRegex(ValueError, "asset pack plugin"):
            verify_modules(self.settings, self.root)

    def test_local_pack_requires_existing_model_and_enabled_fallback(self):
        for condition in ("true", "localPlayModel.isFile", "useLocalPlayModel"):
            with self.subTest(condition=condition):
                settings = self.settings.replace("useLocalPlayModel && localPlayModel.isFile", condition)
                with self.assertRaisesRegex(ValueError, "optional local file"):
                    verify_modules(settings, self.root)

    def test_local_file_cannot_enable_pack_by_default(self):
        with self.assertRaisesRegex(ValueError, "opt-in"):
            verify_modules(self.settings.replace('getOrElse("false")', 'getOrElse("true")'), self.root)

    def test_rejects_source_code_or_network_dependent_delivery(self):
        self.write_pack("com.android.asset-pack", "on-demand")
        with self.assertRaisesRegex(ValueError, "install-time delivery"):
            verify_modules(self.settings, self.root)
        self.write_pack("com.android.asset-pack", "install-time")
        source = self.pack / "src/main/java/Unexpected.java"
        source.parent.mkdir(parents=True)
        source.touch()
        with self.assertRaisesRegex(ValueError, "only contain runtime assets"):
            verify_modules(self.settings, self.root)
