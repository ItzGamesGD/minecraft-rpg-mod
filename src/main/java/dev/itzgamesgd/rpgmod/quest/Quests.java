package dev.itzgamesgd.rpgmod.quest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.HuntLookup;
import dev.itzgamesgd.rpgmod.core.NpcLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.BossFightLost;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.PlaceEntered;
import dev.itzgamesgd.rpgmod.core.event.RegionEntered;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.event.TalkedTo;
import dev.itzgamesgd.rpgmod.core.interact.Talks;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.HudType;
import dev.itzgamesgd.rpgmod.core.ui.RpgHuds;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/**
 * Leads each player through the main {@link Quest}s, one after the other (decision 0036): moves their stage on, shows
 * it as the current objective, gives the rewards. Everything is each player's own, also when they fight together.
 */
public final class Quests {
    private static final int SHOW_EVERY_TICKS = 20;
    /** Blocks around the spot a hunting stage names in which what it asks for is looked for. */
    private static final int HUNT_AROUND = 60;

    /** The quest a player is at. {@code index} is the number of the stage. */
    public record Current(Identifier quest, int index, Quest.Stage stage, int count, boolean tried) {
    }

    private final PlaceLookup places;
    private final TrailLookup trails;
    private final NpcLookup npcs;
    /** Asked for each time: combat starts after quests do. */
    private final Supplier<Optional<HuntLookup>> hunts;
    private final DataFolder<Quest> quests = DataFolders.register("quests", (id, json) -> Quest.parse(json), Quests::check);
    private final HudType<ObjectiveView> hud = RpgHuds.register(RpgIds.id("objective"), ObjectiveView.CODEC);
    /** What each player's screen shows now. */
    private final Map<UUID, Optional<ObjectiveView>> shown = new HashMap<>();

    Quests(PlaceLookup places, TrailLookup trails, NpcLookup npcs, Supplier<Optional<HuntLookup>> hunts) {
        this.places = places;
        this.trails = trails;
        this.npcs = npcs;
        this.hunts = hunts;
    }

    void install() {
        RpgEvents.listen(PlaceEntered.class, e -> happened(e.player(), stage -> stage.waitsFor(Quest.PLACE_ENTERED, "place", e.place())));
        RpgEvents.listen(RegionEntered.class, e -> happened(e.player(), stage -> stage.waitsFor(Quest.REGION_ENTERED, "region", e.region())));
        RpgEvents.listen(TalkedTo.class, e -> happened(e.player(), stage -> stage.waitsFor(Quest.TALKED_TO, "npc", e.npc())));
        RpgEvents.listen(MobKilled.class, e -> happened(e.player(), stage -> stage.event().equals(Quest.MOB_KILLED) && is(e.mob(), stage.match().get("mob"))));
        RpgEvents.listen(BossFightLost.class, e -> lost(e.player(), e.boss()));
        Talks.register(new QuestTalk());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % SHOW_EVERY_TICKS == 0) server.getPlayerList().getPlayers().forEach(player -> {
                unlocked(player);
                show(player);
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> shown.remove(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> shown.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> register(dispatcher));
    }

    private static void check(SortedMap<Identifier, Quest> files, Consumer<String> problem) {
        Map<Integer, Identifier> byOrder = new HashMap<>();
        files.forEach((file, quest) -> {
            Identifier other = byOrder.putIfAbsent(quest.order(), file);
            if (other != null) problem.accept(other + " and " + file + " both have order " + quest.order());
            for (Quest.Stage stage : quest.stages()) {
                String npc = stage.match().get("npc");
                if (npc != null && !DataFolders.has("npcs", RpgIds.id(npc))) problem.accept(file + " waits for unknown npc " + npc);
                if (stage.target() instanceof Quest.Target.Npc(String at) && !DataFolders.has("npcs", RpgIds.id(at))) {
                    problem.accept(file + " points to unknown npc " + at);
                }
                String material = stage.match().get("material");
                if (material != null && !Materials.exists(material)) problem.accept(file + " asks for unknown material " + material);
                String mob = stage.match().get("mob");
                if (mob != null && !mob.startsWith("#") && !BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(mob))) {
                    problem.accept(file + " waits for unknown mob " + mob);
                }
            }
            for (String material : quest.rewards().materials().keySet()) {
                if (!Materials.exists(material)) problem.accept(file + " gives unknown material " + material);
            }
        });
    }

    private static boolean is(Mob mob, String wanted) {
        return is(mob.getType(), wanted);
    }

