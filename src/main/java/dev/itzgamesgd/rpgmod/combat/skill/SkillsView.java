package dev.itzgamesgd.rpgmod.combat.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.Identifier;

/**
 * The skills as the status window shows them.
 *
 * @param points not spent yet
 */
public record SkillsView(int points, List<Slot> slots) {
    /**
     * @param name     translation key; the description is under {@code <name>.about}
     * @param cooldown in seconds
     * @param damage   against one enemy, with the player's attack as it is
     * @param points   in the slot
     * @param level    the level that opens it, 0 if it is open, or Skills.UNTAUGHT if nobody has taught it yet
     */
    public record Slot(String name, Identifier icon, int mana, double cooldown, double damage, int points, int maxPoints, int level) {
        static final Codec<Slot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Slot::name),
                Identifier.CODEC.fieldOf("icon").forGetter(Slot::icon),
                Codec.INT.fieldOf("mana").forGetter(Slot::mana),
                Codec.DOUBLE.fieldOf("cooldown").forGetter(Slot::cooldown),
                Codec.DOUBLE.fieldOf("damage").forGetter(Slot::damage),
                Codec.INT.fieldOf("points").forGetter(Slot::points),
                Codec.INT.fieldOf("max_points").forGetter(Slot::maxPoints),
                Codec.INT.fieldOf("level").forGetter(Slot::level)).apply(i, Slot::new));
    }

    public static final Codec<SkillsView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("points").forGetter(SkillsView::points),
            Slot.CODEC.listOf().fieldOf("slots").forGetter(SkillsView::slots)).apply(i, SkillsView::new));

    public SkillsView {
        slots = List.copyOf(slots);
    }
}
