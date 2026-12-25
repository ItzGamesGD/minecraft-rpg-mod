package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.ExtraCodecs;

/** The skill points in each slot. They belong to the slot, whichever skill is in it (decision 0045). */
record SkillPoints(List<Integer> slots) {
    static final SkillPoints NONE = new SkillPoints(List.of());

    static final ProfileSection<SkillPoints> SECTION = new ProfileSection<>("skills",
            ExtraCodecs.NON_NEGATIVE_INT.listOf().fieldOf("points").codec().xmap(SkillPoints::new, SkillPoints::slots), NONE);

    SkillPoints {
        slots = List.copyOf(slots);
    }

    int in(int slot) {
        return slot < slots.size() ? slots.get(slot) : 0;
    }

    int spent() {
        return slots.stream().mapToInt(Integer::intValue).sum();
    }

    SkillPoints more(int slot) {
        List<Integer> more = new ArrayList<>(slots);
        while (more.size() <= slot) more.add(0);
        more.set(slot, more.get(slot) + 1);
        return new SkillPoints(more);
    }
}
