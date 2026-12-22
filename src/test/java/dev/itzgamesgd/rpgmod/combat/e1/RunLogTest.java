package dev.itzgamesgd.rpgmod.combat.e1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RunLogTest {
    @Test
    void measuresTheLongestBasicOnlyStretch() {
        RunLog log = new RunLog(100);
        log.add(120, RunLog.Kind.BASIC, "1", 5);
        log.add(200, RunLog.Kind.BASIC, "2", 5);
        log.add(300, RunLog.Kind.SKILL, "dash_slash", 12); // stretch 120..200 = 4 s
        log.add(320, RunLog.Kind.BASIC, "1", 5);
        log.add(500, RunLog.Kind.ELITE_ATTACK, "thrust", 0); // the elite acting does not break it
        log.add(560, RunLog.Kind.BASIC, "2", 5); // stretch 320..560 = 12 s
        log.add(570, RunLog.Kind.DODGE, "", 0);
        log.add(600, RunLog.Kind.DEFENSE, "thrust:hit", 4);
        log.add(610, RunLog.Kind.DEFENSE, "slam:hit", 8);
        log.add(620, RunLog.Kind.DEFENSE, "thrust:hit", 4);
        log.add(630, RunLog.Kind.DEFENSE, "charge:perfect_dodge", 0);
        log.end(700, RunLog.Outcome.KILL, null);
        log.add(710, RunLog.Kind.BASIC, "3", 8); // ignored after the end

        RunLog.Summary s = log.summarize();
        assertEquals(RunLog.Outcome.KILL, s.outcome());
        assertEquals(30.0, s.fightSeconds(), 1e-9);
        assertEquals(12.0, s.longestBasicOnlySeconds(), 1e-9);
        assertEquals(4, s.basicAttacks());
        assertEquals(2, s.hitsByPattern().get("thrust"));
        assertEquals(1, s.hitsByPattern().get("slam"));
        assertEquals(3, s.hitsTaken());
        assertEquals(1, s.perfectDodges());
        assertEquals(16.0, s.damageTaken(), 1e-9);
        assertEquals(32.0, s.damageDealt(), 1e-9);
    }

    @Test
    void runNumbersAndTheFirstRunComeFromTheSummary(@TempDir Path dir) throws Exception {
        E1LogFiles files = new E1LogFiles(dir);
        assertEquals(1, files.nextRunNumber("parry_groggy"));
        RunLog first = new RunLog(0);
        first.end(20 * 200, RunLog.Outcome.KILL, null);
        Path json = files.write(first, "parry_groggy", 1, "2026-12-22T10:00:00Z", "2026-12-22T10:03:20Z");
        assertTrue(Files.isRegularFile(json));
        RunLog death = new RunLog(0);
        death.add(40, RunLog.Kind.DEFENSE, "slam:hit", 8);
        death.end(60, RunLog.Outcome.DEATH, "slam");
        files.write(death, "dodge_counter", 1, "a", "2026-12-22T10:05:00Z");

        assertEquals(2, files.nextRunNumber("parry_groggy"));
        assertEquals(2, files.nextRunNumber("dodge_counter"));
        assertEquals(200.0, files.firstRun("parry_groggy").orElseThrow().fightSeconds(), 1e-9);
        List<String> lines = Files.readAllLines(dir.resolve(E1LogFiles.SUMMARY));
        assertEquals(E1LogFiles.HEADER, lines.get(0));
        assertTrue(lines.get(2).contains(",death,") && lines.get(2).contains(",slam=1,slam,"), lines.get(2));
    }

    @Test
    void reportComparesWithTheFirstRun() {
        E1Config.Elite elite = E1TestData.load().elite();
        RunLog log = new RunLog(0);
        log.add(100, RunLog.Kind.DEFENSE, "thrust:hit", 4);
        log.end(20 * 150, RunLog.Outcome.KILL, null);
        List<String> lines = E1Report.lines(log.summarize(), "패링·그로기", 3, elite,
                Optional.of(new E1LogFiles.Row("parry_groggy", 1, RunLog.Outcome.KILL, 200)), "x.json");
        assertEquals("[E1] 패링·그로기 3판째: 처치, 2분 30초", lines.get(0));
        assertTrue(lines.contains("맞은 공격: 빠른 찌르기 1번 (피해 4.0)"), lines.toString());
        assertTrue(lines.contains("1판째(3분 20초)보다 50.0초 빨라요"), lines.toString());
    }
}
