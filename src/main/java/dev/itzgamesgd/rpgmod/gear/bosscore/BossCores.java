package dev.itzgamesgd.rpgmod.gear.bosscore;

import dev.itzgamesgd.rpgmod.core.BossCoreLookup;
import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.BlowAnswered;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.RuleContext;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.block.Blocks;

/**
 * The boss cores players own (decision 0097): getting them, setting one into the class armor, and what the set one does.
 * Bosses give them with {@code rpgmod:give_core}; whoever had beaten one before there were cores gets its core on joining.
 *
 * <p>Nothing in the game lets a player set one yet: how that is done is still to be designed. {@link #set} has the rules for
 * it, and until then only the operators' command calls it.
 */
public final class BossCores implements BossCoreLookup {
    public enum Outcome {
        DONE, NOT_OWNED, FIGHTING,
        /** One of the three pieces of armor has not come far enough. */
        TOO_HIGH;

        /** Translation key of what the player reads. */
        public String key() {
            return "message.rpgmod.core." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** All that one blow does to where someone stands belongs to it. */
    private static final int ONE_BLOW = 10;
    private static final int NEVER = Integer.MIN_VALUE / 2;

    private static final class Moment {
        private int steadyUntil = NEVER;
        private int steadyAgainAt = NEVER;
        private int stoneUntil = NEVER;
    }

    private final CombatLookup combat;
    private final ToIntFunction<ServerPlayer> grades;
    private final DataFolder<BossCore> cores = DataFolders.register("cores", (id, json) -> BossCore.parse(json), (files, problem) -> files.forEach((id, core) ->
            core.earned().ifPresent(when -> when.check(text -> problem.accept(id + " earned_when " + text)))));
    private final Map<UUID, Moment> moments = new HashMap<>();

    /** @param grades the grade of the player's armor, which is that of its lowest piece, 1 for E */
    public BossCores(CombatLookup combat, ToIntFunction<ServerPlayer> grades) {
        this.combat = combat;
        this.grades = grades;
        Rules.effect("rpgmod:give_core", fields -> new Give(this, fields.text("core"), Rules.effects(fields.list("again"), fields.at("again"))));
        RpgEvents.listen(BlowAnswered.class, this::answered);
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> giveEarned(listener.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> moments.remove(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> moments.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> CoreCommands.register(dispatcher, this));
    }

    Optional<BossCore> core(String id) {
        return cores.get(RpgIds.id(id));
    }

    /** Every core there is. */
    public List<String> ids() {
        return cores.all().keySet().stream().map(Identifier::getPath).toList();
    }

    public static Component name(String id) {
        return Component.translatable("core.rpgmod." + id);
    }

    /** What it does, with its numbers. */
    public Component about(String id) {
        return Component.translatable("core.rpgmod." + id + ".about", core(id).map(core -> core.power().numbers()).orElseGet(() -> new Object[0]));
    }

    private static CoreState state(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).section(CoreState.SECTION);
    }

    private static void change(ServerPlayer player, UnaryOperator<CoreState> change) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.withSection(CoreState.SECTION, change.apply(p.section(CoreState.SECTION))));
    }

    public List<String> owned(ServerPlayer player) {
        return state(player).owned();
    }

    /** The one in the armor, whether or not the armor is still good enough for it. */
    public Optional<String> inArmor(ServerPlayer player) {
        return state(player).set();
    }

