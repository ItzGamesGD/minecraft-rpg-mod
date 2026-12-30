package dev.itzgamesgd.rpgmod.client.gear.forge;

import dev.itzgamesgd.rpgmod.core.vfx.GrowthVfx;

/**
 * Provisional E~S grade visual palette and Rune Forge intensity ramp (documented as temporary in {@code ASSETS.md}).
 * As grade climbs from E to S, more floor magic circle rings ignite, ember glow deepens, and arcane runes awaken.
 */
public enum ForgeGrade {
    E(0, "E", GrowthVfx.GRADE_COLORS[0], 0x262B36, 0xDCE3EE, 0x8E7FA8, 1, 0.35F),
    D(1, "D", GrowthVfx.GRADE_COLORS[1], 0x123324, 0xB8F8CE, 0x6AD99B, 1, 0.48F),
    C(2, "C", GrowthVfx.GRADE_COLORS[2], 0x102848, 0xB6E0FF, 0x6FAFFF, 2, 0.64F),
    B(3, "B", GrowthVfx.GRADE_COLORS[3], 0x2E144D, 0xE6C6FF, 0xB978FF, 2, 0.78F),
    A(4, "A", GrowthVfx.GRADE_COLORS[4], 0x452B0A, 0xFFF0B2, 0xF5BE54, 3, 0.90F),
    S(5, "S", GrowthVfx.GRADE_COLORS[5], 0x4A1024, 0xFFE6A4, 0xFF7298, 3, 1.00F);

    private final int index;
    private final String letter;
    private final int primary;
    private final int deep;
    private final int highlight;
    private final int runeGlow;
    private final int litRings;
    private final float sceneEnergy;

    ForgeGrade(int index, String letter, int primary, int deep, int highlight, int runeGlow, int litRings, float sceneEnergy) {
        this.index = index;
        this.letter = letter;
        this.primary = primary;
        this.deep = deep;
        this.highlight = highlight;
        this.runeGlow = runeGlow;
        this.litRings = litRings;
        this.sceneEnergy = sceneEnergy;
    }

    public int index() {
        return index;
    }

    public String letter() {
        return letter;
    }

    public int primary() {
        return primary;
    }

    public int deep() {
        return deep;
    }

    public int highlight() {
        return highlight;
    }

    /** Accent color used for the floor magic circle & floating arcane energy. */
    public int runeGlow() {
        return runeGlow;
    }

    /** Number of floor rings actively lit at idle (1 for E/D, 2 for C/B, 3 for A/S). */
    public int litRings() {
        return litRings;
    }

    /** Overall ambient energy factor (0.35 for E up to 1.00 for S). */
    public float sceneEnergy() {
        return sceneEnergy;
    }

    public float richness() {
        return index / 5.0F;
    }

    public static ForgeGrade ofTier(int tier) {
        ForgeGrade[] all = values();
        return all[Math.clamp(tier, 0, all.length - 1)];
    }
}
