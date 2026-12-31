package dev.itzgamesgd.rpgmod.gear.smithing;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EquipmentSlot;

/** What the smith can raise: the class weapon and the three pieces of the class armor, each by itself (decision 0096). */
public enum Piece implements StringRepresentable {
    WEAPON("weapon", EquipmentSlot.MAINHAND, Gives.ATTACK),
    HELMET("helmet", EquipmentSlot.HEAD, Gives.HEALTH),
    CHEST("chest", EquipmentSlot.CHEST, Gives.PROTECTION),
    LEGS("legs", EquipmentSlot.LEGS, Gives.PROTECTION);

    public static final Codec<Piece> CODEC = StringRepresentable.fromEnum(Piece::values);

    private final String id;
    private final EquipmentSlot slot;
    private final Gives gives;

    Piece(String id, EquipmentSlot slot, Gives gives) {
        this.id = id;
        this.slot = slot;
        this.gives = gives;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    /** Where it is worn. */
    public EquipmentSlot slot() {
        return slot;
    }

    public Gives gives() {
        return gives;
    }

    public boolean armor() {
        return this != WEAPON;
    }
}
