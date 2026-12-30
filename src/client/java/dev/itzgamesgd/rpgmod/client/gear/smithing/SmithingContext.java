package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;

/**
 * Shared read-only state snapshot passed to every smithing proposal renderer (A–E).
 * Keeps rules and data single-sourced from {@link SmithingView}.
 */
public record SmithingContext(
        SmithingView view,
        SmithingGrade grade,
        SmithingGrade nextGrade,
        SmithingAnimation anim,
        int left,
        int top,
        int panelWidth,
        int panelHeight,
        int stageX,
        int stageY,
        int stageW,
        int stageH,
        int mouseX,
        int mouseY,
        boolean buttonHovered,
        float timeSec,
        Font font) {

    public boolean isBreakthroughReady() {
        return view.next().isPresent();
    }

    public boolean isMaxed() {
        return view.finished();
    }

    public boolean isEnhancing() {
        return anim.phase() == SmithingAnimation.Phase.ENHANCING;
    }

    public boolean isBreakingThrough() {
        return anim.phase() == SmithingAnimation.Phase.BREAKTHROUGH;
    }

    /** Active 3D item to show on the stage (swaps smoothly midway through breakthrough). */
    public ItemStack displayWeapon() {
        if (isBreakingThrough()) {
            return anim.progress() < 0.56F ? anim.fromWeapon() : anim.toWeapon();
        }
        if (isEnhancing()) {
            return anim.progress() < 0.45F ? anim.fromWeapon() : anim.toWeapon();
        }
        return view.weapon();
    }

    /** Active grade to tint the stage (shifts from old grade to new grade during breakthrough). */
    public SmithingGrade displayGrade() {
        if (isBreakingThrough()) {
            return anim.progress() < 0.56F
                    ? SmithingGrade.ofTier(anim.fromState().tier())
                    : SmithingGrade.ofTier(anim.toState().tier());
        }
        return grade;
    }

    /** Displayed enhancement level (steps up at the impact moment of the enhance animation). */
    public int displayLevel() {
        if (isEnhancing()) {
            return anim.progress() < 0.52F ? anim.fromState().level() : anim.toState().level();
        }
        if (isBreakingThrough()) {
            return anim.progress() < 0.56F ? anim.fromState().level() : anim.toState().level();
        }
        return view.state().level();
    }

    /** Fill ratio 0..1 of current enhancement steps within the tier. */
    public float levelRatio() {
        int max = Math.max(1, view.maxLevel());
        return Math.clamp(displayLevel() / (float) max, 0.0F, 1.0F);
    }
}
