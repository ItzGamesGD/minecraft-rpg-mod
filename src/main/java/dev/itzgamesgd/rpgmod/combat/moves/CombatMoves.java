package dev.itzgamesgd.rpgmod.combat.moves;

import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.core.BossCoreLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.BlowAnswered;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Dodge and parry, the moves every class has (decision 0034). The client only says that a key was pressed; what comes
 * of it, and of every blow, is decided here on the server. Blows come in through the game's own damage, so this
 * works against every mob.
 */
public final class CombatMoves {
    private static final Identifier SHARED = RpgIds.id("shared");
    private static final Identifier COUNTER = RpgIds.id("counter");
    /** Of what makes somebody faster for a while, such as mist they have laid (decision 0103). They dodge farther by as much. */
    public static final Identifier SWIFT = RpgIds.id("swift");

    private static volatile CombatMoves current;

    private final DataFolder<MoveRules> files = DataFolders.register("moves", (id, json) -> MoveRules.parse(json), (all, problem) -> {
        if (!all.containsKey(SHARED)) problem.accept("the file shared.json is missing");
        all.keySet().stream().filter(id -> !id.equals(SHARED) && !DataFolders.has("classes", id))
                .forEach(id -> problem.accept(id + " is neither shared nor a class"));
    });
    private final Map<UUID, MoveState> states = new HashMap<>();
    private final Supplier<Optional<BossCoreLookup>> cores;

    private CombatMoves(Supplier<Optional<BossCoreLookup>> cores) {
        this.cores = cores;
    }

