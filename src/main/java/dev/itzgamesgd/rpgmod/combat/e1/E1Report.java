package dev.itzgamesgd.rpgmod.combat.e1;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The chat lines shown when a run ends. Plain Java, in Korean like the rest of the experiment. */
public final class E1Report {
    private E1Report() {
    }

    public static List<String> lines(RunLog.Summary s, String styleName, int run, E1Config.Elite elite,
            Optional<E1LogFiles.Row> firstRun, String logFile) {
        List<String> lines = new ArrayList<>();
        String result = switch (s.outcome()) {
            case KILL -> "처치";
            case DEATH -> "사망" + (s.deathCause().isEmpty() ? "" : " (" + patternName(elite, s.deathCause()) + ")");
            case ABORTED -> "중단";
        };
        lines.add("[E1] " + styleName + " " + run + "판째: " + result + ", " + clock(s.fightSeconds()));
        lines.add("기본 공격만 친 가장 긴 구간: " + RunLog.round(s.longestBasicOnlySeconds()) + "초");
        if (s.hitsByPattern().isEmpty()) {
            lines.add("맞은 공격: 없음");
        } else {
            List<String> parts = new ArrayList<>();
            for (E1Config.Pattern p : elite.patterns()) {
                Integer count = s.hitsByPattern().get(p.id());
                if (count != null) {
                    parts.add(p.name() + " " + count + "번");
                }
            }
            for (Map.Entry<String, Integer> e : s.hitsByPattern().entrySet()) {
                if (elite.pattern(e.getKey()).isEmpty()) {
                    parts.add(e.getKey() + " " + e.getValue() + "번");
                }
            }
            lines.add("맞은 공격: " + String.join(", ", parts) + " (피해 " + RunLog.round(s.damageTaken()) + ")");
        }
        if (s.parryPresses() > 0 || s.parries() > 0) {
            lines.add("패링 성공 " + s.parries() + "번 (누른 횟수 " + s.parryPresses() + "), 그로기 " + s.groggies() + "번");
        }
        if (s.perfectDodges() > 0 || s.counters() > 0) {
            lines.add("완벽 회피 " + s.perfectDodges() + "번, 반격 " + s.counters() + "번");
        }
        lines.add("스킬 " + s.skillsUsed() + "번, 회피 " + s.dodges() + "번, 기본 공격 " + s.basicAttacks() + "번");
        if (run > 1 && s.outcome() == RunLog.Outcome.KILL && firstRun.isPresent()
                && firstRun.get().outcome() == RunLog.Outcome.KILL) {
            double diff = firstRun.get().fightSeconds() - s.fightSeconds();
            String compare = diff >= 0 ? RunLog.round(diff) + "초 빨라요" : RunLog.round(-diff) + "초 느려요";
            lines.add("1판째(" + clock(firstRun.get().fightSeconds()) + ")보다 " + compare);
        }
        lines.add("기록: " + logFile);
        return lines;
    }

    static String clock(double seconds) {
        int total = (int) Math.round(seconds);
        return (total / 60) + "분 " + (total % 60) + "초";
    }

    private static String patternName(E1Config.Elite elite, String id) {
        return elite.pattern(id).map(E1Config.Pattern::name).orElse(id);
    }
}