    private static boolean is(EntityType<?> type, String wanted) {
        if (wanted.startsWith("#")) return type.builtInRegistryHolder().is(TagKey.create(Registries.ENTITY_TYPE, Identifier.parse(wanted.substring(1))));
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).equals(Identifier.parse(wanted));
    }

    /** For the client, to say how it is drawn. */
    public HudType<ObjectiveView> hud() {
        return hud;
    }

    private static PlayerProfiles profiles(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer());
    }

    /** The first quest the player has not finished and their stage of it, or empty when all are finished. */
    public Optional<Current> current(ServerPlayer player) {
        Map<String, Progress> all = profiles(player).get(player.getUUID()).section(Progress.SECTION);
        return quests.all().entrySet().stream()
                .filter(e -> !all.getOrDefault(e.getKey().getPath(), Progress.NONE).finished())
                .min(Comparator.comparingInt(e -> e.getValue().order()))
                .map(e -> {
                    Progress at = all.getOrDefault(e.getKey().getPath(), Progress.NONE);
                    // A file that lost stages leaves the player at its last one.
                    int index = Math.min(at.stage(), e.getValue().stages().size() - 1);
                    return new Current(e.getKey(), index, e.getValue().stages().get(index), at.count(), at.tried());
                });
    }

    /** The line the player's screen shows for their stage, without the way there. */
    public Optional<Component> objective(ServerPlayer player) {
        return current(player).map(now -> line(player, now));
    }

    /** Counts it for the current stage, if that stage waited for this. */
    private void happened(ServerPlayer player, Predicate<Quest.Stage> waited) {
        Current now = current(player).orElse(null);
        if (now == null || !waited.test(now.stage())) return;
        if (now.count() + 1 < now.stage().count()) {
            profiles(player).update(player.getUUID(), p -> with(p, now.quest(), new Progress(now.index(), now.count() + 1, false, now.tried())));
            show(player);
        } else {
            complete(player, now);
        }
    }

    /** Ends a stage that waits for an unlock the player has. */
    private void unlocked(ServerPlayer player) {
        Current now = current(player).orElse(null);
        PlayerProfile profile = profiles(player).get(player.getUUID());
        if (now == null || profile.classId().isEmpty() || !now.stage().event().equals(Quest.UNLOCKED)) return;
        if (profile.unlocks().contains(now.stage().match().get("unlock"))) complete(player, now);
    }

    /** A fight the stage waits for was lost: from now on it asks to try again. */
    private void lost(ServerPlayer player, Mob boss) {
        Current now = current(player).orElse(null);
        if (now == null || now.tried() || now.stage().again().isEmpty() || !now.stage().event().equals(Quest.MOB_KILLED)
                || !is(boss, now.stage().match().get("mob"))) return;
        profiles(player).update(player.getUUID(), p -> with(p, now.quest(), new Progress(now.index(), now.count(), false, true)));
        show(player);
    }

    private static PlayerProfile with(PlayerProfile profile, Identifier quest, Progress progress) {
        Map<String, Progress> all = new HashMap<>(profile.section(Progress.SECTION));
        all.put(quest.getPath(), progress);
        return profile.withSection(Progress.SECTION, Map.copyOf(all));
    }

    /** Ends the stage, and with the last one the quest. */
    private void complete(ServerPlayer player, Current now) {
        Quest quest = quests.get(now.quest()).orElseThrow();
        boolean last = now.index() + 1 >= quest.stages().size();
        // The money and the mark that it was given are one change, so there is no way to get it twice.
        profiles(player).update(player.getUUID(), p -> {
            PlayerProfile opened = now.stage().unlock().map(p::withUnlock).orElse(p);
            return with(last ? opened.addMoney(quest.rewards().money()) : opened, now.quest(), new Progress(now.index() + 1, 0, last, false));
        });
        if (last) finish(player, quest);
        else sound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F);
        show(player);
    }

    private static void finish(ServerPlayer player, Quest quest) {
        MutableComponent gained = Component.empty();
        if (quest.rewards().money() > 0) gained.append(Component.translatable("message.rpgmod.hunting.money", quest.rewards().money()));
        quest.rewards().materials().forEach((id, count) -> {
            player.getInventory().placeItemBackInInventory(Materials.stack(id, count), Prediction.SERVER_ONLY);
            if (!gained.getSiblings().isEmpty()) gained.append(Component.literal("   "));
            gained.append(Component.translatable("message.rpgmod.hunting.material", Materials.name(id), count));
        });
        Component name = Component.translatable(quest.name());
        player.connection.send(new ClientboundSetSubtitleTextPacket(gained));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("message.rpgmod.quest.finished")));
        player.sendSystemMessage(Component.translatable("message.rpgmod.quest.finished.line", name, gained));
        sound(player, SoundEvents.PLAYER_LEVELUP, 1.0F);
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.6F, pitch);
    }

    /** What the npc of the current stage says and takes. */
    private final class QuestTalk implements Talks.Topic {
        @Override
        public Optional<Component> opening(ServerPlayer player, String npc) {
            return current(player).map(Current::stage).flatMap(stage -> {
                if (stage.waitsFor(Quest.TALKED_TO, "npc", npc)) return stage.line(Quest.DONE);
                if (stage.waitsFor(Quest.DELIVERED, "npc", npc)) return stage.line(Quest.ASK);
                if (stage.event().equals(Quest.UNLOCKED) && stage.target().equals(new Quest.Target.Npc(npc))) return stage.line(Quest.ASK);
                return Optional.empty();
            }).map(Component::translatable);
        }

        @Override
        public Optional<Talks.Offer> offer(ServerPlayer player, String npc) {
            return current(player).filter(now -> now.stage().waitsFor(Quest.DELIVERED, "npc", npc)).map(now -> new Talks.Offer(
                    Component.translatable("dialogue.rpgmod.quest.deliver", Materials.name(now.stage().match().get("material")), now.stage().count()),
                    giver -> deliver(giver, now)));
        }

        private Optional<Component> deliver(ServerPlayer player, Current offered) {
            Current now = current(player).orElse(null);
            if (!offered.equals(now)) return Optional.empty();
            Quest.Stage stage = now.stage();
            String material = stage.match().get("material");
            if (Materials.count(player.getInventory(), material) < stage.count()) return stage.line(Quest.LACKING).map(Component::translatable);
            Materials.take(player.getInventory(), material, stage.count());
            complete(player, now);
            return stage.line(Quest.DONE).map(Component::translatable);
        }
    }

    /** Brings the screen up to date. Without a class nothing has begun, and outside the RPG overworld there is no way to point. */
    private void show(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        boolean begun = player.level() == server.overworld() && profiles(player).get(player.getUUID()).classId().isPresent();
        Optional<ObjectiveView> view = !begun ? Optional.empty() : current(player).flatMap(now -> column(server, now.stage().target())
                .map(spot -> hunted(player, now.stage(), spot).orElse(spot)).map(at -> new ObjectiveView(line(player, now), at.getX(), at.getZ())));
        if (view.equals(shown.getOrDefault(player.getUUID(), Optional.empty())) || !RpgHuds.show(player, hud, view)) return;
        shown.put(player.getUUID(), view);
    }

    /** Where what the stage wants killed is, rather than a spot on the road near it (decision 0043). */
    private Optional<BlockPos> hunted(ServerPlayer player, Quest.Stage stage, BlockPos spot) {
        if (!stage.event().equals(Quest.MOB_KILLED)) return Optional.empty();
        return hunts.get().flatMap(lookup -> lookup.nearest(player, type -> is(type, stage.match().get("mob")), spot, HUNT_AROUND));
    }

    private Optional<BlockPos> column(MinecraftServer server, Quest.Target target) {
        return switch (target) {
            case Quest.Target.Place(String id) -> places.anchor(server, id).map(at -> at.column(0, 0));
            case Quest.Target.Npc(String id) -> npcs.column(server, id);
            case Quest.Target.Trail(String id, int at) -> trails.column(server, id, at, 0);
        };
    }

    /** The stage's text, with how many there are if it needs more than one. For a delivery that is what the player carries. */
    private static Component line(ServerPlayer player, Current now) {
        Quest.Stage stage = now.stage();
        Component text = Component.translatable(now.tried() ? stage.again().orElse(stage.text()) : stage.text());
        if (stage.count() == 1) return text;
        int have = stage.event().equals(Quest.DELIVERED)
                ? Math.min(stage.count(), Materials.count(player.getInventory(), stage.match().get("material"))) : now.count();
        return Component.translatable("hud.rpgmod.objective.count", text, have, stage.count());
    }

    /**
     * For operators: {@code /rpgmod quest reset <player>} starts every quest over, rewards included, and
     * {@code /rpgmod quest skip <player>} ends the current stage.
     */
    private void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("quest").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("reset").then(Commands.argument("player", EntityArgument.player()).executes(this::reset)))
                .then(Commands.literal("skip").then(Commands.argument("player", EntityArgument.player()).executes(this::skip)))));
    }

    private int reset(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        profiles(player).update(player.getUUID(), p -> p.withSection(Progress.SECTION, Map.of()));
        show(player);
        c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.quest.reset", player.getDisplayName()), true);
        return 1;
    }

    private int skip(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        Current now = current(player).orElse(null);
        if (now == null) {
            c.getSource().sendFailure(Component.translatable("message.rpgmod.quest.none", player.getDisplayName()));
            return 0;
        }
        complete(player, now);
        c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.quest.skipped", player.getDisplayName(),
                Component.translatable(now.stage().text())), true);
        return 1;
    }
}
