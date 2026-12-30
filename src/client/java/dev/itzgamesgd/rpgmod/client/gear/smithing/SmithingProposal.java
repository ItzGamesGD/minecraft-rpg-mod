package dev.itzgamesgd.rpgmod.client.gear.smithing;

import java.util.Locale;

/** Selectable drawing-layer proposals for the smithing window (default keeps the current screen). */
public enum SmithingProposal {
    DEFAULT("default", "screen.rpgmod.smithing.title"),
    A("a", "screen.rpgmod.smithing.proposal.a"),
    B("b", "screen.rpgmod.smithing.proposal.b"),
    C("c", "screen.rpgmod.smithing.proposal.c"),
    D("d", "screen.rpgmod.smithing.proposal.d"),
    E("e", "screen.rpgmod.smithing.proposal.e");

    private final String id;
    private final String labelKey;

    SmithingProposal(String id, String labelKey) {
        this.id = id;
        this.labelKey = labelKey;
    }

    public String id() {
        return id;
    }

    public String labelKey() {
        return labelKey;
    }

    public static SmithingProposal parse(String raw) {
        if (raw == null || raw.isBlank()) return DEFAULT;
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        for (SmithingProposal p : values()) {
            if (p.id.equals(lower)) return p;
        }
        return DEFAULT;
    }
}
