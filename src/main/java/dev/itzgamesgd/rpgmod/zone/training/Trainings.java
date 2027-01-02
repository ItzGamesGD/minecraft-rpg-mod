package dev.itzgamesgd.rpgmod.zone.training;

import dev.itzgamesgd.rpgmod.core.NpcLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.BlowAnswered;
import dev.itzgamesgd.rpgmod.core.event.KillCredits;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.interact.Saying;
import dev.itzgamesgd.rpgmod.core.interact.Talks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The exercises of the training yard (decision 0063): whoever leads into them, the window, who is inside, and what a
 * record is worth. Each player gets a room of their own in a dimension that holds nothing else, and comes back to where
 * they stood.
 */
public final class Trainings {
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, RpgIds.id("training"));
    /** A press in the window; its argument is the exercise. */
    public static final String START = "start";
    /** The id of the way out. */
    static final String LEAVE = "leave_training";
    private static final double REACH = 6;

    private final Supplier<Optional<NpcLookup>> npcs;
    private final DataFolder<Training> trainings = DataFolders.register("training", (id, json) -> Training.parse(json), Trainings::check);
    private final ScreenType<TrainingView> window = RpgScreens.register(RpgIds.id("training"), TrainingView.CODEC, this::pressed);
    private final Map<UUID, String> open = new HashMap<>();
    private final List<TrainingRun> runs = new ArrayList<>();
    private final List<Entity> strays = new ArrayList<>();

    private Trainings(Supplier<Optional<NpcLookup>> npcs) {
        this.npcs = npcs;
    }

    /** Called once by the zone module. The npcs start later than this. */
    public static Trainings install(Supplier<Optional<NpcLookup>> npcs) {
        Trainings all = new Trainings(npcs);
        Talks.register(new Talks.Topic() {
            @Override
            public List<Saying> opening(ServerPlayer player, String npc) {
                return List.of();
            }

            @Override
            public Optional<Talks.Offer> offer(ServerPlayer player, String npc) {
                return all.of(npc).isEmpty() ? Optional.empty() : Optional.of(new Talks.Offer(Component.translatable("dialogue.rpgmod.training"), who -> {
                    all.show(who, npc);
                    return Optional.empty();
                }));
            }
        });
        RpgEvents.listen(BlowAnswered.class, e -> all.run(e.player()).ifPresent(run -> run.answered(e.player(), e.mob(), e.parried(), all)));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
            if (taken > 0 && entity instanceof ServerPlayer player) all.run(player).ifPresent(run -> run.hit(player, source.getEntity(), all));
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
            Optional<TrainingRun> run = all.run(player);
            run.ifPresent(r -> {
                player.setHealth(player.getMaxHealth());
                r.fell(player, all);
            });
            return run.isEmpty();
        });
        ServerTickEvents.END_SERVER_TICK.register(all::tick);
        // What was saved with a chunk is nobody's any more.
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (level.dimension() == DIMENSION && entity.entityTags().contains(KillCredits.PRACTICE) && all.runs.stream().noneMatch(run -> run.owns(entity))) all.strays.add(entity);
        });
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> all.bringBack(listener.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
            all.open.remove(listener.getPlayer().getUUID());
            all.run(listener.getPlayer()).ifPresent(run -> all.stop(server, run));
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((before, player, alive) -> {
            if (before.level().dimension() != DIMENSION) return;
            all.leave(player);
            all.bringBack(player);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            all.open.clear();
            all.runs.clear();
            all.strays.clear();
        });
        return all;
    }

    private static void check(SortedMap<Identifier, Training> files, Consumer<String> problem) {
        files.forEach((id, training) -> {
            training.when().ifPresent(when -> when.check(text -> problem.accept(id + " " + text)));
            training.marks().forEach(mark -> Rules.check(mark.rewards(), text -> problem.accept(id + " " + text)));
            Rules.check(training.teaches(), text -> problem.accept(id + " " + text));
            if (!DataFolders.has("npcs", RpgIds.id(training.npc()))) problem.accept(id + " has unknown npc " + training.npc());
            training.mobs().stream().distinct().filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob)).forEach(mob -> problem.accept(id + " has unknown mob " + mob));
        });
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<TrainingView> window() {
        return window;
    }

    public SortedMap<Identifier, Training> all() {
        return trainings.all();
    }

    private List<Map.Entry<String, Training>> of(String npc) {
        return trainings.all().entrySet().stream().filter(e -> e.getValue().npc().equals(npc)).map(e -> Map.entry(e.getKey().getPath(), e.getValue()))
                .sorted(Comparator.comparingInt(e -> e.getValue().order())).toList();
    }

    private static PlayerProfiles profiles(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer());
    }

    public static TrainingRecord record(ServerPlayer player) {
        return profiles(player).get(player.getUUID()).section(TrainingRecord.SECTION);
    }

    private static void change(ServerPlayer player, TrainingRecord record) {
        profiles(player).update(player.getUUID(), p -> p.withSection(TrainingRecord.SECTION, record));
    }

    /** The one a player is in. */
    public Optional<TrainingRun> run(ServerPlayer player) {
        return runs.stream().filter(run -> run.player.equals(player.getUUID())).findFirst();
    }

    private void tick(MinecraftServer server) {
        strays.forEach(Entity::discard);
        strays.clear();
        for (TrainingRun run : List.copyOf(runs)) {
            ServerPlayer player = server.getPlayerList().getPlayer(run.player);
            // Whoever was taken elsewhere, by a command say, is out of it.
            boolean here = player != null && player.level().dimension() == DIMENSION;
            if (here && run.tick(player.level(), player, this)) continue;
            stop(server, run);
            if (here && player.isAlive()) bringBack(player);
        }
    }

    private void stop(MinecraftServer server, TrainingRun run) {
        runs.remove(run);
        run.clear(server.getLevel(DIMENSION));
    }

    // ---- the window

    public void show(ServerPlayer player, String npc) {
        open.put(player.getUUID(), npc);
        RpgScreens.open(player, window, view(player, npc));
    }

    public TrainingView view(ServerPlayer player, String npc) {
        return new TrainingView(of(npc).stream().map(e -> entry(player, e.getKey(), e.getValue())).toList());
    }

    private static TrainingView.Entry entry(ServerPlayer player, String id, Training training) {
        int best = record(player).best(id);
        Optional<Training.Mark> next = training.marks().stream().filter(mark -> mark.at() > best).findFirst();
        return new TrainingView.Entry(id, Component.translatable(training.name()), Component.translatable(training.name() + ".about", training.numbers()),
                best == 0 ? Component.translatable("screen.rpgmod.training.no_record") : Component.translatable("screen.rpgmod.training.record", count(training, best)),
                next.map(mark -> Component.translatable("screen.rpgmod.training.mark", count(training, mark.at()))),
                next.map(mark -> Rules.describe(mark.rewards())).orElse(List.of()), closed(player, training));
    }

    /** "10 blows", "23 enemies". */
    private static Component count(Training training, int count) {
        return Component.translatable(training.name() + ".count", count);
    }

    private static Optional<Component> closed(ServerPlayer player, Training training) {
        if (player.level().getDifficulty() == Difficulty.PEACEFUL) return Optional.of(Component.translatable("message.rpgmod.training.peaceful"));
        return training.when().filter(when -> !when.test(player)).map(when -> Component.translatable(training.name() + ".locked"));
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        String npc = open.get(player.getUUID());
        if (!action.equals(START)) return;
        Optional<Component> why = npc == null || !near(player, npc) || of(npc).stream().noneMatch(e -> e.getKey().equals(argument))
                ? Optional.of(Component.translatable("message.rpgmod.training.too_far")) : start(player, argument);
        why.ifPresent(player::sendOverlayMessage);
        RpgScreens.close(player, window);
    }

    private boolean near(ServerPlayer player, String npc) {
        MinecraftServer server = player.level().getServer();
        return player.level() == server.overworld() && npcs.get().flatMap(lookup -> lookup.column(server, npc))
                .filter(column -> Math.hypot(player.getX() - column.getX() - 0.5, player.getZ() - column.getZ() - 0.5) <= REACH).isPresent();
    }

    // ---- in and out

    /** Takes a player into a room of their own, wherever they are. Empty if that worked, or why not. */
    public Optional<Component> start(ServerPlayer player, String id) {
        Training training = Optional.ofNullable(Identifier.tryBuild(RpgIds.MOD_ID, id)).flatMap(trainings::get).orElse(null);
        ServerLevel inside = player.level().getServer().getLevel(DIMENSION);
        if (training == null || inside == null || player.level() != player.level().getServer().overworld() || run(player).isPresent()) {
            return Optional.of(Component.translatable("message.rpgmod.training.unknown"));
        }
        Optional<Component> closed = closed(player, training);
        if (closed.isPresent()) return closed;
        TrainingRun run = new TrainingRun(id, training, freeSlot(), player.getUUID());
        if (!run.build(inside)) return Optional.of(Component.translatable("message.rpgmod.training.unknown"));
        change(player, record(player).from(Optional.of(new TrainingRecord.Back(player.position(), player.getYRot()))));
        runs.add(run);
        BlockPos at = run.at(training.start());
        player.stopRiding();
        player.teleportTo(inside, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 180, 0, true);
        player.resetFallDistance();
        player.setHealth(player.getMaxHealth());
        return Optional.empty();
    }

    private int freeSlot() {
        int slot = 0;
        while (true) {
            int candidate = slot;
            if (runs.stream().noneMatch(run -> run.slot == candidate)) return slot;
            slot++;
        }
    }

    /** Someone touched the way out. */
    public void leave(ServerPlayer player) {
        run(player).ifPresent(run -> stop(player.level().getServer(), run));
        if (player.level().dimension() == DIMENSION) bringBack(player);
    }

    /** Whoever is remembered as inside, without a room of their own any more, goes back to where they came from. */
    private void bringBack(ServerPlayer player) {
        TrainingRecord record = record(player);
        if (record.back().isEmpty() && player.level().dimension() != DIMENSION) return;
        ServerLevel level = player.level().getServer().overworld();
        Vec3 at = record.back().map(TrainingRecord.Back::at).orElseGet(() -> Vec3.atBottomCenterOf(level.getRespawnData().pos()));
        change(player, record.from(Optional.empty()));
        player.stopRiding();
        player.teleportTo(level, at.x, at.y, at.z, Set.of(), record.back().map(TrainingRecord.Back::yaw).orElse(0.0F), 0, true);
        player.resetFallDistance();
    }

    /** How it went. */
    void done(TrainingRun run, ServerPlayer player, boolean fell) {
        Training training = run.training;
        TrainingRecord before = record(player);
        int best = before.best(run.id);
        // Counted first, so that nothing the rewards set off can bring them twice.
        change(player, before.reached(run.id, run.count()));
        boolean passed = training.trial().isEmpty() || run.count() >= training.trial().get().answers();
        Component name = Component.translatable(training.name());
        Component count = count(training, run.count());
        Component title = training.trial().isEmpty() ? count : Component.translatable(passed ? "message.rpgmod.training.passed" : "message.rpgmod.training.failed");
        Component below = Component.translatable(run.count() > best ? "message.rpgmod.training.new_record" : "message.rpgmod.training.best", count(training, Math.max(best, run.count())));
        List<Component> lines = new ArrayList<>(List.of(fell ? Component.translatable("message.rpgmod.training.fell") : name, below));
        for (Training.Mark mark : training.marks()) {
            if (mark.at() <= best || mark.at() > run.count()) continue;
            Component gained = Rules.apply(mark.rewards(), player).orElse(Component.empty());
            lines.add(Component.translatable("message.rpgmod.training.reward", count(training, mark.at()), gained));
        }
        if (passed) {
            Notices.large(player, Notice.Look.DONE, 80, RpgSounds.DONE, title, lines.toArray(Component[]::new));
            return;
        }
        Notices.large(player, Notice.Look.DANGER, 80, title, lines.toArray(Component[]::new));
        player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.6F, 1.0F);
    }
}
