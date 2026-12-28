package dev.itzgamesgd.rpgmod.client.npc;

import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Turns the view to whoever begins to talk where the player does not see them, at their back for instance (decision 0085).
 * They come to be a little left of the middle, with no answers in front of them. Whoever is in sight already is left there.
 */
final class Gaze {
    /** Degrees from the middle of the view within which one is seen well, to the sides and up and down. */
    private static final float WIDE = 36;
    private static final float HIGH = 24;
    private static final float ASIDE = 9;
    private static final float ABOVE = 5;
    private static final float LEAST_MILLIS = 350;
    private static final float MILLIS_PER_DEGREE = 3.5F;

    private float yaw;
    private float pitch;
    private float turn;
    private float tilt;
    private long since;
    /** How long it takes, or 0 while the view rests. */
    private float takes;

    void toward(Player player, Entity who) {
        Vec3 to = who.getEyePosition().subtract(player.getEyePosition());
        float off = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - player.getYRot());
        float under = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())) - player.getXRot();
        if (Math.abs(off) <= WIDE && Math.abs(under) <= HIGH) return;
        yaw = player.getYRot();
        pitch = player.getXRot();
        turn = off + ASIDE;
        tilt = under + ABOVE;
        since = Util.getMillis();
        takes = LEAST_MILLIS + MILLIS_PER_DEGREE * Math.max(Math.abs(turn), Math.abs(tilt));
    }

    /** With every picture, so that it is smooth. */
    void draw(Player player) {
        if (takes == 0) return;
        float done = Mth.clamp((Util.getMillis() - since) / takes, 0, 1);
        float eased = done * done * (3 - 2 * done);
        player.setYRot(yaw + turn * eased);
        player.setXRot(Mth.clamp(pitch + tilt * eased, -90, 90));
        if (done == 1) takes = 0;
    }
}
