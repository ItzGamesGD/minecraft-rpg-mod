package dev.itzgamesgd.rpgmod.quest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.DungeonLookup;
import dev.itzgamesgd.rpgmod.core.EscortLookup;
import dev.itzgamesgd.rpgmod.core.FindLookup;
import dev.itzgamesgd.rpgmod.core.HuntLookup;
import dev.itzgamesgd.rpgmod.core.NpcLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.StartLookup;
import dev.itzgamesgd.rpgmod.core.StoryLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.Ambushed;
import dev.itzgamesgd.rpgmod.core.event.BossFightLost;
import dev.itzgamesgd.rpgmod.core.event.Defended;
import dev.itzgamesgd.rpgmod.core.event.DungeonCleared;
import dev.itzgamesgd.rpgmod.core.event.DungeonLost;
import dev.itzgamesgd.rpgmod.core.event.Escorted;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.PlaceEntered;
import dev.itzgamesgd.rpgmod.core.event.RegionEntered;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.event.SceneBegun;
import dev.itzgamesgd.rpgmod.core.event.SceneTold;
import dev.itzgamesgd.rpgmod.core.event.TalkedTo;
import dev.itzgamesgd.rpgmod.core.interact.Saying;
import dev.itzgamesgd.rpgmod.core.interact.Talks;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.core.ui.HudType;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.RpgHuds;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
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
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/**
 * Leads each player through the main {@link Quest}s, one after the other (decision 0036): moves their stage on, shows
 * it as the current objective, gives the rewards. Everything is each player's own, also when they fight together.
 */
public final class Quests implements StoryLookup {
    private static final int SHOW_EVERY_TICKS = 20;
    /** Raiders this near the middle of what they storm are shown, and any that have been on their way for so many ticks. */
    private static final int RAIDERS_NEAR = 26;
    private static final int RAIDERS_COME = 500;
    /** Blocks around the spot a hunting stage names in which what it asks for is looked for. */
    private static final int HUNT_AROUND = 60;
    /** This near the traces, the arrow shows where they lead. */
    private static final double AT_THE_TRACES = 6;

    /** The quest a player is at. {@code index} is the number of the stage. */
    public record Current(Identifier quest, int index, Quest.Stage stage, int count, boolean tried) {
    }

    /** @param waited 0 when it has just come up, 1 while they are about to speak, 2 once they have */
    private record Word(String stage, int waited) {
    }

    private final PlaceLookup places;
    private final TrailLookup trails;
    private final NpcLookup npcs;
    private final DungeonLookup dungeons;
    private final EscortLookup escorts;
    /** Asked for each time: combat starts after quests do. */
    private final Supplier<Optional<HuntLookup>> hunts;
    private final Supplier<Optional<CombatLookup>> combat;
    private final DataFolder<Quest> quests = DataFolders.register("quests", (id, json) -> Quest.parse(json), Quests::check);
    private final Requests requests = new Requests(this::show, this::cleared, player -> current(player).isPresent());
    private final Finds finds;
    private final Traces traces = new Traces();
    private final StoryMenu menu;
    private final HudType<ObjectiveView> hud = RpgHuds.register(RpgIds.id("objective"), ObjectiveView.CODEC);
    /** What each player's screen shows now. */
    private final Map<UUID, Optional<ObjectiveView>> shown = new HashMap<>();
    /** The stage at which someone speaks up by themselves, once: whoever walks out on them has to ask. */
    private final Map<UUID, Word> words = new HashMap<>();
    /** Whose raiders are all still on their way in, and since which tick. */
    private final Map<UUID, Integer> coming = new HashMap<>();
    /** Who is about to leave with somebody, and at which tick it is dark. */
    private final Map<UUID, Integer> leaving = new HashMap<>();

    Quests(PlaceLookup places, TrailLookup trails, NpcLookup npcs, FindLookup shown, DungeonLookup dungeons, EscortLookup escorts, Supplier<Optional<HuntLookup>> hunts, Supplier<Optional<CombatLookup>> combat,
           Supplier<Optional<StartLookup>> start) {
        this.places = places;
        this.trails = trails;
        this.npcs = npcs;
        this.dungeons = dungeons;
        this.escorts = escorts;
        this.hunts = hunts;
        this.combat = combat;
        finds = new Finds(places, shown, this::searched);
        menu = new StoryMenu(this, places, start);
    }

