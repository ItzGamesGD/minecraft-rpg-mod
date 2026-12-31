package dev.itzgamesgd.rpgmod.gear.smithing;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** What a piece adds to its player. */
public enum Gives implements StringRepresentable {
    /** Points of attack. */
    ATTACK("attack"),
    /** Percent more health. */
    HEALTH("health"),
    /** Percent less damage from blows. */
    PROTECTION("protection");

    public static final Codec<Gives> CODEC = StringRepresentable.fromEnum(Gives::values);

    private final String id;

    Gives(String id) {
        this.id = id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
