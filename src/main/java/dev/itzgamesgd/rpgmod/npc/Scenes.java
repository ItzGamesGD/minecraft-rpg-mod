package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RaidLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.StoryLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.interact.Saying;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.phys.Vec3;

/**
 * Plays the {@link Scene}s (decision 0057): the person of the story who turns up around a player, runs, waits and talks, or
 * goes about with them (decision 0085). Everyone has their own, which nobody else sees and which is never saved. Whoever is
 * lost turns up again further on, so nothing can go wrong for good.
 */
public final class Scenes implements Npcs.Others {
    /** Where else a person of the story is to be seen. */
    interface Elsewhere {
        /** They leave what they are at there to go with this player, if they are no farther away. Where they stood. */
        Optional<Vec3> called(ServerPlayer player, String person, double near);

        /** The same person there, to put in a word. */
        Optional<Mannequin> seen(ServerPlayer player, String person);

        /** Where something to be seen has found its ground. */
        default Optional<Vec3> middle(String sight) {
            return Optional.empty();
        }
    }

    final PlaceLookup places;
    final TrailLookup trails;
    final Npcs npcs;
    final Speech speech;
    private final List<Elsewhere> elsewhere = new ArrayList<>();
    /** Asked for each time: quests and combat start after the npcs do. */
    private final Supplier<Optional<StoryLookup>> story;
    final Supplier<Optional<RaidLookup>> raids;
    private final Supplier<Optional<CombatLookup>> combat;
    private final DataFolder<Scene> scenes = DataFolders.register("scenes", (id, json) -> Scene.parse(json), (files, problem) ->
            files.forEach((file, scene) -> scene.check(text -> problem.accept(file + " " + text))));
    final DataFolder<Companion> companions = DataFolders.register("companions", (id, json) -> Companion.parse(json), (files, problem) ->
            files.forEach((file, companion) -> companion.check(text -> problem.accept(file + " " + text))));
    private final Map<UUID, SceneRun> runs = new HashMap<>();
    /** Where whoever has fallen is carried to by the one who was with them. */
    private final Map<UUID, Vec3> carried = new HashMap<>();
    /** Set up by tests, whatever the player's quest says. */
    private final Map<UUID, Scene> staged = new HashMap<>();

    Scenes(PlaceLookup places, TrailLookup trails, Npcs npcs, Speech speech, Supplier<Optional<StoryLookup>> story, Supplier<Optional<RaidLookup>> raids,
           Supplier<Optional<CombatLookup>> combat) {
        this.places = places;
        this.trails = trails;
        this.npcs = npcs;
        this.speech = speech;
        this.story = story;
        this.raids = raids;
        this.combat = combat;
    }

    void tick(MinecraftServer server) {
        int now = server.getTickCount();
        runs.entrySet().removeIf(entry -> {
            boolean gone = server.getPlayerList().getPlayer(entry.getKey()) == null;
            if (gone) entry.getValue().vanish();
            return gone;
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || player.isDeadOrDying()) continue;
            SceneRun run = runs.get(player.getUUID());
            if (now % SceneRun.PLAN_EVERY_TICKS == 0) {
                Optional<String> id = staged.containsKey(player.getUUID()) ? Optional.of("staged") : story.get().flatMap(s -> s.scene(player));
                Scene scene = staged.getOrDefault(player.getUUID(), id.flatMap(file -> scenes.get(RpgIds.id(file))).orElse(null));
                if (run == null && scene != null) runs.put(player.getUUID(), run = new SceneRun(this));
                if (run != null) run.turnTo(player, id.orElse(""), scene, now);
            }
            if (run != null && run.tick(player, now)) runs.remove(player.getUUID());
        }
    }

    void clear() {
        runs.clear();
        carried.clear();
        staged.clear();
    }

    /** Says who else may have one of the people at the moment. */
    void ask(Elsewhere other) {
        elsewhere.add(other);
    }

    Optional<Vec3> called(ServerPlayer player, String person, double near) {
        return elsewhere.stream().flatMap(other -> other.called(player, person, near).stream()).findFirst();
    }

    Optional<Vec3> middle(String sight) {
        return elsewhere.stream().flatMap(other -> other.middle(sight).stream()).findFirst();
    }

    boolean fighting(ServerPlayer player) {
        return combat.get().filter(fights -> fights.fighting(player)).isPresent();
    }

