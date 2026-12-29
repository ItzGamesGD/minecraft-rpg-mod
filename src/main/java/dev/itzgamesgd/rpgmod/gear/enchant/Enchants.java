package dev.itzgamesgd.rpgmod.gear.enchant;

import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.BlowAnswered;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * Small weapon enchanting system (decision 0089): one enchant per player profile, free the first time and
 * {@link #CHANGE_COST} gold to switch afterwards, giving a modest combat reward on parry, dodge or kill while holding
 * the class weapon.
 */
public final class Enchants {
    /** Profile unlock required to open enchanting in play, and the interaction id dialogues call. */
    public static final String UNLOCK = "enchanting";
    /** Currency used when changing enchants. */
    public static final String CURRENCY = Currencies.GOLD;
    /** Gold paid to switch after the first free enchant. */
    public static final int CHANGE_COST = 200;
    /** Minimum ticks between triggers for the same player (1 second). */
    public static final int COOLDOWN_TICKS = 20;
    /** Transient attribute modifier id for speed rewards. */
    public static final Identifier SPEED_MODIFIER = RpgIds.id("enchant_speed");

    /** Sky-blue clear mana dust (never violet, which belongs to the demon king's mana in WORLD.md). */
    private static final DustParticleOptions CLEAR_MANA = new DustParticleOptions(0x7CD6FF, 0.85F);

    public enum Outcome {
        DONE,
        UNKNOWN,
        LOCKED,
        NOT_HELD,
        FIGHTING,
        ALREADY,
        NOT_ENOUGH;

        /** Translation key of what the player reads. */
        public String key() {
            return "message.rpgmod.enchant." + name().toLowerCase(Locale.ROOT);
        }
    }

    private final CombatLookup combat;
    private final Function<ServerPlayer, Optional<ItemStack>> held;
    private final DataFolder<Enchant> enchants = DataFolders.register("enchants", (id, json) -> Enchant.parse(json), Enchants::check);
    private final EnchantWindow window;
    private final Map<UUID, Integer> lastTriggered = new HashMap<>();
    private final Map<UUID, Integer> speedUntil = new HashMap<>();
    /** Told whenever a player's enchant changes, so the class weapon updates its tooltip. */
    private Consumer<ServerPlayer> changed = player -> { };

    /** @param held the class weapon in a player's main hand */
    public Enchants(CombatLookup combat, Function<ServerPlayer, Optional<ItemStack>> held) {
        this.combat = combat;
        this.held = held;
        this.window = new EnchantWindow(this, held);
        Interactions.register(RpgIds.id(UNLOCK), window::openFromTalk);
        Rules.condition("rpgmod:enchanted", fields -> new Enchanted(this));
        RpgEvents.listen(BlowAnswered.class, e -> trigger(e.player(), e.parried() ? Enchant.Trigger.PARRIED : Enchant.Trigger.DODGED));
        RpgEvents.listen(MobKilled.class, e -> trigger(e.player(), Enchant.Trigger.KILLED));
        ServerTickEvents.END_SERVER_TICK.register(this::expireSpeeds);
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> forget(listener.getPlayer()));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) clearSpeed(player);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> clearSpeed(player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> clearRuntime());
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> EnchantCommands.register(dispatcher, this));
    }

    public EnchantWindow window() {
        return window;
    }

    public void whenChanged(Consumer<ServerPlayer> listener) {
        changed = listener;
    }

    private static void check(SortedMap<Identifier, Enchant> files, Consumer<String> problem) {
        Set<Integer> orders = new HashSet<>();
        files.forEach((id, enchant) -> {
            if (!orders.add(enchant.order())) problem.accept(id + " has the order of another enchant");
        });
        if (!Currencies.exists(CURRENCY)) problem.accept("enchanting needs unknown currency " + CURRENCY);
    }

    public Optional<Enchant> enchant(String id) {
        return enchants.get(RpgIds.id(id));
    }

    /** Every enchant in display order, for the window. */
    List<Map.Entry<String, Enchant>> ordered() {
        return enchants.all().entrySet().stream()
                .sorted(Comparator.<Map.Entry<Identifier, Enchant>>comparingInt(e -> e.getValue().order())
                        .thenComparing(e -> e.getKey().getPath()))
                .map(e -> Map.entry(e.getKey().getPath(), e.getValue()))
                .toList();
    }

    /** Every enchant id, for command suggestions. */
    List<String> ids() {
        return ordered().stream().map(Map.Entry::getKey).toList();
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    EnchantState state(ServerPlayer player) {
        return profile(player).section(EnchantState.SECTION);
    }

    public boolean unlocked(ServerPlayer player) {
        return profile(player).unlocks().contains(UNLOCK);
    }

    int money(ServerPlayer player) {
        return profile(player).money(CURRENCY);
    }

    /** Gold required for the player's next enchant choice (0 while the free first enchant is unused). */
    public int cost(ServerPlayer player) {
        return state(player).usedFree() ? CHANGE_COST : 0;
    }

    /** The id currently on the player's weapon, or empty if none or if its file was removed. */
    public Optional<String> currentId(ServerPlayer player) {
        return state(player).chosen().filter(id -> enchant(id).isPresent());
    }

    /** The enchant currently on the player's weapon, or empty if none or removed from data. */
    public Optional<Enchant> current(ServerPlayer player) {
        return currentId(player).flatMap(this::enchant);
    }

    /**
     * Applies or switches to {@code id}, checking unlock, held class weapon, combat state, duplicate choice and gold.
     * Any outcome other than {@link Outcome#DONE} changes nothing.
     */
    public Outcome apply(ServerPlayer player, String id) {
        return apply(player, id, true);
    }

    Outcome apply(ServerPlayer player, String id, boolean requireUnlock) {
        if (enchant(id).isEmpty()) return Outcome.UNKNOWN;
        if (requireUnlock && !unlocked(player)) return Outcome.LOCKED;
        if (held.apply(player).isEmpty()) return Outcome.NOT_HELD;
        if (combat.fighting(player)) return Outcome.FIGHTING;
        if (currentId(player).filter(id::equals).isPresent()) return Outcome.ALREADY;
        int cost = cost(player);
        if (cost > 0 && money(player) < cost) return Outcome.NOT_ENOUGH;
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> {
            PlayerProfile updated = cost > 0 ? p.addMoney(CURRENCY, -cost) : p;
            return updated.withSection(EnchantState.SECTION, new EnchantState(Optional.of(id), true));
        });
        clearSpeed(player);
        changed.accept(player);
        return Outcome.DONE;
    }

    /** For operators and tests: puts this enchant on the player without taking gold or checking unlock. */
    public boolean set(ServerPlayer player, String id) {
        if (enchant(id).isEmpty()) return false;
        change(player, s -> s.withChosen(Optional.of(id), s.usedFree()));
        clearSpeed(player);
        return true;
    }

    /** The first one of the window, as if the player had chosen it for free. */
    void first(ServerPlayer player) {
        ids().stream().findFirst().ifPresent(id -> change(player, s -> new EnchantState(Optional.of(id), true)));
    }

    /** For operators and tests: clears the player's enchant and resets free-use state. */
    public void clear(ServerPlayer player) {
        change(player, s -> EnchantState.NONE);
        clearSpeed(player);
        lastTriggered.remove(player.getUUID());
    }

    private void change(ServerPlayer player, UnaryOperator<EnchantState> edit) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(),
                p -> p.withSection(EnchantState.SECTION, edit.apply(p.section(EnchantState.SECTION))));
        changed.accept(player);
    }

    private void trigger(ServerPlayer player, Enchant.Trigger trigger) {
        if (!player.isAlive() || player.isSpectator()) return;
        Enchant enchant = current(player).orElse(null);
        if (enchant == null || enchant.on() != trigger) return;
        if (held.apply(player).isEmpty()) return;
        int now = player.level().getServer().getTickCount();
        Integer last = lastTriggered.get(player.getUUID());
        if (last != null && now - last < COOLDOWN_TICKS) return;
        lastTriggered.put(player.getUUID(), now);
        giveReward(player, enchant.reward(), now);
        cue(player);
    }

    private void giveReward(ServerPlayer player, Enchant.Reward reward, int now) {
        switch (reward) {
            case Enchant.Reward.Mana mana -> combat.giveMana(player, mana.amount());
            case Enchant.Reward.Health health -> player.heal((float) health.amount());
            case Enchant.Reward.Speed speed -> {
                AttributeInstance movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
                if (movement != null) {
                    movement.addOrUpdateTransientModifier(
                            new AttributeModifier(SPEED_MODIFIER, speed.by(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
                    speedUntil.put(player.getUUID(), now + speed.ticks());
                }
            }
        }
    }

    private static void cue(ServerPlayer player) {
        ServerLevel level = player.level();
        level.sendParticles(CLEAR_MANA, player.getX(), player.getY() + 1.0, player.getZ(), 8, 0.35, 0.35, 0.35, 0);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35F, 1.4F);
    }

    private void expireSpeeds(MinecraftServer server) {
        if (speedUntil.isEmpty()) return;
        int now = server.getTickCount();
        speedUntil.entrySet().removeIf(entry -> {
            if (now < entry.getValue()) return false;
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null) removeSpeedModifier(player);
            return true;
        });
    }

    private void clearSpeed(ServerPlayer player) {
        speedUntil.remove(player.getUUID());
        removeSpeedModifier(player);
    }

    private static void removeSpeedModifier(ServerPlayer player) {
        AttributeInstance movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement != null) movement.removeModifier(SPEED_MODIFIER);
    }

    private void forget(ServerPlayer player) {
        clearSpeed(player);
        lastTriggered.remove(player.getUUID());
        window.forget(player.getUUID());
    }

    private void clearRuntime() {
        speedUntil.clear();
        lastTriggered.clear();
        window.clearVisits();
    }
}
