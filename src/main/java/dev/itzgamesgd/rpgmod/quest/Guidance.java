package dev.itzgamesgd.rpgmod.quest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.PlaceEntered;
import dev.itzgamesgd.rpgmod.core.event.RegionEntered;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import dev.itzgamesgd.rpgmod.core.ui.HudType;
import dev.itzgamesgd.rpgmod.core.ui.RpgHuds;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Keeps each player's stage of every {@link Guide} and shows the first unfinished one as the current objective. */
public final class Guidance {
    private static final int SHOW_EVERY_TICKS = 20;
    /** How many stages of each guide are done. */
    private static final ProfileSection<Map<String, Integer>> DONE =
            new ProfileSection<>("guide", Codec.unboundedMap(Codec.STRING, Codec.INT), Map.of());

    private final PlaceLookup places;
    private final DataFolder<Guide> guides = DataFolders.register("quests", (id, json) -> Guide.parse(json), (files, problem) -> { });
    private final HudType<ObjectiveView> hud = RpgHuds.register(RpgIds.id("objective"), ObjectiveView.CODEC);
    /** What each player's screen shows now. */
    private final Map<UUID, Optional<ObjectiveView>> shown = new HashMap<>();

    Guidance(PlaceLookup places) {
        this.places = places;
    }

    void install() {
        RpgEvents.listen(PlaceEntered.class, e -> happened(e.player(), "rpgmod:place_entered", e.place()));
        RpgEvents.listen(RegionEntered.class, e -> happened(e.player(), "rpgmod:region_entered", e.region()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % SHOW_EVERY_TICKS == 0) server.getPlayerList().getPlayers().forEach(this::show);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> shown.remove(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> shown.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> register(dispatcher));
    }

    /** For the client, to say how it is drawn. */
    public HudType<ObjectiveView> hud() {
        return hud;
    }

    private static int done(PlayerProfile profile, Identifier guide) {
        return profile.section(DONE).getOrDefault(guide.getPath(), 0);
    }

    /** Ends the current stage of every guide that waited for this. */
    private void happened(ServerPlayer player, String event, String value) {
        PlayerProfiles profiles = PlayerProfiles.of(player.level().getServer());
        guides.all().forEach((id, guide) -> profiles.update(player.getUUID(), profile -> {
            int done = done(profile, id);
            if (done >= guide.stages().size() || !guide.stages().get(done).endsWith(event, value)) return profile;
            Map<String, Integer> more = new HashMap<>(profile.section(DONE));
            more.put(id.getPath(), done + 1);
            return profile.withSection(DONE, Map.copyOf(more));
        }));
        show(player);
    }

    /** The stage the player is at, or empty when every guide is finished. */
    public Optional<Guide.Stage> current(ServerPlayer player) {
        PlayerProfile profile = PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
        return guides.all().entrySet().stream().filter(e -> done(profile, e.getKey()) < e.getValue().stages().size()).findFirst()
                .map(e -> e.getValue().stages().get(done(profile, e.getKey())));
    }

    /** Brings the screen up to date. Without a class nothing has begun, and outside the RPG overworld there is no way to point. */
    private void show(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        boolean begun = player.level() == server.overworld() && PlayerProfiles.of(server).get(player.getUUID()).classId().isPresent();
        Optional<ObjectiveView> view = !begun ? Optional.empty() : current(player).flatMap(stage -> places.anchor(server, stage.target())
                .map(at -> new ObjectiveView(Component.translatable(stage.text()), at.x(), at.z())));
        if (view.equals(shown.getOrDefault(player.getUUID(), Optional.empty())) || !RpgHuds.show(player, hud, view)) return;
        shown.put(player.getUUID(), view);
    }

    /** {@code /rpgmod quest reset <player>} (operators) starts the guidance over. */
    private void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("quest").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("reset").then(Commands.argument("player", EntityArgument.player()).executes(this::reset)))));
    }

    private int reset(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        PlayerProfiles.of(c.getSource().getServer()).update(player.getUUID(), p -> p.withSection(DONE, Map.of()));
        show(player);
        c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.quest.reset", player.getDisplayName()), true);
        return 1;
    }
}
