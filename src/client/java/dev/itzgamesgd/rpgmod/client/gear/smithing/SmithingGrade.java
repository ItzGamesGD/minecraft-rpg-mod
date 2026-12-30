package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.core.vfx.GrowthVfx;

/**
 * Provisional E~S grade visual palette (documented as temporary in {@code docs/design/ASSETS.md}).
 * Provides distinct visual hierarchy from E (cool iron) up to S (mythic crimson & champagne gold).
 */
public enum SmithingGrade {
    E(0, "E", GrowthVfx.GRADE_COLORS[0], 0x2F3540, 0xE6EBF2),
    D(1, "D", GrowthVfx.GRADE_COLORS[1], 0x123822, 0xB8F8CC),
    C(2, "C", GrowthVfx.GRADE_COLORS[2], 0x102C4F, 0xB8E0FF),
    B(3, "B", GrowthVfx.GRADE_COLORS[3], 0x331654, 0xE8CAFF),
    A(4, "A", GrowthVfx.GRADE_COLORS[4], 0x4D3208, 0xFFF2B6),
    S(5, "S", GrowthVfx.GRADE_COLORS[5], 0x4F101D, 0xFFE49E);

    private final int index;
    private final String letter;
    private final int primary;
    private final int deep;
    private final int highlight;

    SmithingGrade(int index, String letter, int primary, int deep, int highlight) {
        this.index = index;
        this.letter = letter;
        this.primary = primary;
        this.deep = deep;
        this.highlight = highlight;
    }

    public int index() {
        return index;
    }

    public String letter() {
        return letter;
    }

    /** Primary 24-bit RGB color for this grade. */
    public int primary() {
        return primary;
    }

    /** Deep tinted background RGB for this grade. */
    public int deep() {
        return deep;
    }

    /** Bright accent highlight RGB for this grade. */
    public int highlight() {
        return highlight;
    }

    /** 0.0 for E up to 1.0 for S, scaling ornament & aura richness across grades. */
    public float richness() {
        return index / 5.0F;
    }

    public static SmithingGrade ofTier(int tier) {
        SmithingGrade[] all = values();
        return all[Math.clamp(tier, 0, all.length - 1)];
    }
}
