package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.combat.moves.MoveCues;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.WeaponLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;

/**
 * What the sword does by itself once upgrades have opened it (decision 0073). Strikes are counted whether they hit or
 * not; with every third one the wide slash and the wave go off together as one blow, so nobody is hit twice by it. The
 * wave only flies if that blow has hit somebody (decision 0079).
 */
public final class Techniques {
    private static final Identifier LAST_BLOW = RpgIds.id("last_blow");
    private static final int THIRD = 3;
    /** Of what the sword leaves in the air. Rather dark, because light adds up: a usual blow is seen many times, and the third one has to stand out. */
    private static final int STEEL = 0x8CA2B6;
    /** A strike counts once the sword is this far recharged. Someone who breaks a block or clicks wildly strikes with less. */
    private static final float CHARGED = 0.6F;
    /** Ticks without a strike after which the count starts over. */
    private static final int FORGOTTEN = 60;
    /** As long as the arm is about on its way. */
    private static final int STRIKING = 10;

    private static volatile Techniques current;

    private static final class State {
        private int strikes;
        private int lastAt = Integer.MIN_VALUE / 2;
        /** Of the attack this strike began with, if it met somebody. */
        private Optional<Hit> hit = Optional.empty();
        /** Whether a sword that waits for its next blow has already been told of that one. */
        private boolean told;
        private Optional<UUID> finishing = Optional.empty();
        private final List<SkillCast> casts = new ArrayList<>();
    }

    private record Hit(UUID target, float charge) {
    }

    private final DataFolder<Technique> files = DataFolders.register("techniques", (id, json) -> Technique.parse(json), (all, problem) -> all.forEach((id, technique) -> {
        if (technique instanceof Technique.ThirdStrike third) third.parts().forEach(part -> part.check(text -> problem.accept(id + " " + text)));
    }));
    private final Supplier<Optional<WeaponLookup>> weapons;
    private final Aftermath aftermath = new Aftermath();
    private final Map<UUID, State> states = new HashMap<>();

    private Techniques(Supplier<Optional<WeaponLookup>> weapons) {
        this.weapons = weapons;
    }

