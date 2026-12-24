package dev.itzgamesgd.rpgmod.combat.status;

import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassDefinition;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Mana, and how both bars fill again (decision 0046). Mana always comes back; health only once a fight is over. How
 * much of either is the class's. Mana is not saved: whoever joins or comes back to life has all of it.
 */
public final class Vitals {
    /** This long without a blow given or taken, and without anyone after the player, a fight is over. */
    public static final int REST_TICKS = 100;
    private static final int EVERY_TICKS = 10;
    private static final double CHASE = 24;

    private static final class State {
        private double mana = Double.MAX_VALUE;
        private long foughtAt = Long.MIN_VALUE / 2;
    }

    private final ClassChoice classes;
    private final Map<UUID, State> states = new HashMap<>();

    private Vitals(ClassChoice classes) {
        this.classes = classes;
    }

    static Vitals install(ClassChoice classes) {
        Vitals vitals = new Vitals(classes);
        ServerTickEvents.END_SERVER_TICK.register(vitals::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> vitals.states.remove(listener.getPlayer().getUUID()));
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> {
            if (!alive) vitals.states.remove(player.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> vitals.states.clear());
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
            if (entity instanceof ServerPlayer hurt) vitals.fought(hurt);
            if (source.getEntity() instanceof ServerPlayer striker && striker != entity) vitals.fought(striker);
        });
        return vitals;
    }

    /** The player's class; empty while none is picked, and then there is no mana either. */
    Optional<ClassDefinition> classOf(ServerPlayer player) {
        return classes.classOf(player.level().getServer(), player.getUUID()).flatMap(id -> classes.roster().get(id));
    }

    public int maxMana(ServerPlayer player) {
        return classOf(player).map(c -> c.show().mana()).orElse(0);
    }

    public int mana(ServerPlayer player) {
        return (int) Math.min(state(player).mana, maxMana(player));
    }

    public void setMana(ServerPlayer player, int amount) {
        state(player).mana = Math.clamp(amount, 0, maxMana(player));
    }

    public boolean fighting(ServerPlayer player) {
        return player.level().getGameTime() - state(player).foughtAt < REST_TICKS;
    }

    private State state(ServerPlayer player) {
        return states.computeIfAbsent(player.getUUID(), id -> new State());
    }

    private void fought(ServerPlayer player) {
        state(player).foughtAt = player.level().getGameTime();
    }

    private void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY_TICKS != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isAlive() && !player.isSpectator()) recover(player);
        }
    }

    private void recover(ServerPlayer player) {
        double seconds = EVERY_TICKS / 20.0;
        ClassDefinition.Recovery recovery = classOf(player).map(ClassDefinition::recovery).orElse(ClassDefinition.Recovery.USUAL);
        State state = state(player);
        state.mana = Math.min(state.mana + recovery.mana() * seconds, maxMana(player));
        // Running in circles around someone is still a fight.
        boolean chased = !player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(CHASE),
                mob -> mob.isAlive() && mob.getTarget() == player).isEmpty();
        if (chased) fought(player);
        if (!player.isHurt() || fighting(player) || !player.level().getGameRules().get(GameRules.NATURAL_HEALTH_REGENERATION)) return;
        player.heal((float) (recovery.health() * seconds));
    }
}
