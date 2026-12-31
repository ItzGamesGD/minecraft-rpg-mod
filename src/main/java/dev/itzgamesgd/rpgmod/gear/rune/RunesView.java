package dev.itzgamesgd.rpgmod.gear.rune;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * What the rune windows show, filled in by the server.
 *
 * @param runes every kind the player has, the higher grades of each after the lower
 * @param note  translation key of why the last press did nothing
 * @param weapon the weapon in the hand as it is now, in the window that puts a rune on it
 * @param armor  in the same window, once there is a boss core to put into it
 */
public record RunesView(List<Entry> runes, Optional<String> note, Optional<ItemStack> weapon, Optional<Armor> armor) {
    /** @param item the chestplate @param core the boss core in the armor */
    public record Armor(ItemStack item, Optional<ItemStack> core) {
        static final Codec<Armor> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("item").forGetter(Armor::item),
                ItemStack.CODEC.optionalFieldOf("core").forGetter(Armor::core)).apply(i, Armor::new));
    }


    /**
     * @param name     translation key
     * @param look     the item model the weapon takes on with it; empty if it is for another class
     * @param count    the worn one counted
     * @param why      translation key of why it cannot be worn; empty if it can
     * @param merges   whether two of it could be merged now, however many there are
     * @param into     translation key of what two of it become; empty for the highest grade
     */
    public record Entry(String id, String name, Identifier icon, Optional<Identifier> look, int grade, int count, boolean worn, Optional<String> why, Optional<String> into, boolean merges, List<SkillNow> skills) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Entry::id),
                Codec.STRING.fieldOf("name").forGetter(Entry::name),
                Identifier.CODEC.fieldOf("icon").forGetter(Entry::icon),
                Identifier.CODEC.optionalFieldOf("look").forGetter(Entry::look),
                Codec.INT.fieldOf("grade").forGetter(Entry::grade),
                Codec.INT.fieldOf("count").forGetter(Entry::count),
                Codec.BOOL.fieldOf("worn").forGetter(Entry::worn),
                Codec.STRING.optionalFieldOf("why").forGetter(Entry::why),
                Codec.STRING.optionalFieldOf("into").forGetter(Entry::into),
                Codec.BOOL.fieldOf("merges").forGetter(Entry::merges),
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
            Codec.STRING.optionalFieldOf("note").forGetter(RunesView::note),
            ItemStack.CODEC.optionalFieldOf("weapon").forGetter(RunesView::weapon),
            Armor.CODEC.optionalFieldOf("armor").forGetter(RunesView::armor)).apply(i, RunesView::new));

    public RunesView {
        runes = List.copyOf(runes);
    }
}
