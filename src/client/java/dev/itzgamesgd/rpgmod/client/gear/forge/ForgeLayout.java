package dev.itzgamesgd.rpgmod.client.gear.forge;

import net.minecraft.util.Mth;

/**
 * Responsive layout geometry for the full-screen Rune Forge scene.
 * Adapts cleanly from compact viewports ({@code 854x480 @ GUI scale 3 = 285x160}) up to {@code 2560x1440}
 * so panels, anvil, floor magic circle, 3D weapon, and text never overlap.
 */
public record ForgeLayout(
        int screenW,
        int screenH,
        boolean compact,
        int titleX, int titleY, int titleW, int titleH,
        int leftX, int leftY, int leftW, int leftH,
        int rightX, int rightY, int rightW, int rightH,
        int stageX, int stageY, int stageW, int stageH,
        int circleX, int circleY, int circleW, int circleH,
        int anvilX, int anvilY, int anvilW, int anvilH,
        int weaponX, int weaponY, int weaponSize,
        int vfxX, int vfxY, int vfxW, int vfxH,
        int buttonX, int buttonY, int buttonW, int buttonH
) {
    public static ForgeLayout compute(int screenW, int screenH) {
        boolean compact = screenW < 380 || screenH < 215;

        int padX = compact ? 4 : Math.max(10, Math.round(screenW * 0.025F));
        int padTop = compact ? 2 : Math.max(6, Math.round(screenH * 0.018F));
        int padBottom = compact ? 4 : Math.max(10, Math.round(screenH * 0.032F));

        // Top ornate title ribbon (aspect ~3.74 : 1)
        int titleH = compact ? Mth.clamp(Math.round(screenH * 0.145F), 20, 26)
                : Mth.clamp(Math.round(screenH * 0.125F), 34, 56);
        int titleW = Math.min(screenW - 2 * padX, Math.round(titleH * 3.74F));
        int titleX = (screenW - titleW) / 2;
        int titleY = padTop;

        // Left & Right 9-slice obsidian-iron panels
        int panelW = compact
                ? Mth.clamp(Math.round(screenW * 0.285F), 78, 108)
                : Mth.clamp(Math.round(screenW * 0.265F), 132, 224);
        int panelY = titleY + titleH + (compact ? 2 : 6);
        // No taller than what they have to say, or half of them would be empty on a large screen.
        int panelRoom = Math.max(96, screenH - panelY - padBottom);
        int panelH = Math.min(panelRoom, 226);
        panelY += (panelRoom - panelH) / 2;
        int leftX = padX;
        int rightX = screenW - padX - panelW;

        // Center stage between panels
        int gap = compact ? 3 : Math.max(8, Math.round(screenW * 0.015F));
        int stageX = leftX + panelW + gap;
        int stageW = Math.max(80, rightX - gap - stageX);

        // Bottom center forged hammer action button (aspect ~2.85 : 1)
        int buttonW = Mth.clamp(Math.round(stageW * (compact ? 0.94F : 0.72F)), 86, 208);
        int buttonH = Mth.clamp(Math.round(buttonW * 0.345F), compact ? 26 : 36, 62);
        int buttonX = (screenW - buttonW) / 2;
        int buttonY = screenH - padBottom - buttonH;

        int stageY = titleY + titleH + (compact ? 1 : 4);
        int stageH = Math.max(64, buttonY - stageY - (compact ? 2 : 6));
        int stageCx = stageX + stageW / 2;

        // Anvil (aspect 512:347 = 1.475) seated in lower half of center stage
        int anvilW = Mth.clamp(Math.round(Math.min(stageW * 0.54F, stageH * 0.70F)), 48, 184);
        int anvilH = Math.max(32, Math.round(anvilW / 1.475F));
        int anvilX = stageCx - anvilW / 2;
        int anvilBottom = stageY + Math.round(stageH * 0.93F);
        int anvilY = anvilBottom - anvilH;

        // Floor 3-ring perspective magic circle directly beneath the anvil (slightly wider than stage center for grandeur)
        int circleW = Mth.clamp(Math.round(stageW * 1.18F), 96, Math.min(screenW - 2 * padX, 420));
        int circleH = Mth.clamp(Math.round(circleW * 0.54F), 52, Math.round(stageH * 0.74F));
        int circleX = stageCx - circleW / 2;
        int circleCy = anvilBottom - Math.round(anvilH * 0.24F);
        int circleY = circleCy - circleH / 2;

        // 3D Weapon floating directly above the flat anvil face
        int weaponSize = Mth.clamp(Math.round(Math.min(stageW * 0.62F, stageH * 0.62F)), 48, 178);
        int weaponX = stageCx - weaponSize / 2;
        int weaponCy = anvilY - Math.round(weaponSize * 0.30F);
        int weaponY = Math.max(stageY - weaponSize / 4, weaponCy - weaponSize / 2);

        // Foreground additive VFX viewport spans the entire center stage + generous headroom for pillar & hammer
        int vfxW = Math.min(screenW, Math.max(stageW + 48, circleW));
        int vfxX = stageCx - vfxW / 2;
        int vfxY = Math.max(0, titleY);
        int vfxH = Math.min(screenH - vfxY, buttonY + buttonH / 2 - vfxY);

        return new ForgeLayout(
                screenW, screenH, compact,
                titleX, titleY, titleW, titleH,
                leftX, panelY, panelW, panelH,
                rightX, panelY, panelW, panelH,
                stageX, stageY, stageW, stageH,
                circleX, circleY, circleW, circleH,
                anvilX, anvilY, anvilW, anvilH,
                weaponX, weaponY, weaponSize,
                vfxX, vfxY, vfxW, vfxH,
                buttonX, buttonY, buttonW, buttonH
        );
    }

    /** Where the pieces to choose stand: one below the other along the left edge of the stage, in the middle of its height. */
    public int pieceX() {
        return stageX - (compact ? 1 : 2);
    }

    public int pieceY(int index, int count) {
        int apart = ForgePieceButton.SIZE + (compact ? 2 : 4);
        return leftY + (leftH - count * apart) / 2 + index * apart;
    }

    /** Where the boss cores to choose stand: in the lower half of the left panel, above its last line. */
    public int coreX(int index, int count) {
        int columns = coreColumns(count);
        int apart = coreApart();
        return leftX + (leftW - columns * apart + apart - ForgePieceButton.SIZE) / 2 + index % columns * apart;
    }

    public int coreY(int index, int count) {
        int columns = coreColumns(count);
        int rows = (count + columns - 1) / columns;
        return leftY + leftH - (compact ? 8 : 32) - rows * coreApart() + index / columns * coreApart();
    }

    private static int coreColumns(int count) {
        return count <= 4 ? 2 : 3;
    }

    private int coreApart() {
        return ForgePieceButton.SIZE + (compact ? 2 : 6);
    }

    public int stageCenterX() {
        return stageX + stageW / 2;
    }

    /** Where the hammer meets the blade: the middle of the flat face of the anvil in its picture. */
    public float strikeX() {
        return anvilX + anvilW * 0.64F;
    }

    public float strikeY() {
        return anvilY + anvilH * 0.06F;
    }

    /** How large the sword is drawn: at this it is about as long as the anvil. */
    public float weaponPixelsPerBlock() {
        return weaponSize * 0.80F;
    }

    public int weaponCenterX() {
        return weaponX + weaponSize / 2;
    }

    public int weaponCenterY() {
        return weaponY + weaponSize / 2;
    }

    public boolean insideStage(double mx, double my) {
        return mx >= stageX && mx <= stageX + stageW && my >= stageY && my <= stageY + stageH;
    }
}
