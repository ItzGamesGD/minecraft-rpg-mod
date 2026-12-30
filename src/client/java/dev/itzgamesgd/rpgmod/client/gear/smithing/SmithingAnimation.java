package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/**
 * Shared 1.5–2.5 s client-side animation clock for smithing proposals A–E.
 * Clicking anywhere during playback calls {@link #finishImmediately()} so consecutive enhancing stays snappy.
 */
public final class SmithingAnimation {
    public static final long ENHANCE_MS = 1900L;
    public static final long BREAKTHROUGH_MS = 2350L;

    public enum Phase {
        IDLE,
        ENHANCING,
        BREAKTHROUGH
    }

    private Phase phase = Phase.IDLE;
    private long startedMs;
    private long durationMs;
    private WeaponState fromState = WeaponState.NEW;
    private WeaponState toState = WeaponState.NEW;
    private ItemStack fromWeapon = ItemStack.EMPTY;
    private ItemStack toWeapon = ItemStack.EMPTY;
    private int firedCues;
    private float frozenProgress = -1.0F;

    public void startEnhance(WeaponState from, WeaponState to, ItemStack before, ItemStack after) {
        this.phase = Phase.ENHANCING;
        this.startedMs = Util.getMillis();
        this.durationMs = ENHANCE_MS;
        this.fromState = from;
        this.toState = to;
        this.fromWeapon = before.copy();
        this.toWeapon = after.copy();
        this.firedCues = 0;
        this.frozenProgress = -1.0F;
    }

    public void startBreakthrough(WeaponState from, WeaponState to, ItemStack before, ItemStack after) {
        this.phase = Phase.BREAKTHROUGH;
        this.startedMs = Util.getMillis();
        this.durationMs = BREAKTHROUGH_MS;
        this.fromState = from;
        this.toState = to;
        this.fromWeapon = before.copy();
        this.toWeapon = after.copy();
        this.firedCues = 0;
        this.frozenProgress = -1.0F;
    }

    /** Deterministic freeze used only by automated screenshot/GIF capture tests. */
    public void freezeForCapture(Phase phase, WeaponState from, WeaponState to, ItemStack before, ItemStack after, float progress) {
        this.phase = phase;
        this.durationMs = phase == Phase.BREAKTHROUGH ? BREAKTHROUGH_MS : ENHANCE_MS;
        this.fromState = from;
        this.toState = to;
        this.fromWeapon = before.copy();
        this.toWeapon = after.copy();
        this.firedCues = 0xFFFF;
        this.frozenProgress = Mth.clamp(progress, 0.0F, 1.0F);
    }

    public void finishImmediately() {
        this.phase = Phase.IDLE;
        this.frozenProgress = -1.0F;
    }

    public Phase phase() {
        if (phase == Phase.IDLE) return Phase.IDLE;
        if (frozenProgress < 0.0F && Util.getMillis() - startedMs >= durationMs) {
            phase = Phase.IDLE;
        }
        return phase;
    }

    public boolean isPlaying() {
        return phase() != Phase.IDLE;
    }

    /** Progress from 0.0 to 1.0 while active, or 1.0 when idle. */
    public float progress() {
        if (phase() == Phase.IDLE) return 1.0F;
        if (frozenProgress >= 0.0F) return frozenProgress;
        return Mth.clamp((Util.getMillis() - startedMs) / (float) durationMs, 0.0F, 1.0F);
    }

    public WeaponState fromState() {
        return fromState;
    }

    public WeaponState toState() {
        return toState;
    }

    public ItemStack fromWeapon() {
        return fromWeapon;
    }

    public ItemStack toWeapon() {
        return toWeapon;
    }

    /** Returns true once per animation when {@link #progress()} crosses {@code threshold}. */
    public boolean consumeCue(int index, float threshold) {
        if (frozenProgress >= 0.0F || phase() == Phase.IDLE) return false;
        int bit = 1 << index;
        if ((firedCues & bit) != 0 || progress() < threshold) return false;
        firedCues |= bit;
        return true;
    }
}
