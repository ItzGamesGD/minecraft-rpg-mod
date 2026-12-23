package dev.itzgamesgd.rpgmod.core.data;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;

/**
 * One kind of content: every {@code data/<namespace>/<folder>/**.json}, one entry per file (decision 0018, core 2).
 * The file {@code data/rpgmod/classes/mage.json} is the entry {@code rpgmod:mage}. A broken file is left out and
 * listed in {@link #problems()}; the other files still load. Made with {@link DataFolders#register}.
 */
public final class DataFolder<T> {
    /** Turns one file into an entry. Throws with a readable reason when the file is broken. */
    @FunctionalInterface
    public interface Parser<T> {
        T parse(Identifier id, JsonElement json);
    }

    /**
     * Checks entries against each other, or against another folder. Runs after every folder has been read, so an id
     * that points into another folder can be looked up there. Entries come in id order.
     */
    @FunctionalInterface
    public interface Check<T> {
        void check(SortedMap<Identifier, T> entries, Consumer<String> problem);
    }

    private final String name;
    private final Parser<T> parser;
    private final Check<T> check;
    private volatile SortedMap<Identifier, T> entries = Collections.emptySortedMap();
    private volatile List<String> problems = List.of();

    DataFolder(String name, Parser<T> parser, Check<T> check) {
        this.name = name;
        this.parser = parser;
        this.check = check;
    }

    public String name() {
        return name;
    }

    /** Every entry, in id order. */
    public SortedMap<Identifier, T> all() {
        return entries;
    }

    public Optional<T> get(Identifier id) {
        return Optional.ofNullable(entries.get(id));
    }

    /** What was wrong with the files of the last load. Empty when everything is fine. */
    public List<String> problems() {
        return problems;
    }

    /** Replaces the entries with these files. {@code unreadable} are files that are not even JSON. */
    void load(Map<Identifier, JsonElement> files, List<String> unreadable) {
        SortedMap<Identifier, T> read = new TreeMap<>();
        List<String> found = new ArrayList<>(unreadable);
        for (Map.Entry<Identifier, JsonElement> file : new TreeMap<>(files).entrySet()) {
            try {
                read.put(file.getKey(), parser.parse(file.getKey(), file.getValue()));
            } catch (RuntimeException e) {
                found.add(name + "/" + file.getKey() + ": " + e.getMessage());
            }
        }
        entries = Collections.unmodifiableSortedMap(read);
        problems = List.copyOf(found);
    }

    void runCheck() {
        List<String> found = new ArrayList<>(problems);
        check.check(entries, problem -> found.add(name + ": " + problem));
        problems = List.copyOf(found);
    }
}
