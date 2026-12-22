import os
import tempfile
import unittest

import e1_summary

LINES = [
    "[x] [STDOUT]: RPG_E1_BOT_RUN style=parry_groggy run=1 seed=1001 outcome=KILL fight_s=150.0 "
    "longest_basic_only_s=12.5 hits=thrust:2,charge:1 death_cause=- basic=80 skills=20 dodges=0 parry_presses=30 "
    "parries=20 perfect_dodges=0 counters=0 groggies=3 damage_dealt=700.0 damage_taken=16.0 plan_on_time=20 "
    "plan_early=3 plan_none=5",
    "[x] [STDOUT]: RPG_E1_BOT_RUN style=parry_groggy run=2 seed=1002 outcome=KILL fight_s=140.0 "
    "longest_basic_only_s=9.0 hits=- death_cause=- basic=80 skills=20 dodges=0 parry_presses=30 parries=20 "
    "perfect_dodges=0 counters=0 groggies=3 damage_dealt=700.0 damage_taken=0.0 plan_on_time=20 plan_early=3 "
    "plan_none=5",
    "[x] [STDOUT]: RPG_E1_BOT_RUN style=parry_groggy run=3 seed=1003 outcome=DEATH fight_s=90.0 "
    "longest_basic_only_s=25.0 hits=slam:3 death_cause=slam basic=50 skills=10 dodges=0 parry_presses=10 parries=5 "
    "perfect_dodges=0 counters=0 groggies=1 damage_dealt=300.0 damage_taken=24.0 plan_on_time=8 plan_early=2 "
    "plan_none=4",
]


class E1SummaryTest(unittest.TestCase):
    def test_parses_and_checks(self):
        with tempfile.TemporaryDirectory() as d:
            log = os.path.join(d, "client.log")
            with open(log, "w", encoding="utf-8") as f:
                f.write("\n".join(LINES) + "\n")
            runs = e1_summary.parse(log)
            self.assertEqual(3, len(runs))
            rows = dict((name, ok) for name, ok, _ in e1_summary.checks(runs)["parry_groggy"])
            self.assertFalse(rows["kill in 2-5 min"])
            self.assertFalse(rows["no basic-only stretch over 20 s"])
            self.assertTrue(rows["every hit named by its pattern"])
            self.assertTrue(rows["run 3 faster than run 1 (bot does not learn)"])
            self.assertIsNone(rows["wants one more run"])
            out = os.path.join(d, "e1-summary.md")
            self.assertEqual(0, e1_summary.main(["x", log, out]))
            self.assertIn("| parry_groggy | 3 | 1003 | DEATH |", open(out, encoding="utf-8").read())

    def test_no_runs_is_an_error(self):
        with tempfile.TemporaryDirectory() as d:
            log = os.path.join(d, "client.log")
            open(log, "w").close()
            self.assertEqual(1, e1_summary.main(["x", log, os.path.join(d, "o.md")]))


if __name__ == "__main__":
    unittest.main()
