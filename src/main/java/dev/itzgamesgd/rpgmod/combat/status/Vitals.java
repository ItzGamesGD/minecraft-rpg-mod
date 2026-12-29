package dev.itzgamesgd.rpgmod.combat.status;

import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassDefinition;
import dev.itzgamesgd.rpgmod.core.GrowthLookup;
import dev.itzgamesgd.rpgmod.core.Stat;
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
 * much of either is the class's, and what the player has grown on top (decision 0048). Mana is not saved: whoever joins or comes back to life has all of it.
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
    private final GrowthLookup growth;
    private final Map<UUID, State> states = new HashMap<>();

    private Vitals(ClassChoice classes, GrowthLookup growth) {
        this.classes = classes;
        this.growth = growth;
    }

    /** Called once by the combat module. */
    public static Vitals install(ClassChoice classes, GrowthLookup growth) {
        Vitals vitals = new Vitals(classes, growth);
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
    public Optional<ClassDefinition> classOf(ServerPlayer player) {
        return classes.classOf(player.level().getServer(), player.getUUID()).flatMap(id -> classes.roster().get(id));
    }

    public int maxMana(ServerPlayer player) {
        return classOf(player).map(c -> c.show().mana() + (int) growth.bonus(player, Stat.MANA)).orElse(0);
    }

    public int mana(ServerPlayer player) {
        return (int) Math.min(state(player).mana, maxMana(player));
    }

    public void setMana(ServerPlayer player, int amount) {
        state(player).mana = Math.clamp(amount, 0, maxMana(player));
    }

    /** Restores this much mana, stopping at the cap. */
    public void giveMana(ServerPlayer player, int amount) {
        if (amount <= 0) return;
        int cap = maxMana(player);
        State s = state(player);
        s.mana = Math.min(Math.min(s.mana, cap) + amount, cap);
    }

    /** Takes this much if the player has it. */
    public boolean spendMana(ServerPlayer player, int amount) {
        if (mana(player) < amount) return false;
        setMana(player, mana(player) - amount);
        return true;
    }

    public boolean fighting(ServerPlayer player) {
        return player.level().getGameTime() - state(player).foughtAt < REST_TICKS;
    }

    /** Each second: health out of a fight, mana always. */
    public ClassDefinition.Recovery recovery(ServerPlayer player) {
        ClassDefinition.Recovery own = classOf(player).map(ClassDefinition::recovery).orElse(ClassDefinition.Recovery.USUAL);
        return new ClassDefinition.Recovery(own.health() + growth.bonus(player, Stat.HEALTH_REGEN), own.mana() + growth.bonus(player, Stat.MANA_REGEN));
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
        ClassDefinition.Recovery recovery = recovery(player);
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
