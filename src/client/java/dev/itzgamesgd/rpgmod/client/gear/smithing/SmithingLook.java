package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Drawing-layer contract implemented by each of the five smithing screen proposals (A–E).
 * Every proposal receives the exact same {@link SmithingContext} and never mutates game state.
 */
public interface SmithingLook {
    SmithingProposal proposal();

    default int panelWidth() {
        return 316;
    }

    default int stageHeight() {
        return 118;
    }

    default int progressHeight() {
        return 18;
    }

    /** Optional full-window backdrop atmosphere drawn before the panel frame (no harsh full-screen white flashes). */
    void drawBackdrop(GuiGraphicsExtractor graphics, SmithingContext ctx);

    /** Hero stage containing the 3D weapon model, proposal-specific scenery, and enhance/breakthrough animations. */
    void drawStage(GuiGraphicsExtractor graphics, SmithingContext ctx);

    /** Step tracker strip (+1..+10, constellation bar, molten gauge, etc.) below the hero stage. */
    void drawProgress(GuiGraphicsExtractor graphics, SmithingContext ctx, int x, int y, int width);

    /** Styled cost card for a required material or currency. */
    void drawCostCard(GuiGraphicsExtractor graphics, SmithingContext ctx, int x, int y, int width, int height, SmithingView.Cost cost);

    /** Triggers proposal-specific timed sound cues during animation using existing vanilla/RpgSounds only. */
    void tickSoundCues(SmithingContext ctx);

    static SmithingLook of(SmithingProposal proposal) {
        return switch (proposal) {
            case A -> ForgeAnvilLook.INSTANCE;
            case B -> RuneCircleLook.INSTANCE;
            case C -> StarPathLook.INSTANCE;
            case D -> FurnaceCastLook.INSTANCE;
            case E -> StageShowcaseLook.INSTANCE;
            case DEFAULT -> ForgeAnvilLook.INSTANCE;
        };
    }
}
