import unittest

import host_sync_check as h

ON = 'OverrideCommands=true\nPreLaunchCommand=\\"$INST_JAVA\\" -jar packwiz-installer-bootstrap.jar https://example/pack.toml\n'
OFF = "OverrideCommands=true\nPreLaunchCommand=\n"


class HostSyncCheckTest(unittest.TestCase):
    def test_auto_update_off_fails_even_with_the_released_jar(self):
        code, lines = h.judge(OFF, {"incoming-3.14.0.jar": "aa"}, "aa")
        self.assertEqual(code, 1)
        self.assertIn("auto-update is off", lines[0])

    def test_candidate_jar_with_auto_update_off_fails(self):
        # 28.11: the host played the 26.11 candidate after the release because packwiz stayed off
        code, _ = h.judge(OFF, {"incoming-3.14.0.jar": "04801e91"}, "99fb1ee1")
        self.assertEqual(code, 1)

    def test_auto_update_on_and_old_jar_is_pending(self):
        code, _ = h.judge(ON, {"incoming-3.14.0.jar": "04801e91"}, "99fb1ee1")
        self.assertEqual(code, 2)

    def test_released_jar_with_auto_update_passes(self):
        code, _ = h.judge(ON, {"incoming-3.14.1.jar": "bb"}, "bb")
        self.assertEqual(code, 0)

    def test_custom_commands_unticked_is_off(self):
        code, _ = h.judge(ON.replace("OverrideCommands=true", "OverrideCommands=false"), {"incoming-3.14.1.jar": "bb"}, "bb")
        self.assertEqual(code, 1)

    def test_neutralised_command_is_off(self):
        for bad in ("true || ", "#"):
            cfg = ON.replace('PreLaunchCommand=', 'PreLaunchCommand=' + bad)
            self.assertEqual(h.judge(cfg, {"incoming-3.14.1.jar": "bb"}, "bb")[0], 1, bad)

    def test_no_jar_with_auto_update_is_pending(self):
        self.assertEqual(h.judge(ON, {}, "bb")[0], 2)

    def test_two_incoming_jars_fail(self):
        code, _ = h.judge(ON, {"incoming-3.14.0.jar": "aa", "incoming-3.14.1.jar": "bb"}, "bb")
        self.assertEqual(code, 1)


if __name__ == "__main__":
    unittest.main()
