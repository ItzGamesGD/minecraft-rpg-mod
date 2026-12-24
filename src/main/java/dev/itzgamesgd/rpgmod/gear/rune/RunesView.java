package dev.itzgamesgd.rpgmod.gear.rune;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * What the rune window shows, filled in by the server.
 *
 * @param runes every kind the player has, the higher grades of each after the lower
 * @param note  translation key of why the last press did nothing
 */
public record RunesView(List<Entry> runes, Optional<String> note) {
    /**
     * @param name     translation key
     * @param count    the worn one counted
     * @param wearable for the player's class
     * @param into     translation key of what two of it become; empty for the highest grade
     */
    public record Entry(String id, String name, Identifier icon, int grade, int count, boolean worn, boolean wearable, Optional<String> into, List<SkillNow> skills) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Entry::id),
                Codec.STRING.fieldOf("name").forGetter(Entry::name),
                Identifier.CODEC.fieldOf("icon").forGetter(Entry::icon),
                Codec.INT.fieldOf("grade").forGetter(Entry::grade),
                Codec.INT.fieldOf("count").forGetter(Entry::count),
                Codec.BOOL.fieldOf("worn").forGetter(Entry::worn),
                Codec.BOOL.fieldOf("wearable").forGetter(Entry::wearable),
                Codec.STRING.optionalFieldOf("into").forGetter(Entry::into),
                SkillNow.CODEC.listOf().fieldOf("skills").forGetter(Entry::skills)).apply(i, Entry::new));

        public Entry {
            skills = List.copyOf(skills);
        }
    }

    /** A skill as it would be with the player's attack and points. */
    public record SkillNow(String name, Identifier icon, int mana, double cooldown, double damage) {
        static final Codec<SkillNow> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(SkillNow::name),
                Identifier.CODEC.fieldOf("icon").forGetter(SkillNow::icon),
                Codec.INT.fieldOf("mana").forGetter(SkillNow::mana),
                Codec.DOUBLE.fieldOf("cooldown").forGetter(SkillNow::cooldown),
                Codec.DOUBLE.fieldOf("damage").forGetter(SkillNow::damage)).apply(i, SkillNow::new));
    }

    public static final Codec<RunesView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().fieldOf("runes").forGetter(RunesView::runes),
            Codec.STRING.optionalFieldOf("note").forGetter(RunesView::note)).apply(i, RunesView::new));

    public RunesView {
        runes = List.copyOf(runes);
    }
}