    /** Registers the moves, their message and what opens them. Called once by the combat module. */
    public static CombatMoves install(Supplier<Optional<BossCoreLookup>> cores) {
        CombatMoves moves = new CombatMoves(cores);
        current = moves;
        PayloadTypeRegistry.serverboundPlay().register(MovePress.TYPE, MovePress.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MovePress.TYPE, (press, context) -> moves.press(context.player(), press));
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> moves.states.remove(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> moves.states.clear());
        ServerTickEvents.END_SERVER_TICK.register(moves::closeCounters);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer player) || moves.blow(player, source) == MoveState.Outcome.HIT);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
            if (taken > 0) moves.struck(entity, source);
        });
        // The blow that kills is not reported as damage.
        ServerLivingEntityEvents.AFTER_DEATH.register(moves::struck);
        MoveLessons.install();
        return moves;
    }

    /** The installed moves, for mobs and tests. */
    public static CombatMoves current() {
        return current;
    }

    /** The numbers that count for this player: their class's own, if it has any, or everyone's. */
    public MoveRules rules(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).classId().flatMap(id -> files.get(RpgIds.id(id)))
                .or(() -> files.get(SHARED)).orElse(MoveRules.FALLBACK);
    }

    /** Does the move if it is open to the player and ready. */
    public boolean press(ServerPlayer player, MovePress press) {
        if (player.isDeadOrDying() || player.isSpectator() || player.isSleeping() || player.isPassenger()) return false;
        PlayerProfile profile = PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
        if (!MoveLessons.knows(profile, press.parry() ? MoveLessons.PARRY : MoveLessons.DODGE)) {
            player.sendOverlayMessage(Component.translatable("message.rpgmod.moves.locked"));
            return false;
        }
        MoveRules rules = rules(player);
        MoveState state = states.computeIfAbsent(player.getUUID(), id -> new MoveState());
        int now = now(player);
        if (press.parry()) {
            if (!state.parry(rules, now)) return false;
            MoveCues.GUARD.play(player, 0.7);
            return true;
        }
        // Pushing off needs ground; in the air the same push would carry five times as far.
        if (!player.onGround() || !state.dodge(rules, now)) return false;
        slide(player, press, rules.dodge().distance() * swift(player));
        MoveCues.DODGE.play(player, 0.1);
        return true;
    }

    private static double swift(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeModifier swift = speed == null ? null : speed.getModifier(SWIFT);
        return swift == null ? 1 : 1 + swift.amount();
    }

    /** Pushes the player's own client, which moves them past walls and up steps as walking does. */
    private static void slide(ServerPlayer player, MovePress press, double distance) {
        // Standing still, it goes back.
        int forward = press.forward() == 0 && press.right() == 0 ? -1 : press.forward();
        Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 way = ahead.scale(forward).add(new Vec3(-ahead.z, 0, ahead.x).scale(press.right())).normalize();
        // Each tick keeps this much of the speed, so all ticks together make the distance.
        float slip = player.level().getBlockState(player.getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction() * 0.91F;
        Vec3 push = way.scale(distance * (1 - Mth.clamp(slip, 0, 0.95F)));
        player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), new Vec3(push.x, player.getDeltaMovement().y, push.z)));
    }

    /** What becomes of damage on its way to a player. Only a mob's blow can be answered, not a fall or fire. */
    private MoveState.Outcome blow(ServerPlayer player, DamageSource source) {
        MoveState state = states.get(player.getUUID());
        if (state == null || !(source.getEntity() instanceof Mob mob)) return MoveState.Outcome.HIT;
        boolean parryable = source.getDirectEntity() == mob && !source.is(DamageTypeTags.IS_EXPLOSION) && !source.is(DamageTypeTags.BYPASSES_SHIELD);
        return answer(player, state, mob, parryable);
    }

    /**
     * A mob tells this when its blow found nobody within reach any more. Someone who has just slid out of it has dodged
     * it as well as someone who slid through it.
     *
     * @return whether they have
     */
    public boolean whiffed(Mob mob, LivingEntity target, double reach) {
        if (!(target instanceof ServerPlayer player)) return false;
        MoveState state = states.get(player.getUUID());
        if (state == null || !state.sliding(now(player)) || mob.distanceTo(player) > reach + rules(player).dodge().distance() + 1) return false;
        return answer(player, state, mob, false) == MoveState.Outcome.DODGED;
    }

    private MoveState.Outcome answer(ServerPlayer player, MoveState state, Mob mob, boolean parryable) {
        MoveRules rules = rules(player);
        MoveState.Outcome outcome = state.blow(rules, now(player), parryable);
        if (outcome == MoveState.Outcome.DODGED) {
            setCounter(player, rules.counter().damage() * cores.get().map(core -> core.counter(player)).orElse(1.0));
            MoveCues.DODGED.play(player, 0.5);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.moves.dodged"));
        } else if (outcome == MoveState.Outcome.PARRIED) {
            stagger(Staggers.Cause.PARRY, mob, player, rules.parry().staggerTicks(), rules.parry().damageTaken());
            MoveCues.PARRIED.play(player, 0.7);
            FightLooks.parried(player, mob);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.moves.parried"));
        }
        if (outcome != MoveState.Outcome.HIT) RpgEvents.post(new BlowAnswered(player, mob, outcome == MoveState.Outcome.PARRIED));
        return outcome;
    }

    /** A blow of the player's own landed: if it was the counter, it is used up, whoever it hit, and staggers a mob. */
    private void struck(LivingEntity target, DamageSource source) {
        if (!(source.getEntity() instanceof ServerPlayer player) || source.getDirectEntity() != player) return;
        MoveState state = states.get(player.getUUID());
        if (state == null || !state.counterOpen(now(player))) return;
        state.counterUsed();
        setCounter(player, 1);
        MoveCues.COUNTER.play(target, 0.6);
        FightLooks.met(player, target, RpgSounds.HIT_HEAVY, "counter");
        if (target instanceof Mob mob) stagger(Staggers.Cause.COUNTER, mob, player, rules(player).counter().staggerTicks(), 1);
    }

    private static void stagger(Staggers.Cause cause, Mob mob, ServerPlayer from, int ticks, double damageTaken) {
        if (mob instanceof Staggers staggers) staggers.stagger(cause, ticks, damageTaken);
        // Others are at least pushed back.
        else mob.push(new Vec3(mob.getX() - from.getX(), 0, mob.getZ() - from.getZ()).normalize().scale(0.6).add(0, 0.2, 0));
    }

    private void closeCounters(MinecraftServer server) {
        states.forEach((id, state) -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null && !state.counterOpen(server.getTickCount())) setCounter(player, 1);
        });
    }

    /** The counter is a stronger attack while it is open, so the game's own blow, with its charge and armor, delivers it. */
    private static void setCounter(ServerPlayer player, double damage) {
        AttributeInstance attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack == null) return;
        if (damage > 1) attack.addOrUpdateTransientModifier(new AttributeModifier(COUNTER, damage - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else attack.removeModifier(COUNTER);
    }

    /** Whether the player's next blow is a counter. For tests. */
    public boolean counterOpen(ServerPlayer player) {
        MoveState state = states.get(player.getUUID());
        return state != null && state.counterOpen(now(player));
    }

    private static int now(ServerPlayer player) {
        return ((ServerLevel) player.level()).getServer().getTickCount();
    }
}
