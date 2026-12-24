package dev.itzgamesgd.rpgmod.combat.status;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassDefinition;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.WeaponLookup;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.HudType;
import dev.itzgamesgd.rpgmod.core.ui.RpgHuds;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

/**
 * What a player sees of themselves (decision 0046): the line at the bottom of the screen, and the window with
 * everything in it. Both follow what happens while they are up. {@code /rpgmod mana <amount>} is for operators.
 */
public final class Status {
    private static final int EVERY_TICKS = 5;
    private static volatile Status current;

    private final Vitals vitals;
    private final Supplier<Optional<WeaponLookup>> weapons;
    private final HudType<StatusLine> hud = RpgHuds.register(RpgIds.id("status"), StatusLine.CODEC);
    /** Nothing can be pressed in it. */
    private final ScreenType<StatusView> screen = RpgScreens.register(RpgIds.id("status"), StatusView.CODEC, (player, action, argument) -> { });
    private final Map<UUID, Optional<StatusLine>> lines = new HashMap<>();
    private final Map<UUID, StatusView> windows = new HashMap<>();

    private Status(Vitals vitals, Supplier<Optional<WeaponLookup>> weapons) {
        this.vitals = vitals;
        this.weapons = weapons;
    }

    public static void install(ClassChoice classes, Supplier<Optional<WeaponLookup>> weapons) {
        Status status = new Status(Vitals.install(classes), weapons);
        current = status;
        PayloadTypeRegistry.serverboundPlay().register(StatusRequest.TYPE, StatusRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StatusRequest.TYPE, (request, context) -> status.open(context.player()));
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

    private void open(ServerPlayer player) {
        view(player).ifPresentOrElse(now -> show(player, now),
                () -> player.sendOverlayMessage(Component.translatable("message.rpgmod.status.no_class")));
    }

    private void show(ServerPlayer player, StatusView now) {
        if (RpgScreens.open(player, screen, now)) windows.put(player.getUUID(), now);
    }

    /** Empty until there is a class. */
    public Optional<StatusLine> line(ServerPlayer player) {
        if (vitals.classOf(player).isEmpty()) return Optional.empty();
        Optional<WeaponLookup.Weapon> weapon = weapon(player);
        return Optional.of(new StatusLine(vitals.mana(player), vitals.maxMana(player), profile(player).money(),
                weapon.map(w -> w.item().getHoverName()), weapon.map(WeaponLookup.Weapon::level).orElse(0)));
    }

    /** Empty until there is a class. */
    public Optional<StatusView> view(ServerPlayer player) {
        return vitals.classOf(player).map(ClassDefinition::name).map(name -> new StatusView(
                new StatusView.Body(name, Mth.ceil(player.getHealth()), Mth.ceil(player.getMaxHealth()), vitals.mana(player), vitals.maxMana(player),
                        player.getArmorValue()),
                weapon(player).map(w -> new StatusView.Weapon(w.item().copy(), w.level(), w.maxLevel(), w.attack())),
                profile(player).money(),
                Materials.ids().stream().map(id -> new StatusView.Material(Materials.stack(id, 1), Materials.count(player.getInventory(), id))).toList(),
                profile(player).unlocks().contains(MoveLessons.MOVES)));
    }

    private Optional<WeaponLookup.Weapon> weapon(ServerPlayer player) {
        return weapons.get().flatMap(lookup -> lookup.of(player));
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }
}
