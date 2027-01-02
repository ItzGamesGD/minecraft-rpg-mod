package dev.itzgamesgd.rpgmod.combat.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.Identifier;

/** The skills beside the hotbar. */
public record SkillBar(List<Slot> slots) {
    /**
     * @param cooldown how long it takes to be ready again, in ticks
     * @param readyAt  the world's time from which it can be used; the client counts down to it by itself
     * @param level    the level that opens it, 0 if it is open, or Skills.UNTAUGHT if nobody has taught it yet
     * @param again    whether it is under way and its key does more if it is pressed a second time
     */
    public record Slot(Identifier icon, int mana, int cooldown, long readyAt, int level, boolean again) {
        static final Codec<Slot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("icon").forGetter(Slot::icon),
                Codec.INT.fieldOf("mana").forGetter(Slot::mana),
                Codec.INT.fieldOf("cooldown").forGetter(Slot::cooldown),
                Codec.LONG.fieldOf("ready_at").forGetter(Slot::readyAt),
                Codec.INT.fieldOf("level").forGetter(Slot::level),
                Codec.BOOL.fieldOf("again").forGetter(Slot::again)).apply(i, Slot::new));
    }

    public static final Codec<SkillBar> CODEC = Slot.CODEC.listOf().fieldOf("slots").codec().xmap(SkillBar::new, SkillBar::slots);

    public SkillBar {
        slots = List.copyOf(slots);
    }
}
