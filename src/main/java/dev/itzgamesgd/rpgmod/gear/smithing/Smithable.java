package dev.itzgamesgd.rpgmod.gear.smithing;

import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** One piece as the window and the commands see it. Asking changes nothing; {@link #smith} and {@link #breakThrough} check everything again and pay. */
public interface Smithable {
    /** Empty without a class, or if the class has no such file. */
    Optional<? extends Ladder> ladder(ServerPlayer player);

    WeaponState state(ServerPlayer player);

    /** The player's own piece, if they carry it. */
    Optional<ItemStack> item(ServerPlayer player);

    /** Makes this item look as the player's own would in this state. */
    void show(ServerPlayer player, ItemStack stack, WeaponState state);

    /** What {@link #smith} would do right now. */
    Smithing.Outcome check(ServerPlayer player, int toLevel);

    /** What {@link #breakThrough} would do right now. */
    Smithing.Outcome checkBreakthrough(ServerPlayer player, int toTier);

    Smithing.Outcome smith(ServerPlayer player, int toLevel);

    Smithing.Outcome breakThrough(ServerPlayer player, int toTier);

    /** Sets what it has come to without paying. */
    void set(ServerPlayer player, WeaponState state);

    /** Translation key of what has to be done before anything can be smithed at all, while that is so. */
    default Optional<String> closed(ServerPlayer player) {
        return Optional.empty();
    }
}
