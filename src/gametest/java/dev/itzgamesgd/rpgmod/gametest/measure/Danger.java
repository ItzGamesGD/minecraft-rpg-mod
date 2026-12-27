package dev.itzgamesgd.rpgmod.gametest.measure;

import dev.itzgamesgd.rpgmod.combat.fight.Attacking;
import dev.itzgamesgd.rpgmod.combat.fight.Blow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * What a bot sees coming at it from a fighter's attack.
 *
 * @param number of the blow within its attack
 * @param until  ticks until it meets the player where they stand now, or {@link #NEVER}
 * @param red    whether it cannot be parried
 */
record Danger(int number, int until, boolean red) {
    static final int NEVER = 99;
    static final Danger NONE = new Danger(-1, NEVER, false);
    /** Blocks each tick of what is thrown. */
    private static final double FLIES = 0.9;

    /** From somebody who is in the middle of an attack. */
    static Danger of(Attacking attacking, Mob mob, ServerPlayer player) {
        // An axe on its way there or back is the nearer danger.
        for (Display.ItemDisplay thrown : player.level().getEntitiesOfClass(Display.ItemDisplay.class, player.getBoundingBox().inflate(3))) {
            Blow blow = attacking.attack().blows().getFirst();
            return new Danger(0, (int) (thrown.position().subtract(player.position()).horizontalDistance() / FLIES), !blow.parryable());
        }
        Blow blow = attacking.next().orElse(null);
        if (blow == null || !attacking.threatens(blow, player.position())) return NONE;
        Vec3 off = player.position().subtract(mob.position());
        int until = blow.at() - attacking.into();
        switch (blow.shape()) {
            case THROWN, RETURNS -> until += (int) (off.horizontalDistance() / FLIES);
            // It runs over whoever is near.
            case BODY -> until = Math.max(until, off.horizontalDistance() < 2.6 ? 3 : 12);
            default -> {
            }
        }
        return new Danger(attacking.attack().blows().indexOf(blow), until, !blow.parryable());
    }
}
