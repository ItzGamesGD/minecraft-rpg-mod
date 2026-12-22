package dev.itzgamesgd.rpgmod.combat.e1;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The E1 log folder ({@code <game folder>/rpgmod/e1-logs/}): one JSON file per run and {@code summary.csv} with
 * one row per run. Run numbers count the rows of the same style, so deleting the folder starts over at run 1.
 * Plain Java.
 */
public final class E1LogFiles {
    public static final String SUMMARY = "summary.csv";
    static final String HEADER = "finished_at,style,run,outcome,fight_seconds,longest_basic_only_seconds,hits_taken,"
            + "hits_by_pattern,death_cause,parries,perfect_dodges,counters,groggies,skills_used,log_file";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** One summary row, as much of it as later runs need. */
    public record Row(String style, int run, RunLog.Outcome outcome, double fightSeconds) {
    }

    private final Path dir;

    public E1LogFiles(Path dir) {
        this.dir = dir;
    }

    public Path dir() {
        return dir;
    }

    public List<Row> rows() {
        Path summary = dir.resolve(SUMMARY);
        List<Row> rows = new ArrayList<>();
        if (!Files.isRegularFile(summary)) {
            return rows;
        }
        try {
            for (String line : Files.readAllLines(summary, StandardCharsets.UTF_8)) {
                if (line.isBlank() || line.startsWith("finished_at,")) {
                    continue;
                }
                String[] cells = line.split(",", -1);
                if (cells.length < 5) {
                    continue;
                }
                try {
                    rows.add(new Row(cells[1], Integer.parseInt(cells[2]),
                            RunLog.Outcome.valueOf(cells[3].toUpperCase(Locale.ROOT)), Double.parseDouble(cells[4])));
                } catch (IllegalArgumentException ignored) {
                    // A hand-edited or damaged row: skip it rather than lose the run.
                }
            }
        } catch (IOException e) {
            return rows;
        }
        return rows;
    }

    public int nextRunNumber(String style) {
        return (int) rows().stream().filter(r -> r.style().equals(style)).count() + 1;
    }

    /** Run 1 of this style, if it ended in a kill. */
    public Optional<Row> firstRun(String style) {
        return rows().stream().filter(r -> r.style().equals(style) && r.run() == 1).findFirst();
    }

    /** Writes the run's JSON file and appends its summary row. Returns the JSON file. */
    public Path write(RunLog log, String style, int run, String startedAt, String finishedAt) throws IOException {
        Files.createDirectories(dir);
        String safeTime = finishedAt.replaceAll("[^0-9A-Za-z]", "");
        Path file = dir.resolve("e1-" + safeTime + "-" + style + "-run" + run + ".json");
        Files.writeString(file, GSON.toJson(log.toJson(style, run, startedAt)) + "\n", StandardCharsets.UTF_8);
        Path summary = dir.resolve(SUMMARY);
        if (!Files.isRegularFile(summary)) {
            Files.writeString(summary, HEADER + "\n", StandardCharsets.UTF_8);
        }
        Files.writeString(summary, row(log.summarize(), style, run, finishedAt, file.getFileName().toString()) + "\n",
                StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        return file;
    }

    static String row(RunLog.Summary s, String style, int run, String finishedAt, String file) {
        String hits = s.hitsByPattern().entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .sorted()
                .collect(Collectors.joining(";"));
        return String.join(",", clean(finishedAt), clean(style), Integer.toString(run),
                s.outcome().name().toLowerCase(Locale.ROOT), Double.toString(RunLog.round(s.fightSeconds())),
                Double.toString(RunLog.round(s.longestBasicOnlySeconds())), Integer.toString(s.hitsTaken()), hits,
                clean(s.deathCause()), Integer.toString(s.parries()), Integer.toString(s.perfectDodges()),
                Integer.toString(s.counters()), Integer.toString(s.groggies()), Integer.toString(s.skillsUsed()),
                clean(file));
    }

    private static String clean(String cell) {
        return cell.replace(',', ' ').replace('\n', ' ');
    }
}
