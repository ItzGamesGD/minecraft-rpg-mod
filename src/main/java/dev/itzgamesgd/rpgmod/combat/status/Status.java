package dev.itzgamesgd.rpgmod.combat.status;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import dev.itzgamesgd.rpgmod.combat.classes.ClassDefinition;
import dev.itzgamesgd.rpgmod.combat.fight.FloorSpikes;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.combat.skill.Techniques;
import dev.itzgamesgd.rpgmod.core.BossCoreLookup;
import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.GrowthLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RuneLookup;
import dev.itzgamesgd.rpgmod.core.Stat;
import dev.itzgamesgd.rpgmod.core.WeaponLookup;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Good;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.HudType;
import dev.itzgamesgd.rpgmod.core.ui.RpgHuds;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;

/**
 * What a player sees of themselves (decision 0046): the line at the bottom of the screen, and the window with
 * everything in it, where points are spent. Both follow what happens while they are up. {@code /rpgmod mana <amount>} is for operators.
 */
public final class Status implements CombatLookup {
    /** Pressed in the window: a point into the stat the argument names. */
    public static final String SPEND = "spend";
    /** A skill point into the slot the argument counts from 0. */
    public static final String SPEND_SKILL = "spend_skill";
    /** Leads to the window with the runes. */
    public static final String RUNES = "runes";
    private static final int EVERY_TICKS = 5;
    private static volatile Status current;

    private final Vitals vitals;
    private final GrowthLookup growth;
    private final Skills skills;
    private final Supplier<Optional<WeaponLookup>> weapons;
    private final Supplier<Optional<RuneLookup>> runes;
    private final Supplier<Optional<BossCoreLookup>> cores;
    private final HudType<StatusLine> hud = RpgHuds.register(RpgIds.id("status"), StatusLine.CODEC);
    private final ScreenType<StatusView> screen = RpgScreens.register(RpgIds.id("status"), StatusView.CODEC, this::pressed);
    private final Map<UUID, Optional<StatusLine>> lines = new HashMap<>();
    private final Map<UUID, StatusView> windows = new HashMap<>();

    private Status(Vitals vitals, GrowthLookup growth, Skills skills, Supplier<Optional<WeaponLookup>> weapons, Supplier<Optional<RuneLookup>> runes, Supplier<Optional<BossCoreLookup>> cores) {
        this.vitals = vitals;
        this.growth = growth;
        this.skills = skills;
        this.weapons = weapons;
        this.runes = runes;
        this.cores = cores;
    }