    /** Gives it and says so. False if the player has it already: nobody needs two. */
    public boolean give(ServerPlayer player, String id) {
        if (state(player).has(id)) return false;
        change(player, s -> s.with(id));
        Notices.card(player, Notice.Look.DONE, Component.translatable("message.rpgmod.core.found", name(id)), about(id), Component.translatable("message.rpgmod.core.found.how"));
        if (!Notices.quiet(player)) player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 0.6F);
        return true;
    }

    /** What the player has beaten bosses for that had no core then, or whose end they were not there to see. */
    public void giveEarned(ServerPlayer player) {
        cores.all().forEach((id, core) -> {
            if (core.earned().filter(when -> when.test(player)).isPresent()) give(player, id.getPath());
        });
    }

    /** Whether the armor could carry it, owned or not, or why not. */
    private Outcome settable(ServerPlayer player, String id) {
        BossCore core = core(id).orElse(null);
        if (core == null) return Outcome.NOT_OWNED;
        return core.grade() > grades.applyAsInt(player) ? Outcome.TOO_HIGH : Outcome.DONE;
    }

    /** Puts it into the armor in place of the one before, or takes that one out. Never in a fight. */
    public Outcome set(ServerPlayer player, Optional<String> id) {
        if (id.isPresent() && !state(player).has(id.get())) return Outcome.NOT_OWNED;
        if (combat.fighting(player)) return Outcome.FIGHTING;
        Outcome outcome = id.map(core -> settable(player, core)).orElse(Outcome.DONE);
        if (outcome == Outcome.DONE) change(player, s -> s.set(id));
        return outcome;
    }

    /** For operators and tests. */
    public void clear(ServerPlayer player) {
        change(player, s -> CoreState.NONE);
        moments.remove(player.getUUID());
    }

    /** What the set core does, if it is of this kind and the armor can carry it. */
    private <T extends CorePower> Optional<T> power(ServerPlayer player, Class<T> kind) {
        return state(player).set().filter(id -> settable(player, id) == Outcome.DONE).flatMap(this::core).map(BossCore::power).filter(kind::isInstance).map(kind::cast);
    }

    private Moment moment(ServerPlayer player) {
        return moments.computeIfAbsent(player.getUUID(), id -> new Moment());
    }

    private static int now(ServerPlayer player) {
        return player.level().getServer().getTickCount();
    }

    @Override
    public double counter(ServerPlayer player) {
        return power(player, CorePower.Counter.class).map(counter -> 1 + counter.more()).orElse(1.0);
    }

    private void answered(BlowAnswered blow) {
        if (!blow.parried()) return;
        ServerPlayer player = blow.player();
        power(player, CorePower.ParryMana.class).ifPresent(parry -> {
            combat.giveMana(player, parry.mana());
            show(player, ParticleTypes.WITCH, 10, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F);
        });
    }

    /** What is left of a blow that has gone through the armor. One that is hard enough lessens those after it, but not itself. */
    public float blunt(ServerPlayer player, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_ARMOR)) return amount;
        CorePower.Stone stone = power(player, CorePower.Stone.class).orElse(null);
        if (stone == null) return amount;
        Moment moment = moment(player);
        int now = now(player);
        if (now < moment.stoneUntil) return (float) (amount * (1 - stone.less()));
        if (amount >= player.getMaxHealth() * stone.blow()) {
            moment.stoneUntil = now + stone.seconds() * 20;
            show(player, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), 30, SoundEvents.DEEPSLATE_PLACE, 0.6F);
        }
        return amount;
    }

    /** Whether the player stands firm against what is about to push them. */
    public boolean steady(ServerPlayer player) {
        CorePower.Steady steady = power(player, CorePower.Steady.class).orElse(null);
        if (steady == null) return false;
        Moment moment = moment(player);
        int now = now(player);
        if (now < moment.steadyUntil) return true;
        if (now < moment.steadyAgainAt || !combat.striking(player)) return false;
        moment.steadyUntil = now + ONE_BLOW;
        moment.steadyAgainAt = now + steady.every() * 20;
        show(player, ParticleTypes.CRIT, 12, SoundEvents.SHIELD_BLOCK.value(), 0.7F);
        return true;
    }

    /** That it did something, for the player and whoever stands around. */
    private static void show(ServerPlayer player, ParticleOptions particle, int count, SoundEvent sound, float pitch) {
        double middle = player.getY() + player.getBbHeight() * 0.55;
        player.level().sendParticles(particle, player.getX(), middle, player.getZ(), count, 0.35, 0.4, 0.35, 0.05);
        player.level().playSound(null, player.getX(), middle, player.getZ(), sound, SoundSource.PLAYERS, 0.5F, pitch);
    }

    /** @param again what whoever has it already gets in its place */
    private record Give(BossCores cores, String core, List<Effect> again) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            ServerPlayer player = ctx.player();
            if (cores.give(player, core)) ctx.gained(name(core));
            else again.forEach(effect -> effect.apply(ctx));
        }

        @Override
        public Optional<Component> describe() {
            return Optional.of(Component.translatable("reward.rpgmod.core", name(core)));
        }

        @Override
        public void check(Consumer<String> problem) {
            if (cores.core(core).isEmpty()) problem.accept("gives unknown core " + core);
            Rules.check(again, problem);
        }
    }
}
