package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.RaidLookup;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Enemies who come in parties. Whoever is lost on the way without a fight comes once more from the same side (decision 0070). */
final class Comers {
    /** @param from where they come from  @param to around where they make trouble */
    record Party(Supplier<Optional<Vec3>> from, Supplier<Optional<Vec3>> to, List<Identifier> mobs) {
    }

    private static final class Comer {
        private final Party party;
        private final int number;
        private Mob mob;
        private boolean down;

        private Comer(Party party, int number) {
            this.party = party;
            this.number = number;
        }
    }

    private final ServerLevel level;
    private final Supplier<Optional<RaidLookup>> raids;
    private final List<Comer> all = new ArrayList<>();

    Comers(ServerLevel level, Supplier<Optional<RaidLookup>> raids) {
        this.level = level;
        this.raids = raids;
    }

    /** These come next, in the stead of any before. */
    void plan(List<Party> parties) {
        all.clear();
        parties.forEach(party -> {
            for (int i = 0; i < party.mobs().size(); i++) all.add(new Comer(party, i));
        });
    }

    /** Sends those who are not there: all of them at first, later whoever was lost on the way. */
    void send(ServerPlayer after) {
        for (Comer comer : all) {
            if (comer.down || comer.mob != null && !comer.mob.isRemoved()) continue;
            Vec3 from = comer.party.from().get().or(comer.party.to()).orElse(null);
            Vec3 to = comer.party.to().get().orElse(from);
            if (from == null) continue;
            // Beside each other.
            double turn = 2 * Math.PI * comer.number / comer.party.mobs().size();
            Vec3 beside = from.add(1.3 * Math.cos(turn), 0, 1.3 * Math.sin(turn));
            Vec3 at = Ground.at(level, BlockPos.containing(beside), from.y).filter(spot -> Math.abs(spot.y - from.y) < 1.5).orElse(from);
            raids.get().ifPresent(lookup -> lookup.join(after, List.of(comer.party.mobs().get(comer.number)), at, to).forEach(mob -> comer.mob = mob));
        }
    }

    int size() {
        return all.size();
    }

    /** How many are still to be brought down. */
    int left() {
        all.forEach(comer -> comer.down |= comer.mob != null && comer.mob.isDeadOrDying());
        return (int) all.stream().filter(comer -> !comer.down).count();
    }

    List<Mob> standing() {
        return all.stream().filter(comer -> !comer.down && comer.mob != null).map(comer -> comer.mob).toList();
    }

    void clear() {
        all.clear();
    }
}