    public static Status install(Vitals vitals, GrowthLookup growth, Skills skills, Supplier<Optional<WeaponLookup>> weapons, Supplier<Optional<RuneLookup>> runes, Supplier<Optional<BossCoreLookup>> cores) {
        Status status = new Status(vitals, growth, skills, weapons, runes, cores);
        current = status;
        PayloadTypeRegistry.serverboundPlay().register(StatusRequest.TYPE, StatusRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StatusRequest.TYPE, (request, context) -> status.openStatus(context.player()));
        ServerTickEvents.END_SERVER_TICK.register(status::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> status.forget(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            status.lines.clear();
            status.windows.clear();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("rpgmod")
                .then(Commands.literal("mana").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0)).executes(c -> {
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            status.vitals.setMana(player, IntegerArgumentType.getInteger(c, "amount"));
                            return status.vitals.mana(player);
                        })))));
        return status;
    }

    /** For the client, which draws both, and for tests. */
    public static Status current() {
        return current;
    }

    public Vitals vitals() {
        return vitals;
    }

    public HudType<StatusLine> hud() {
        return hud;
    }

    public ScreenType<StatusView> screen() {
        return screen;
    }

    private void forget(UUID player) {
        lines.remove(player);
        windows.remove(player);
    }

    private void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY_TICKS != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Optional<StatusLine> line = line(player);
            if (!line.equals(lines.getOrDefault(player.getUUID(), Optional.empty())) && RpgHuds.show(player, hud, line)) {
                lines.put(player.getUUID(), line);
            }
            if (!RpgScreens.isOpen(player, screen)) windows.remove(player.getUUID());
            else view(player).filter(now -> !now.equals(windows.get(player.getUUID()))).ifPresent(now -> show(player, now));
        }
    }

    @Override
    public boolean fighting(ServerPlayer player) {
        return vitals.fighting(player);
    }

    @Override
    public Optional<SkillInfo> skill(ServerPlayer player, Identifier skill, int slot) {
        return skills.info(player, skill, slot, value(player, Stat.ATTACK));
    }

    @Override
    public void openStatus(ServerPlayer player) {
        view(player).ifPresentOrElse(now -> show(player, now),
                () -> player.sendOverlayMessage(Component.translatable("message.rpgmod.status.no_class")));
    }

    @Override
    public boolean striking(ServerPlayer player) {
        return skills.casting(player) || Techniques.current().striking(player);
    }

    @Override
    public void giveMana(ServerPlayer player, int amount) {
        vitals.giveMana(player, amount);
    }

    @Override
    public void warnOfSpikes(ServerLevel level, List<AABB> floors, int ticks) {
        floors.forEach(floor -> FloorSpikes.warn(level, floor, ticks));
    }

    @Override
    public void spikes(ServerLevel level, List<AABB> floors, double damage, List<ServerPlayer> players) {
        FloorSpikes.shoot(level, floors, damage, players);
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        if (action.equals(RUNES)) {
            runes.get().ifPresent(r -> r.open(player));
            return;
        }
        boolean spent = switch (action) {
            case SPEND -> Stat.byId(argument).filter(stat -> growth.spend(player, stat)).isPresent();
            case SPEND_SKILL -> argument.matches("[0-9]") && skills.spend(player, Integer.parseInt(argument));
            default -> false;
        };
        if (spent) view(player).ifPresent(now -> show(player, now));
    }

    private void show(ServerPlayer player, StatusView now) {
        if (RpgScreens.open(player, screen, now)) windows.put(player.getUUID(), now);
    }

    /** Empty until there is a class. */
    public Optional<StatusLine> line(ServerPlayer player) {
        if (vitals.classOf(player).isEmpty()) return Optional.empty();
        Optional<WeaponLookup.Weapon> weapon = weapon(player);
        GrowthLookup.Growth grown = growth.of(player);
        return Optional.of(new StatusLine(vitals.mana(player), vitals.maxMana(player),
                grown.level(), grown.experience(), grown.needed(), grown.points() + skills.points(player), money(player),
                Materials.goods(player),
                weapon.map(w -> w.item().getHoverName()), weapon.map(WeaponLookup.Weapon::level).orElse(0)));
    }

    /** Empty until there is a class. */
    public Optional<StatusView> view(ServerPlayer player) {
        return vitals.classOf(player).map(ClassDefinition::name).map(name -> new StatusView(
                new StatusView.Body(name, Mth.ceil(player.getHealth()), Mth.ceil(player.getMaxHealth()), vitals.mana(player), vitals.maxMana(player)),
                growth(player),
                skills.view(player, value(player, Stat.ATTACK)),
                weapon(player).map(w -> new StatusView.Weapon(w.item().copy(), w.level(), w.maxLevel())),
                cores.get().flatMap(lookup -> lookup.of(player)).map(core -> new StatusView.Core(core.item(), core.about(), core.works())),
                Stream.concat(money(player).stream(), Materials.goods(player).stream()).toList(),
                profile(player).unlocks().contains(MoveLessons.MOVES)));
    }

    private static List<Good> money(ServerPlayer player) {
        PlayerProfile profile = profile(player);
        return Currencies.ids().stream().filter(id -> id.equals(Currencies.GOLD) || profile.money(id) > 0).map(id -> Currencies.good(id, profile.money(id))).toList();
    }

    private StatusView.Growth growth(ServerPlayer player) {
        GrowthLookup.Growth now = growth.of(player);
        return new StatusView.Growth(now.level(), now.experience(), now.needed(), now.points(), Arrays.stream(Stat.values())
                .map(stat -> new StatusView.StatNow(stat, value(player, stat), now.spent().getOrDefault(stat, 0), growth.perPoint(stat))).toList());
    }

    private double value(ServerPlayer player, Stat stat) {
        return switch (stat) {
            case HEALTH -> player.getMaxHealth();
            case HEALTH_REGEN -> vitals.recovery(player).health();
            // With the class weapon, whatever is in the hand right now; without it only the player's own 1.
            case ATTACK -> weapon(player).map(WeaponLookup.Weapon::attack).orElse(1.0) + growth.bonus(player, stat);
            case DEFENSE -> player.getAttributeValue(Attributes.ARMOR);
            case MANA -> vitals.maxMana(player);
            case MANA_REGEN -> vitals.recovery(player).mana();
        };
    }

    private Optional<WeaponLookup.Weapon> weapon(ServerPlayer player) {
        return weapons.get().flatMap(lookup -> lookup.of(player));
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }
}