    void install() {
        RpgEvents.listen(PlaceEntered.class, e -> {
            happened(e.player(), stage -> stage.waitsFor(Quest.PLACE_ENTERED, "place", e.place()));
            // Whoever has walked there themselves is not taken along any more.
            current(e.player()).filter(now -> now.stage().walks().equals(Optional.of(e.place()))).ifPresent(now -> end(e.player(), now, effect -> !(effect instanceof Trip)));
        });
        RpgEvents.listen(RegionEntered.class, e -> happened(e.player(), stage -> stage.waitsFor(Quest.REGION_ENTERED, "region", e.region())));
        RpgEvents.listen(TalkedTo.class, e -> happened(e.player(), stage -> stage.waitsFor(Quest.TALKED_TO, "npc", e.npc())));
        RpgEvents.listen(DungeonCleared.class, e -> happened(e.player(), stage -> stage.waitsFor(Quest.DUNGEON_CLEARED, "dungeon", e.dungeon())));
        RpgEvents.listen(SceneBegun.class, e -> happened(e.player(), stage -> stage.waitsFor(Quest.SCENE_BEGUN, "scene", e.scene())));
        RpgEvents.listen(SceneTold.class, e -> happened(e.player(), stage -> stage.waitsFor(Quest.SCENE_TOLD, "scene", e.scene())));
        RpgEvents.listen(Ambushed.class, e -> happened(e.player(), stage -> stage.waitsFor(Quest.AMBUSHED, "ambush", e.ambush())));
        RpgEvents.listen(DungeonLost.class, e -> happened(e.player(), stage -> stage.waitsFor(Quest.DUNGEON_LOST, "dungeon", e.dungeon())));
        RpgEvents.listen(Defended.class, e -> {
            if (e.held()) happened(e.player(), stage -> isWatch(stage, e));
            else lost(e.player(), stage -> isWatch(stage, e));
        });
        RpgEvents.listen(Escorted.class, e -> {
            if (e.arrived()) happened(e.player(), stage -> stage.waitsFor(Quest.ESCORTED, "escort", e.escort()));
            else lost(e.player(), stage -> stage.waitsFor(Quest.ESCORTED, "escort", e.escort()));
        });
        RpgEvents.listen(MobKilled.class, e -> happened(e.player(), stage -> stage.event().equals(Quest.MOB_KILLED) && is(e.mob(), stage.match().get("mob"))));
        RpgEvents.listen(BossFightLost.class, e -> lost(e.player(), stage -> stage.event().equals(Quest.MOB_KILLED) && is(e.boss(), stage.match().get("mob"))));
        Talks.register(new QuestTalk());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            leaving.entrySet().removeIf(entry -> leaves(server, entry.getKey(), entry.getValue()));
            if (server.getTickCount() % Traces.EVERY_TICKS == 0) server.getPlayerList().getPlayers().forEach(this::trace);
            if (server.getTickCount() % SHOW_EVERY_TICKS == 0) server.getPlayerList().getPlayers().forEach(player -> {
                conditionMet(player);
                speakUp(player);
                show(player);
            });
        });
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> profile(listener.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
            shown.remove(listener.getPlayer().getUUID());
            words.remove(listener.getPlayer().getUUID());
            leaving.remove(listener.getPlayer().getUUID());
            coming.remove(listener.getPlayer().getUUID());
            traces.forget(listener.getPlayer().getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            shown.clear();
            words.clear();
            leaving.clear();
            coming.clear();
            traces.clear();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
            register(dispatcher);
            menu.register(dispatcher);
        });
    }

    private static void check(SortedMap<Identifier, Quest> files, Consumer<String> problem) {
        Map<Integer, Identifier> byOrder = new HashMap<>();
        files.forEach((file, quest) -> {
            Identifier other = byOrder.putIfAbsent(quest.order(), file);
            if (other != null) problem.accept(other + " and " + file + " both have order " + quest.order());
            quest.giver().ifPresent(giver -> {
                if (!QuestModule.quests().npcs.knows(giver.npc())) problem.accept(file + " is given by unknown npc " + giver.npc());
                giver.lines().forEach(saying -> saying.check(text -> problem.accept(file + " " + text)));
            });
            for (Quest.Stage stage : quest.stages()) checkGoal(stage, text -> problem.accept(file + " " + text));
            quest.stages().stream().map(Quest.Stage::name).filter(name -> quest.stages().stream().filter(stage -> stage.name().equals(name)).count() > 1).distinct()
                    .forEach(name -> problem.accept(file + " has two stages called " + name));
            Rules.check(quest.rewards(), text -> problem.accept(file + " " + text));
        });
    }

    /** Reports what a stage names that does not exist. */
    static void checkGoal(Quest.Stage stage, Consumer<String> problem) {
        NpcLookup npcs = QuestModule.quests().npcs;
        String npc = stage.match().get("npc");
        if (npc != null && !npcs.knows(npc)) problem.accept("waits for unknown npc " + npc);
        if (stage.target() instanceof Quest.Target.Npc(String at) && !npcs.knows(at)) problem.accept("points to unknown npc " + at);
        stage.lines().values().stream().flatMap(List::stream).forEach(saying -> saying.check(problem));
        if (stage.target() instanceof Quest.Target.Dungeon(String at) && !DataFolders.has("dungeons", RpgIds.id(at))) problem.accept("points to unknown dungeon " + at);
        String material = stage.match().get("material");
        if (material != null && !Materials.exists(material)) problem.accept("asks for unknown material " + material);
        stage.when().ifPresent(when -> when.check(problem));
        Rules.check(stage.effects(), problem);
        String dungeon = stage.match().get("dungeon");
        if (dungeon != null && !DataFolders.has("dungeons", RpgIds.id(dungeon))) problem.accept("waits for unknown dungeon " + dungeon);
        stage.scene().filter(scene -> !DataFolders.has("scenes", RpgIds.id(scene))).ifPresent(scene -> problem.accept("names unknown scene " + scene));
        String defence = stage.match().get("defence");
        if (defence != null && !DataFolders.has("defences", RpgIds.id(defence))) problem.accept("waits for unknown defence " + defence);
        String escort = stage.match().get("escort");
        if (escort != null && !DataFolders.has("escorts", RpgIds.id(escort))) problem.accept("waits for unknown escort " + escort);
        if (stage.target() instanceof Quest.Target.Escort(String at) && !DataFolders.has("escorts", RpgIds.id(at))) problem.accept("points to unknown escort " + at);
        String ambush = stage.match().get("ambush");
        if (ambush != null && !DataFolders.has("ambushes", RpgIds.id(ambush))) problem.accept("waits for unknown ambush " + ambush);
        Finds finds = QuestModule.quests().finds;
        if (stage.target() instanceof Quest.Target.Find(String at) && !finds.knows(at)) problem.accept("points to unknown find " + at);
        String find = stage.match().get("find");
        if (find != null && !finds.knows(find)) problem.accept("waits for unknown find " + find);
        String mob = stage.match().get("mob");
        if (mob != null && !mob.startsWith("#") && !BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(mob))) problem.accept("waits for unknown mob " + mob);
    }

    private static boolean is(Mob mob, String wanted) {
        return is(mob.getType(), wanted);
    }

    private static boolean is(EntityType<?> type, String wanted) {
        if (wanted.startsWith("#")) return type.builtInRegistryHolder().is(TagKey.create(Registries.ENTITY_TYPE, Identifier.parse(wanted.substring(1))));
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).equals(Identifier.parse(wanted));
    }

    /** What the guild asks for (decision 0054). */
    public Requests requests() {
        return requests;
    }

    /** For the client, to say how it is drawn. */
    public HudType<ObjectiveView> hud() {
        return hud;
    }

    private static PlayerProfiles profiles(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer());
    }

    /** Loads the player's profile, setting the 0112 marker and accepting at most the current next quest on old saves. */
    private PlayerProfile profile(ServerPlayer player) {
        PlayerProfile raw = profiles(player).get(player.getUUID());
        if (raw.section(Progress.GIVERS)) return raw;
        PlayerProfile migrated = migrate(quests.all(), raw);
        profiles(player).update(player.getUUID(), p -> migrated);
        return migrated;
    }

    static PlayerProfile migrate(Map<Identifier, Quest> files, PlayerProfile profile) {
        if (profile.section(Progress.GIVERS)) return profile;
        PlayerProfile marked = profile.withSection(Progress.GIVERS, true);
        Map<String, Progress> all = profile.section(Progress.SECTION);
        if (all.isEmpty() && profile.classId().isEmpty()) return marked;
        Optional<Current> next = next(files, profile);
        if (next.isEmpty()) return marked;
        Identifier id = next.get().quest();
        Progress at = all.getOrDefault(id.getPath(), Progress.NONE);
        return at.accepted() ? marked : with(marked, id, new Progress(at.stage(), at.count(), at.finished(), at.tried(), true));
    }

    /** Whether the player has done all of this quest. */
    public boolean finished(ServerPlayer player, String quest) {
        return profile(player).section(Progress.SECTION).getOrDefault(quest, Progress.NONE).finished();
    }

    /** Whether the main path has come to this stage, by its quest and its name: {@code merchant_road.ask} (decision 0081). */
    public boolean reached(ServerPlayer player, String stage) {
        PlayerProfile profile = profile(player);
        Quest quest = quest(stage).orElse(null);
        if (quest == null || profile.classId().isEmpty()) return false;
        Progress at = profile.section(Progress.SECTION).getOrDefault(stage.substring(0, stage.indexOf('.')), Progress.NONE);
        if (at.finished()) return true;
        // Nothing of a quest has begun while an earlier one is not over.
        return current(profile).filter(now -> quests.get(now.quest()).orElseThrow() == quest && now.index() >= quest.before(name(stage)).orElse(Integer.MAX_VALUE)).isPresent();
    }

    /** Whether there is such a stage. */
    boolean knows(String stage) {
        return quest(stage).filter(quest -> quest.before(name(stage)).isPresent()).isPresent();
    }

    private Optional<Quest> quest(String stage) {
        return stage.indexOf('.') < 0 ? Optional.empty() : quests.get(RpgIds.id(stage.substring(0, stage.indexOf('.'))));
    }

    private static String name(String stage) {
        return stage.substring(stage.indexOf('.') + 1);
    }

    /** The active quest the player has started and not finished, or empty while waiting at a giver or once all are finished. */
    public Optional<Current> current(ServerPlayer player) {
        return current(profile(player));
    }

    Optional<Current> current(PlayerProfile profile) {
        return current(quests.all(), profile);
    }

    static Optional<Current> current(Map<Identifier, Quest> files, PlayerProfile profile) {
        PlayerProfile checked = migrate(files, profile);
        Map<String, Progress> all = checked.section(Progress.SECTION);
        return next(files, checked).filter(now -> {
            Quest quest = files.get(now.quest());
            return quest.giver().isEmpty() || all.getOrDefault(now.quest().getPath(), Progress.NONE).started();
        });
    }

    /** The next unfinished quest waiting to be accepted from its giver, if any. */
    Optional<Current> waiting(ServerPlayer player) {
        return waiting(profile(player));
    }

    Optional<Current> waiting(PlayerProfile profile) {
        return waiting(quests.all(), profile);
    }

    static Optional<Current> waiting(Map<Identifier, Quest> files, PlayerProfile profile) {
        PlayerProfile checked = migrate(files, profile);
        Map<String, Progress> all = checked.section(Progress.SECTION);
        return next(files, checked).filter(now -> {
            Quest quest = files.get(now.quest());
            return quest.giver().isPresent() && !all.getOrDefault(now.quest().getPath(), Progress.NONE).started();
        });
    }

    /** The lowest-order quest the player has not finished, whether accepted yet or still waiting at a giver. */
    Optional<Current> next(ServerPlayer player) {
        return next(profile(player));
    }

    Optional<Current> next(PlayerProfile profile) {
        return next(quests.all(), profile);
    }

    static Optional<Current> next(Map<Identifier, Quest> files, PlayerProfile profile) {
        Map<String, Progress> all = profile.section(Progress.SECTION);
        return files.entrySet().stream()
                .filter(e -> !all.getOrDefault(e.getKey().getPath(), Progress.NONE).finished())
                .min(Comparator.comparingInt(e -> e.getValue().order()))
                .map(e -> {
                    Progress at = all.getOrDefault(e.getKey().getPath(), Progress.NONE);
                    // A file that lost stages leaves the player at its last one.
                    int index = Math.min(at.stage(), e.getValue().stages().size() - 1);
                    return new Current(e.getKey(), index, e.getValue().stages().get(index), at.count(), at.tried());
                });
    }

    /** Whether every quest has been finished. */
    public boolean over(ServerPlayer player) {
        return next(player).isEmpty();
    }

    /** Marks a waiting quest as accepted by the player and updates the HUD. */
    void accept(ServerPlayer player, Identifier quest) {
        profiles(player).update(player.getUUID(), p -> {
            Progress at = p.section(Progress.SECTION).getOrDefault(quest.getPath(), Progress.NONE);
            return with(p, quest, new Progress(at.stage(), at.count(), at.finished(), at.tried(), true)).withSection(Progress.GIVERS, true);
        });
        show(player);
    }

    /** Every quest file by its id. */
    Map<Identifier, Quest> files() {
        return quests.all();
    }

    /** The same in the order they are played. */
    List<Map.Entry<Identifier, Quest>> inOrder() {
        return quests.all().entrySet().stream().sorted(Comparator.comparingInt(file -> file.getValue().order())).toList();
    }

    Finds finds() {
        return finds;
    }

    public StoryMenu menu() {
        return menu;
    }

    /** The line the player's screen shows for their active quest stage, without the way there. */
    public Optional<Component> objective(ServerPlayer player) {
        return current(player).map(now -> line(player, now));
    }

    /** Where to go next when no main quest is active yet, if the next quest has a giver. */
    public Optional<Component> guidance(ServerPlayer player) {
        return waiting(player).flatMap(now -> quests.get(now.quest())).flatMap(Quest::giver).map(giver -> Component.translatable(giver.hint()));
    }

    /** Counts it for the current stage, if that stage waited for this, and for the guild's request. */
    private void happened(ServerPlayer player, Predicate<Quest.Stage> waited) {
        requests.happened(player, waited);
        Current now = current(player).orElse(null);
        if (now == null || !waited.test(now.stage())) return;
        if (now.count() + 1 < now.stage().count()) {
            profiles(player).update(player.getUUID(), p -> with(p, now.quest(), new Progress(now.index(), now.count() + 1, false, now.tried(), true)));
            show(player);
        } else {
            complete(player, now);
        }
    }

    /** Ends a stage whose condition holds. */
    private void conditionMet(ServerPlayer player) {
        Current now = current(player).orElse(null);
        if (now == null || profiles(player).get(player.getUUID()).classId().isEmpty()) return;
        if (now.stage().when().filter(when -> when.test(player)).isPresent()) complete(player, now);
    }

    /** Someone who has more to say goes on by themselves, once the player has closed what they were at. */
    private void speakUp(ServerPlayer player) {
        Current now = current(player).orElse(null);
        if (now == null || !now.stage().speaksFirst() || !begun(player) || !player.isAlive() || player.isSpectator() || RpgScreens.anyOpen(player)) return;
        String stage = now.quest() + "/" + now.index();
        Word word = Optional.ofNullable(words.get(player.getUUID())).filter(w -> w.stage().equals(stage)).orElse(new Word(stage, 0));
        // Not in the same breath in which the window closed, and not while someone is still after the player.
        boolean speaks = word.waited() == 1 && combat.get().filter(fights -> fights.fighting(player)).isEmpty() && npcs.talk(player, now.stage().match().get("npc"));
        words.put(player.getUUID(), new Word(stage, speaks ? 2 : Math.max(word.waited(), 1)));
    }

    /** Whether something was in it for the player. */
    private boolean searched(ServerPlayer player, String find) {
        Current now = current(player).filter(at -> at.stage().waitsFor(Quest.SEARCHED, "find", find)).orElse(null);
        List<Component> said = now == null ? requests.searched(player, find).orElse(null) : now.stage().said(Quest.DONE);
        if (said == null) return false;
        if (now != null) complete(player, now);
        boolean opens = finds.place(find).isPresent();
        player.level().playSound(null, player.blockPosition(), opens ? SoundEvents.CHEST_OPEN : SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 0.8F, 1.0F);
        Notices.large(player, Notice.Look.DONE, 120, said.getFirst(), said.stream().skip(1).toArray(Component[]::new));
        return true;
    }

    private static boolean isWatch(Quest.Stage stage, Defended e) {
        return stage.waitsFor(Quest.DEFENDED, "defence", e.defence()) && night(stage) == e.night();
    }

    private static int night(Quest.Stage stage) {
        return Integer.parseInt(stage.match().get("night"));
    }

    /** A fight the stage waits for was lost: from now on it asks to try again. */
    private void lost(ServerPlayer player, Predicate<Quest.Stage> waited) {
        Current now = current(player).orElse(null);
        if (now == null || now.tried() || now.stage().again().isEmpty() || !waited.test(now.stage())) return;
        profiles(player).update(player.getUUID(), p -> with(p, now.quest(), new Progress(now.index(), now.count(), false, true, true)));
        show(player);
    }

    private static PlayerProfile with(PlayerProfile profile, Identifier quest, Progress progress) {
        Map<String, Progress> all = new HashMap<>(profile.section(Progress.SECTION));
        all.put(quest.getPath(), progress);
        return profile.withSection(Progress.SECTION, Map.copyOf(all));
    }

    private void complete(ServerPlayer player, Current now) {
        end(player, now, effect -> true);
    }

    /** Ends the stage, and with the last one the quest. Of its effects only these happen. */
    void end(ServerPlayer player, Current now, Predicate<Effect> happens) {
        Quest quest = quests.get(now.quest()).orElseThrow();
        boolean last = now.index() + 1 >= quest.stages().size();
        // Marked first, so that whatever the effects set off cannot give them a second time.
        profiles(player).update(player.getUUID(), p -> with(p, now.quest(), new Progress(now.index() + 1, 0, last, false, true)).withSection(Progress.GIVERS, true));
        // A card waits until the conversation is closed, in which most of it is handed over.
        Rules.apply(now.stage().effects().stream().filter(happens).toList(), player).ifPresent(gained -> Notices.card(player, Notice.Look.DONE, Component.translatable("message.rpgmod.quest.gained"), gained));
        if (last) finish(player, quest);
        else if (!Notices.quiet(player)) player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 0.8F);
        show(player);
    }

    private void finish(ServerPlayer player, Quest quest) {
        Component gained = Rules.apply(quest.rewards(), player).orElse(Component.empty());
        Component name = Component.translatable(quest.name());
        Notices.large(player, Notice.Look.DONE, 90, RpgSounds.DONE, Component.translatable("message.rpgmod.quest.finished"), name, gained);
        waiting(player).flatMap(next -> quests.get(next.quest())).flatMap(Quest::giver).ifPresent(giver ->
                Notices.card(player, Notice.Look.PLACE, Component.translatable("message.rpgmod.quest.next"), Component.translatable(giver.hint())));
    }

    /** What the npc of the current stage or the next giver says and offers. */
    private final class QuestTalk implements Talks.Topic {
        @Override
        public List<Saying> opening(ServerPlayer player, String npc) {
            Current active = current(player).orElse(null);
            if (active != null) {
                Quest.Stage stage = active.stage();
                if (stage.waitsFor(Quest.TALKED_TO, "npc", npc)) return stage.sayings(Quest.DONE);
                if (stage.waitsFor(Quest.DELIVERED, "npc", npc) || stage.waitsFor(Quest.SET_OUT, "npc", npc)) return stage.sayings(Quest.ASK);
                if (stage.event().equals(Quest.CONDITION) && stage.target().equals(new Quest.Target.Npc(npc))) return stage.sayings(Quest.ASK);
                return List.of();
            }
            return waiting(player)
                    .filter(wait -> quests.get(wait.quest()).flatMap(Quest::giver).filter(g -> g.npc().equals(npc)).isPresent())
                    .map(wait -> {
                        Quest.Giver giver = quests.get(wait.quest()).orElseThrow().giver().orElseThrow();
                        return giver.usesFirstStage() ? wait.stage().sayings(Quest.DONE) : giver.lines();
                    })
                    .orElse(List.of());
        }

        @Override
        public Optional<Talks.Offer> offer(ServerPlayer player, String npc) {
            Current at = current(player).orElse(null);
            if (at != null) {
                if (at.stage().waitsFor(Quest.SET_OUT, "npc", npc)) {
                    return Optional.of(new Talks.Offer(at.stage().said(Quest.OFFER).getFirst(), goer -> setOut(goer, at)));
                }
                return Optional.of(at).filter(now -> now.stage().waitsFor(Quest.DELIVERED, "npc", npc)).map(now -> new Talks.Offer(
                        Component.translatable("dialogue.rpgmod.quest.deliver", Materials.name(now.stage().match().get("material")), now.stage().count()),
                        giver -> deliver(giver, now)));
            }
            return waiting(player)
                    .filter(wait -> quests.get(wait.quest()).flatMap(Quest::giver).filter(g -> g.npc().equals(npc)).isPresent())
                    .map(wait -> {
                        Quest.Giver giver = quests.get(wait.quest()).orElseThrow().giver().orElseThrow();
                        return new Talks.Offer(Component.translatable(giver.offer()), taker -> takeQuest(taker, wait));
                    });
        }

        private Optional<Component> takeQuest(ServerPlayer player, Current offered) {
            if (!waiting(player).equals(Optional.of(offered))) return Optional.empty();
            Quest.Giver giver = quests.get(offered.quest()).orElseThrow().giver().orElseThrow();
            if (giver.usesFirstStage()) {
                complete(player, offered);
                RpgScreens.close(player);
                return Optional.empty();
            }
            accept(player, offered.quest());
            if (giver.done().isPresent()) return Optional.of(Component.translatable(giver.done().get()));
            RpgScreens.close(player);
            return Optional.empty();
        }

        private Optional<Component> setOut(ServerPlayer player, Current offered) {
            if (!offered.equals(current(player).orElse(null))) return Optional.empty();
            RpgScreens.close(player);
            Trip.leave(player);
            leaving.put(player.getUUID(), player.level().getServer().getTickCount() + Trip.DARKENS + 5);
            return Optional.empty();
        }

        private Optional<Component> deliver(ServerPlayer player, Current offered) {
            Current now = current(player).orElse(null);
            if (!offered.equals(now)) return Optional.empty();
            Quest.Stage stage = now.stage();
            String material = stage.match().get("material");
            if (Materials.count(player, material) < stage.count()) return stage.said(Quest.LACKING).stream().findFirst();
            Materials.take(player, material, stage.count());
            complete(player, now);
            return stage.said(Quest.DONE).stream().findFirst();
        }
    }

    /** Ends the stage of someone who has set out, once nobody sees the way. Returns whether that is over. */
    private boolean leaves(MinecraftServer server, UUID id, int at) {
        if (server.getTickCount() < at) return false;
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null && player.isAlive()) current(player).filter(now -> now.stage().event().equals(Quest.SET_OUT)).ifPresent(now -> complete(player, now));
        return true;
    }

    /** Without a class nothing has begun, and nothing goes on outside the RPG overworld. */
    private static boolean begun(ServerPlayer player) {
        return player.level() == player.level().getServer().overworld() && profiles(player).get(player.getUUID()).classId().isPresent();
    }

    @Override
    public Optional<String> scene(ServerPlayer player) {
        if (!begun(player)) return Optional.empty();
        return current(player).flatMap(now -> now.stage().scene())
                .or(() -> waiting(player)
                        .filter(wait -> quests.get(wait.quest()).flatMap(Quest::giver).filter(Quest.Giver::usesFirstStage).isPresent())
                        .flatMap(wait -> wait.stage().scene()));
    }

    @Override
    public Optional<String> ambush(ServerPlayer player) {
        return begun(player) ? current(player).map(now -> now.stage().match().get("ambush")) : Optional.empty();
    }

    @Override
    public Optional<String> escort(ServerPlayer player) {
        return begun(player) ? current(player).map(now -> now.stage().match().get("escort")) : Optional.empty();
    }

    @Override
    public Optional<String> losesIn(ServerPlayer player) {
        // Asked for while they are in there.
        return dungeon(player, Quest.DUNGEON_LOST);
    }

    @Override
    public Optional<String> paysBackIn(ServerPlayer player) {
        return dungeon(player, Quest.DUNGEON_CLEARED);
    }

    private Optional<String> dungeon(ServerPlayer player, String waitsFor) {
        return current(player).map(Current::stage).filter(stage -> stage.event().equals(waitsFor)).map(stage -> stage.match().get("dungeon"));
    }

    @Override
    public Optional<Watch> watch(ServerPlayer player) {
        Current now = begun(player) ? current(player).orElse(null) : null;
        if (now == null) return Optional.empty();
        List<Quest.Stage> stages = quests.get(now.quest()).orElseThrow().stages();
        Quest.Stage found = null;
        for (int i = 0; i < stages.size(); i++) {
            if (!stages.get(i).event().equals(Quest.DEFENDED)) continue;
            found = stages.get(i);
            if (i >= now.index()) break;
        }
        return Optional.ofNullable(found).map(stage -> new Watch(stage.match().get("defence"), night(stage), stage == now.stage()));
    }

    /** Lights up what was dropped on the way to where the player is to go. */
    private void trace(ServerPlayer player) {
        Quest.Stage stage = begun(player) ? current(player).map(Current::stage).orElse(null) : null;
        List<BlockPos> way = stage == null || player.level() != player.level().getServer().overworld() ? List.of() : traces(player, stage);
        if (way.isEmpty()) traces.forget(player.getUUID());
        else if (traces.show(player, way)) {
            Notices.card(player, Notice.Look.PLACE, Component.translatable("message.rpgmod.traces.found"), Component.translatable("message.rpgmod.traces.found.how"));
        }
    }

    /** From where they begin to where they lead, column by column. Empty for a stage without any. */
    private List<BlockPos> traces(ServerPlayer player, Quest.Stage stage) {
        if (stage.traces().isEmpty()) return List.of();
        Quest.Target.Trail from = stage.traces().get().from(), turns = stage.traces().get().turns();
        List<BlockPos> way = new ArrayList<>();
        // The road bends.
        int step = from.at() < turns.at() ? 8 : -8;
        for (int at = from.at(); step > 0 ? at < turns.at() : at > turns.at(); at += step) column(player, new Quest.Target.Trail(from.id(), at)).ifPresent(way::add);
        column(player, turns).ifPresent(way::add);
        column(player, stage.target()).ifPresent(way::add);
        return way;
    }

    /** Brings the screen up to date: one tracked goal, either the active request, active main quest, or next giver guidance. */
    private void show(ServerPlayer player) {
        boolean begun = begun(player);
        Optional<ObjectiveView> view = Optional.empty();
        if (begun) {
            view = requests.tracked(player).flatMap(at -> spot(player, at.target(), at.goal()).map(to -> toward(player, to, at.text(), true)))
                    .or(() -> current(player).flatMap(now -> spot(player, now.stage().target(), Optional.of(now.stage()))
                            .map(to -> toward(player, to, line(player, now), false))))
                    .or(() -> waiting(player).flatMap(wait -> quests.get(wait.quest()).flatMap(Quest::giver).flatMap(giver ->
                            column(player, new Quest.Target.Npc(giver.npc())).map(to -> toward(player, to, Component.translatable(giver.hint()), false)))));
        }
        if (view.equals(shown.getOrDefault(player.getUUID(), Optional.empty())) || !RpgHuds.show(player, hud, view)) return;
        shown.put(player.getUUID(), view);
    }

    /** Whoever has far to go is led along the roads. */
    private ObjectiveView toward(ServerPlayer player, BlockPos to, Component text, boolean request) {
        MinecraftServer server = player.level().getServer();
        return (player.level() == server.overworld() ? trails.toward(server, player.blockPosition(), to) : Optional.<TrailLookup.Next>empty())
                .map(next -> new ObjectiveView(text, next.at().getX(), next.at().getZ(), next.rest(), request))
                .orElseGet(() -> new ObjectiveView(text, to.getX(), to.getZ(), 0, request));
    }

    private Optional<BlockPos> spot(ServerPlayer player, Quest.Target target, Optional<Quest.Stage> stage) {
        // Whoever has come with news stands before the player, not where the stage began.
        Optional<BlockPos> teller = stage.filter(goal -> goal.event().equals(Quest.SCENE_TOLD)).flatMap(goal -> npcs.teller(player, goal.match().get("scene")));
        if (teller.isPresent()) return teller;
        // Someone who goes along is on their way to the player if they are not to be seen.
        return column(player, target).or(() -> target instanceof Quest.Target.Npc(String id) && npcs.knows(id) ? Optional.of(player.blockPosition()) : Optional.empty()).map(at -> stage.flatMap(goal -> hunted(player, goal, at).or(() -> traced(player, goal, at))).orElse(at));
    }

    /** Where what the stage wants killed is, rather than a spot on the road near it (decision 0043). */
    private Optional<BlockPos> hunted(ServerPlayer player, Quest.Stage stage, BlockPos spot) {
        if (stage.event().equals(Quest.DEFENDED)) return raider(player, spot);
        if (!stage.event().equals(Quest.MOB_KILLED)) return Optional.empty();
        return hunts.get().flatMap(lookup -> lookup.nearest(player, type -> is(type, stage.match().get("mob")), spot, HUNT_AROUND));
    }

    /**
     * Of those who come in the night, whoever they are, the nearest: but nobody is sent out to meet them (decision 0079).
     * Until they are near the middle it is the middle, unless they take so long that they must be stuck.
     */
    private Optional<BlockPos> raider(ServerPlayer player, BlockPos middle) {
        Optional<BlockPos> nearest = hunts.get().flatMap(lookup -> lookup.nearest(player, type -> true, middle, 0));
        if (nearest.filter(at -> flat(at, middle) > RAIDERS_NEAR).isEmpty()) {
            coming.remove(player.getUUID());
            return nearest;
        }
        int now = player.level().getServer().getTickCount();
        return now - coming.computeIfAbsent(player.getUUID(), id -> now) < RAIDERS_COME ? Optional.empty() : nearest;
    }

    /** First to where the traces begin, then to where they leave the road; from there on they lead the way. */
    private Optional<BlockPos> traced(ServerPlayer player, Quest.Stage stage, BlockPos spot) {
        return stage.traces().flatMap(traces -> Stream.of(traces.from(), traces.turns()).flatMap(at -> column(player, at).stream())
                .filter(at -> flat(player.blockPosition(), spot) > flat(at, spot) + AT_THE_TRACES).findFirst());
    }

    private static double flat(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    private boolean cleared(ServerPlayer player, String dungeon) {
        return dungeons.cleared(player, dungeon);
    }

    Optional<BlockPos> column(ServerPlayer player, Quest.Target target) {
        MinecraftServer server = player.level().getServer();
        return switch (target) {
            case Quest.Target.Place(String id) -> places.anchor(server, id).map(at -> at.column(0, 0));
            case Quest.Target.Npc(String id) -> npcs.column(player, id);
            case Quest.Target.Dungeon(String id) -> dungeons.way(player, id);
            case Quest.Target.Find(String id) -> finds.column(player, id);
            case Quest.Target.Escort(String id) -> escorts.where(player, id);
            case Quest.Target.Trail(String id, int at) -> trails.column(server, id, at, 0);
        };
    }

    /** Where someone stands who is on a floor of a building. */
    Optional<BlockPos> indoors(ServerLevel level, String npc) {
        return npcs.indoors(level, npc);
    }

    /** The stage's text, with how many there are if it needs more than one. For a delivery that is what the player carries. */
    private static Component line(ServerPlayer player, Current now) {
        Quest.Stage stage = now.stage();
        Component text = Component.translatable(now.tried() ? stage.again().orElse(stage.text()) : stage.text());
        if (stage.count() == 1) return text;
        int have = stage.event().equals(Quest.DELIVERED)
                ? Math.min(stage.count(), Materials.count(player, stage.match().get("material"))) : now.count();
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
        profiles(player).update(player.getUUID(), p -> p.withSection(Progress.SECTION, Map.of()).withSection(Progress.GIVERS, true));
        show(player);
        c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.quest.reset", player.getDisplayName()), true);
        return 1;
    }

    private int skip(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        Current now = current(player).orElse(null);
        if (now != null) {
            complete(player, now);
            c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.quest.skipped", player.getDisplayName(),
                    Component.translatable(now.stage().text())), true);
            return 1;
        }
        Current wait = waiting(player).orElse(null);
        if (wait != null) {
            accept(player, wait.quest());
            c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.quest.skipped", player.getDisplayName(),
                    Component.translatable(wait.stage().text())), true);
            return 1;
        }
        c.getSource().sendFailure(Component.translatable("message.rpgmod.quest.none", player.getDisplayName()));
        return 0;
    }
}
