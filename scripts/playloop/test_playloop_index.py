import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import playloop_index  # noqa: E402


class PlayLoopIndexTest(unittest.TestCase):
    def run_index(self, log_text, files):
        with tempfile.TemporaryDirectory() as tmp:
            log = os.path.join(tmp, "client.log")
            shots = os.path.join(tmp, "shots")
            out = os.path.join(tmp, "out")
            os.makedirs(shots)
            with open(log, "w", encoding="utf-8") as f:
                f.write(log_text)
            for name in files:
                open(os.path.join(shots, name), "wb").close()
            code = playloop_index.main(["x", log, shots, out])
            with open(os.path.join(out, "index.md"), encoding="utf-8") as f:
                return code, f.read()

    def test_logged_screenshot_missing_fails(self):
        log = ("[x] RPG_PLAYLOOP_STEP_START join 접속\n"
               "[x] RPG_PLAYLOOP_SHOT join playloop-join-01-spawn.png\n"
               "[x] RPG_PLAYLOOP_STEP_OK join 120\n"
               "[x] RPG_PLAYLOOP_COMPLETE steps=1 shots=1\n")
        code, md = self.run_index(log, [])
        self.assertEqual(code, 1)
        self.assertIn("(missing)", md)

    def test_unfinished_step_fails(self):
        log = "RPG_PLAYLOOP_STEP_START walk 이동\n"
        code, md = self.run_index(log, [])
        self.assertEqual(code, 1)
        self.assertIn("did not finish", md)

    def test_finished_without_shots(self):
        log = ("RPG_PLAYLOOP_STEP_START join 접속\nRPG_PLAYLOOP_STEP_OK join 5\n"
               "RPG_PLAYLOOP_COMPLETE steps=1 shots=0\n")
        code, md = self.run_index(log, [])
        self.assertEqual(code, 0)
        self.assertIn("| join | 접속 | ok | 5 |", md)


if __name__ == "__main__":
    unittest.main()