    /** Someone touched it: one can talk with whom one knows, and anybody else says again what they have just said. False if it is none of them. */
    boolean touched(ServerPlayer player, Entity entity) {
        SceneRun run = runs.get(player.getUUID());
        if (run == null || run.figure().filter(entity::equals).isEmpty()) return false;
        run.touched(player);
        return true;
    }

    // ---- whom one knows

    private Optional<SceneRun> with(ServerPlayer player, String person) {
        return Optional.ofNullable(runs.get(player.getUUID())).filter(run -> run.person().equals(person) && run.figure().isPresent());
    }

    /** Whether this person is around this player, and so nowhere else for them. */
    boolean has(ServerPlayer player, String person) {
        return with(player, person).isPresent();
    }

    /** This person is needed elsewhere, and is not seen in two places: they go on there from where they were. */
    Optional<Vec3> leaves(ServerPlayer player, String person) {
        return with(player, person).map(run -> {
            Vec3 at = run.figure().orElseThrow().position();
            run.vanish();
            return at;
        });
    }

    @Override
    public boolean knows(String id) {
        return companions.get(RpgIds.id(id)).isPresent();
    }

    @Override
    public Optional<Npcs.Partner> partner(ServerPlayer player, String id) {
        return with(player, id).flatMap(SceneRun::figure).flatMap(figure -> companions.get(RpgIds.id(id)).flatMap(companion -> npcs.dialogue(companion.dialogue()))
                .map(dialogue -> new Npcs.Partner(id, figure, Component.translatable(Saying.name(id)), dialogue)));
    }

    @Override
    public Optional<BlockPos> column(ServerPlayer player, String id) {
        return with(player, id).flatMap(SceneRun::figure).map(Entity::blockPosition);
    }

    @Override
    public Optional<BlockPos> teller(ServerPlayer player, String scene) {
        return Optional.ofNullable(runs.get(player.getUUID())).filter(run -> run.id().equals(scene)).flatMap(SceneRun::figure).map(Entity::blockPosition);
    }

    @Override
    public Optional<Mannequin> beside(ServerPlayer player, String person) {
        return with(player, person).flatMap(SceneRun::figure).or(() -> elsewhere.stream().flatMap(other -> other.seen(player, person).stream()).findFirst());
    }

    /** Something has happened to this player for which whoever goes along with them has a word. */
    void happened(ServerPlayer player, Companion.On on) {
        Optional.ofNullable(runs.get(player.getUUID())).ifPresent(run -> run.happened(player, on));
    }

    /** Whoever was too strong for them is beaten. */
    void beaten(ServerPlayer player, Mob mob) {
        if (mob.getMaxHealth() >= SceneRun.STRONG) happened(player, Companion.On.BEATEN);
    }

    /** The player falls: whom they know and have beside them takes them away from there. */
    void fell(ServerPlayer player) {
        Optional.ofNullable(runs.get(player.getUUID())).filter(run -> knows(run.person())).flatMap(run -> run.carries(player)).ifPresent(spot -> carried.put(player.getUUID(), spot));
    }

    /** And wakes up there. */
    void respawned(ServerPlayer player) {
        Vec3 spot = carried.remove(player.getUUID());
        SceneRun run = runs.get(player.getUUID());
        ServerLevel level = player.level().getServer().overworld();
        if (spot == null || run == null || player.level() != level) return;
        level.getChunk(BlockPos.containing(spot));
        raids.get().ifPresent(all -> all.callOff(player));
        // See Defences.respawned.
        player.snapTo(spot.x, spot.y, spot.z, player.getYRot(), 0);
        player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), player.getYRot(), 0, true);
        player.setHealth(player.getMaxHealth());
        player.resetFallDistance();
        Fades.show(player, 0, 30, 40);
        run.wakes();
    }

    /** The person who is there for this player. */
    public Optional<Mannequin> figure(ServerPlayer player) {
        return Optional.ofNullable(runs.get(player.getUUID())).flatMap(SceneRun::figure);
    }

    /** Whether that person has got to where the scene leads. */
    public boolean arrived(ServerPlayer player) {
        return Optional.ofNullable(runs.get(player.getUUID())).filter(SceneRun::there).isPresent();
    }

    /** Plays such a file for this player, whatever they are doing, for tests. */
    public void stage(ServerPlayer player, JsonElement scene) {
        staged.put(player.getUUID(), Scene.parse(scene));
    }

    public void unstage(ServerPlayer player) {
        staged.remove(player.getUUID());
        Optional.ofNullable(runs.remove(player.getUUID())).ifPresent(SceneRun::vanish);
    }
}
