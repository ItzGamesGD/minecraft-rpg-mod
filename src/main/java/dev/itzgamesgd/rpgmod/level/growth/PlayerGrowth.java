package dev.itzgamesgd.rpgmod.level.growth;

import dev.itzgamesgd.rpgmod.core.GrowthLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.Stat;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.LevelGained;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Amount;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.RuleContext;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthEffect;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthVfx;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Levels, experience and stat points (decision 0048). Content gives experience with {@code rpgmod:give_experience} and
 * asks for a level with {@code rpgmod:level_at_least}. Health, attack and defense go onto the player as attributes, so
 * the game's own rules use them; mana and both recoveries are read by whoever keeps them.
 */
public final class PlayerGrowth implements GrowthLookup {
    private static final Identifier FILE = RpgIds.id("player");
    private static final Identifier MODIFIER = RpgIds.id("growth");
    private static final int EVERY_TICKS = 10;

    private final DataFolder<GrowthTable> tables = DataFolders.register("growth", (id, json) -> GrowthTable.parse(json), (files, problem) -> {
        if (!files.keySet().equals(Set.of(FILE))) problem.accept("there must be one file, " + FILE + ", and there are " + files.keySet());
    });

    private record GiveExperience(PlayerGrowth growth, Amount amount) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            int given = amount.roll(ctx.player().getRandom());
            if (growth.give(ctx.player(), given)) ctx.gained(Component.translatable("message.rpgmod.growth.experience", given));
        }

        @Override
        public Optional<Component> describe() {
            return Optional.of(Component.translatable("message.rpgmod.growth.experience", amount.describe()));
        }
    }

    private PlayerGrowth() {
    }

    public static PlayerGrowth install() {
        PlayerGrowth growth = new PlayerGrowth();
        Rules.effect("rpgmod:give_experience", fields -> {
            Amount amount = Amount.parse(fields.get("amount"), fields.at("amount"));
            return new GiveExperience(growth, amount);
        });
        Rules.effect("rpgmod:reach_level", fields -> {
            int level = fields.whole("level", 1, 1000);
            return ctx -> growth.reach(ctx.player(), level);
        });
        Rules.condition("rpgmod:level_at_least", fields -> {
            int level = fields.whole("level", 1, 1000);
            return player -> growth.state(player).level() >= level;
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> growth.show(player));
        // Also after a changed file, a reset profile or whatever else.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % EVERY_TICKS == 0) server.getPlayerList().getPlayers().forEach(growth::show);
        });
        GrowthCommands.install(growth);
        return growth;
    }

    private GrowthTable table() {
        return tables.get(FILE).orElse(GrowthTable.NONE);
    }

    private GrowthState state(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).section(GrowthState.SECTION);
    }

    private void change(ServerPlayer player, UnaryOperator<GrowthState> change) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(),
                p -> p.withSection(GrowthState.SECTION, change.apply(p.section(GrowthState.SECTION))));
        show(player);
    }

    @Override
    public Growth of(ServerPlayer player) {
        GrowthTable table = table();
        GrowthState state = state(player);
        return new Growth(state.level(), state.experience(), table.needed(state.level()), table.points(state), state.spent(), (state.level() - 1) * table.skillPointsPerLevel());
    }

    @Override
    public double bonus(ServerPlayer player, Stat stat) {
        return table().bonus(state(player), stat);
    }

    @Override
    public double perPoint(Stat stat) {
        return table().gain(stat).perPoint();
    }

    @Override
    public boolean spend(ServerPlayer player, Stat stat) {
        if (table().points(state(player)) == 0) return false;
        change(player, state -> state.spend(stat));
        return true;
    }

    /** Gives experience, and the levels it is enough for. False at the highest level, where there is nothing to gather it for. */
    public boolean give(ServerPlayer player, int experience) {
        GrowthTable table = table();
        int before = state(player).level();
        if (table.needed(before) == 0) return false;
        change(player, state -> table.gain(state, experience));
        int now = state(player).level();
        if (now > before) {
            announce(player, now);
            if (!Notices.quiet(player)) GrowthVfx.send(player, GrowthEffect.Kind.LEVEL_UP, 0xFFD36B, "");
            RpgEvents.post(new LevelGained(player, before, now));
        }
        return true;
    }

    /** For operators: this level, no experience and every point free. */
    void set(ServerPlayer player, int level) {
        change(player, state -> new GrowthState(Math.clamp(level, 1, table().maxLevel()), 0, Map.of()));
    }

    /** Gives what is missing to this level, as if it had been gathered. */
    private void reach(ServerPlayer player, int level) {
        while (state(player).level() < level && give(player, table().needed(state(player).level()) - state(player).experience()));
    }

    private void announce(ServerPlayer player, int level) {
        Component points = Component.translatable("message.rpgmod.growth.points", of(player).points(), Component.keybind("key.rpgmod.status"));
        // Most levels are gained between two blows, so it is short.
        Notices.large(player, Notice.Look.LEVEL, 45, RpgSounds.LEVEL_UP, Component.translatable("message.rpgmod.growth.level_up", level), points);
    }

    /** Puts what the player has grown onto them. More health is there to use at once; it is not a wound. */
    private void show(ServerPlayer player) {
        float before = player.getMaxHealth();
        put(player, Attributes.MAX_HEALTH, Stat.HEALTH);
        put(player, Attributes.ATTACK_DAMAGE, Stat.ATTACK);
        put(player, Attributes.ARMOR, Stat.DEFENSE);
        float more = player.getMaxHealth() - before;
        if (more > 0 && player.isAlive()) player.setHealth(player.getHealth() + more);
    }

    /** Saved with the player: their health is read back with it, and without it would be cut to 20 on every join. */
    private void put(ServerPlayer player, Holder<Attribute> attribute, Stat stat) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        double amount = bonus(player, stat);
        AttributeModifier now = instance.getModifier(MODIFIER);
        if (amount == (now == null ? 0 : now.amount())) return;
        if (amount == 0) instance.removeModifier(MODIFIER);
        else instance.addOrReplacePermanentModifier(new AttributeModifier(MODIFIER, amount, AttributeModifier.Operation.ADD_VALUE));
    }
}