    /** Called once by the combat module. */
    public static Techniques install(Supplier<Optional<WeaponLookup>> weapons) {
        Techniques techniques = new Techniques(weapons);
        current = techniques;
        AttackEntityCallback.EVENT.register((player, level, hand, entity, result) -> {
            if (player instanceof ServerPlayer attacker && !attacker.isSpectator()) techniques.attacks(attacker, entity instanceof LivingEntity target ? target : null);
            return InteractionResult.PASS;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
            if (taken > 0) techniques.landed(entity, source);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(techniques::landed);
        ServerTickEvents.END_SERVER_TICK.register(techniques::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> techniques.states.remove(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            techniques.states.clear();
        });
        return techniques;
    }

    public static Techniques current() {
        return current;
    }

    Aftermath aftermath() {
        return aftermath;
    }

    /** What is open to the player, while the class weapon is in their hand. */
    private Stream<Technique> open(ServerPlayer player) {
        if (ItemMarks.classWeapon(player.getMainHandItem()).isEmpty()) return Stream.empty();
        return weapons.get().stream().flatMap(lookup -> lookup.techniques(player).stream()).flatMap(id -> files.get(RpgIds.id(id)).stream());
    }

    /** Before the game's own blow, which the last blow makes stronger. */
    private void attacks(ServerPlayer player, LivingEntity target) {
        State state = states.computeIfAbsent(player.getUUID(), id -> new State());
        if (target == null) return;
        state.told = false;
        state.hit = Optional.of(new Hit(target.getUUID(), player.getAttackStrengthScale(0.5F)));
        if (!(target instanceof Enemy) || !target.isAlive()) return;
        open(player).filter(Technique.NearlyDead.class::isInstance).map(Technique.NearlyDead.class::cast)
                .filter(last -> target.getHealth() <= target.getMaxHealth() * last.below()).findFirst().ifPresent(last -> {
                    state.finishing = Optional.of(target.getUUID());
                    strengthen(player, last.damage());
                });
    }

    private void landed(LivingEntity target, DamageSource source) {
        if (!(source.getDirectEntity() instanceof ServerPlayer player)) return;
        aftermath.fields().struck(player, target);
        State state = states.get(player.getUUID());
        // Between the attack and the swing there is no blow but the sword's own.
        if (state != null && !state.told && state.hit.filter(hit -> hit.target().equals(target.getUUID()) && hit.charge() >= CHARGED).isPresent()) {
            state.told = true;
            aftermath.charges().landed(player, target);
            aftermath.colds().landed(player, target);
        }
        if (state == null || state.finishing.filter(target.getUUID()::equals).isEmpty()) return;
        state.finishing = Optional.empty();
        strengthen(player, 1);
        MoveCues.FINISHED.play(target, 0.6);
        FightLooks.met(player, target, RpgSounds.FINISHER, "finisher");
    }

    /** Whether they have struck just now. A swing with hardly any strength behind it does not count. */
    public boolean striking(ServerPlayer player) {
        State state = states.get(player.getUUID());
        return state != null && player.level().getServer().getTickCount() - state.lastAt <= STRIKING;
    }

    /** The player has swung what is in their hand. The game reports it after the attack, if there was one. */
    public void struck(ServerPlayer player) {
        State state = states.computeIfAbsent(player.getUUID(), id -> new State());
        Optional<Hit> hit = state.hit;
        state.hit = Optional.empty();
        state.finishing = Optional.empty();
        strengthen(player, 1);
        if (player.isDeadOrDying() || player.isSpectator() || hit.map(Hit::charge).orElseGet(() -> player.getAttackStrengthScale(0.5F)) < CHARGED) return;
        int now = player.level().getServer().getTickCount();
        state.strikes = now - state.lastAt > FORGOTTEN ? 1 : state.strikes + 1;
        state.lastAt = now;
        boolean armed = ItemMarks.classWeapon(player.getMainHandItem()).isPresent();
        boolean third = state.strikes == THIRD;
        List<Technique.ThirdStrike> thirds = third ? open(player).filter(Technique.ThirdStrike.class::isInstance).map(Technique.ThirdStrike.class::cast).toList() : List.of();
        if (armed) {
            // The wide one has its own.
            if (thirds.stream().flatMap(one -> one.parts().stream()).noneMatch(part -> part instanceof SkillPart.Cut cut && cut.wide())) FightLooks.swing(player, state.strikes % 2 == 0, third ? 3.4 : 2.8, third ? 170 : 130, third ? FightLooks.GOLD : STEEL);
            (third ? RpgSounds.SWING_HEAVY : RpgSounds.SWING).play(player, 1, 1);
        }
        if (!third) return;
        state.strikes = 0;
        if (!thirds.isEmpty()) state.casts.add(SkillCast.blow(parts(thirds, false), parts(thirds, true), player.getAttributeValue(Attributes.ATTACK_DAMAGE), aftermath, hit.stream().map(Hit::target).toList()));
    }

    private static List<SkillPart> parts(List<Technique.ThirdStrike> thirds, boolean hits) {
        return thirds.stream().filter(third -> third.hits() == hits).flatMap(third -> third.parts().stream()).toList();
    }

    private void tick(MinecraftServer server) {
        states.forEach((id, state) -> {
            if (state.casts.isEmpty()) return;
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            state.casts.removeIf(cast -> player == null || player.isDeadOrDying() || !cast.run(player));
        });
    }

    private static void strengthen(ServerPlayer player, double damage) {
        AttributeInstance attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack == null) return;
        if (damage > 1) attack.addOrUpdateTransientModifier(new AttributeModifier(LAST_BLOW, damage - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else attack.removeModifier(LAST_BLOW);
    }
}
