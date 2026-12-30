package dev.itzgamesgd.rpgmod.client.gear.forge;

import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/**
 * Client-side animation clock for the Rune Forge screen:
 * <ul>
 *   <li>Opening transition (~0.60 s, click to skip immediately)</li>
 *   <li>Short reverse closing transition (~0.22 s)</li>
 *   <li>Enhancement sequence (~1.95 s, click to skip immediately for rapid consecutive enhancing)</li>
 *   <li>Breakthrough sequence (~2.55 s, click to skip immediately)</li>
 * </ul>
 */
public final class ForgeAnimation {
    public static final long OPEN_MS = 600L;
    public static final long CLOSE_MS = 220L;
    public static final long ENHANCE_MS = 1950L;
    public static final long BREAKTHROUGH_MS = 2550L;

    public enum Phase {
        IDLE,
        ENHANCING,
        BREAKTHROUGH
    }

    private long openedMs = Util.getMillis();
    private float frozenOpen = -1.0F;

    private boolean closing;
    private long closeStartedMs;

    private Phase phase = Phase.IDLE;
    private long startedMs;
    private long durationMs;
    private WeaponState fromState = WeaponState.NEW;
    private WeaponState toState = WeaponState.NEW;
    private ItemStack fromWeapon = ItemStack.EMPTY;
    private ItemStack toWeapon = ItemStack.EMPTY;
    private int firedCues;
    private float frozenProgress = -1.0F;
    private float lastTurnSec = -1.0F;
    private float turned;

    public void resetOpen() {
        this.openedMs = Util.getMillis();
        this.frozenOpen = -1.0F;
        this.closing = false;
    }

    public boolean isOpening() {
        return openProgress() < 1.0F;
    }

    public float openProgress() {
        if (frozenOpen >= 0.0F) return frozenOpen;
        return Mth.clamp((Util.getMillis() - openedMs) / (float) OPEN_MS, 0.0F, 1.0F);
    }

    public void finishOpenImmediately() {
        this.openedMs = Util.getMillis() - OPEN_MS - 10L;
        this.frozenOpen = -1.0F;
    }

    /** Deterministic open-transition freeze used only by automated capture tests. */
    public void freezeOpenForCapture(float progress) {
        this.frozenOpen = Mth.clamp(progress, 0.0F, 1.0F);
    }

    public void startClose() {
        if (closing) return;
        this.closing = true;
        this.closeStartedMs = Util.getMillis();
    }

    public boolean isClosing() {
        return closing;
    }

    public float closeProgress() {
        if (!closing) return 0.0F;
        return Mth.clamp((Util.getMillis() - closeStartedMs) / (float) CLOSE_MS, 0.0F, 1.0F);
    }

    public boolean closeFinished() {
        return closing && closeProgress() >= 1.0F;
    }

    /** Combined visibility factor: 0..1 while opening, 1 while active, 1..0 while closing. */
    public float presence() {
        if (closing) return 1.0F - closeProgress();
        return openProgress();
    }

    public void startEnhance(WeaponState from, WeaponState to, ItemStack before, ItemStack after) {
        finishOpenImmediately();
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
        finishOpenImmediately();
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
        this.frozenOpen = 1.0F;
        this.closing = false;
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

    /** How far the rings of the circle have turned. Adding it up keeps them from jumping when they change their speed. */
    public float turn(float timeSec, float speed) {
        float passed = lastTurnSec < 0.0F ? 0.0F : Mth.clamp(timeSec - lastTurnSec, 0.0F, 0.1F);
        lastTurnSec = timeSec;
        turned += passed * speed;
        return turned;
    }

    public boolean consumeCue(int index, float threshold) {
        if (frozenProgress >= 0.0F || phase() == Phase.IDLE) return false;
        int bit = 1 << index;
        if ((firedCues & bit) != 0 || progress() < threshold) return false;
        firedCues |= bit;
        return true;
    }
}
