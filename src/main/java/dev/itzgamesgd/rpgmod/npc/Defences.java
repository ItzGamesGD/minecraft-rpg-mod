package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RaidLookup;
import dev.itzgamesgd.rpgmod.core.StoryLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.Defended;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.sound.Music;
import dev.itzgamesgd.rpgmod.core.sound.Soundtrack;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Plays the nights of the {@link Defence}s (decision 0070): the screen goes dark and it is night, enemies come in waves,
 * and the people of the place fight them beside the player. Only those in it see the night; the world keeps its day.
 * Whoever falls wakes in the middle of the place, and the night begins once more. One with an opening is a scene first
 * (decision 0072): the players are put where they listen in, and the fight begins with the last word.
 */
public final class Defences implements Scenes.Elsewhere {
    private static final int EVERY_TICKS = 20;
    /** How far from their posts its people go to meet someone. */
    private static final double HOLDS = 14;
    /** From how far its people are there, in blocks from the middle, and until when they stay. */
    private static final double COME = 96;
    private static final double GO = 120;
    /** This far from the middle a night is over for whoever walks away. */
    private static final double LEAVES = 84;
    /** This near someone is there to put in a word. */
    private static final double PRESENT = 24;
    /** Between the last word with somebody and the first of the night. */
    private static final int BREATH = 50;
    /** Whoever has just got up again gets this long. */
    private static final int REST = 20 * 15;
    private static final int DARKENS = 25;
    private static final int BLACK = 30;
    private static final int LIGHTENS = 30;
    private static final int SPOKEN = 70;
    /** From the light coming back until the first word of an opening. */
    private static final int LISTENS = 30;
    private static final long MIDNIGHT = 18000;

    private enum Phase { BEGINS, FALLS, TALK, WAITS, FIGHT, WON, DAWNS }

    /** A night that is on. */
    private final class Running {
        private final int number;
        private final Defence.Night plan;
        private final List<ServerPlayer> players = new ArrayList<>();
        private final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        private final Comers comers;
        /** Whether whoever it begins for has been through its opening before. */
        private final boolean again;
        private final Map<String, Fighter> strangers = new LinkedHashMap<>();
        private int spoken;
        private int speaksAt = LISTENS;
        private Phase phase = Phase.BEGINS;
        private int into;
        private int wave;
        private boolean dark;

        private Running(int number, Defence.Night plan, ServerLevel level, boolean again) {
            this.number = number;
            this.plan = plan;
            this.again = again;
            comers = new Comers(level, raids);
        }

        private void turn(Phase next) {
            phase = next;
            into = 0;
        }
    }

    /** A place with its people in the world. */
    private final class Held {
        private final String id;
        private final Defence plan;
        private final ServerLevel level;
        private final PlaceLookup.Anchor anchor;
        private final Map<String, Fighter> people = new LinkedHashMap<>();
        private final Map<UUID, Integer> breath = new HashMap<>();
        /** Who has fallen in the fight after an opening. */
        private final Set<UUID> knows = new HashSet<>();
        private Running night;

        private Held(String id, Defence plan, ServerLevel level, PlaceLookup.Anchor anchor) {
            this.id = id;
            this.plan = plan;
            this.level = level;
            this.anchor = anchor;
        }

        private double from(Entity one) {
            return one.level() == level ? Math.hypot(one.getX() - anchor.x(), one.getZ() - anchor.z()) : Double.MAX_VALUE;
        }

        private Optional<Vec3> ground(Line.Spot spot) {
            BlockPos column = anchor.column(spot.x(), spot.z());
            return Ground.at(level, column, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, anchor.x(), anchor.z()));
        }

        /** The people who are not there yet, as far as their spots are loaded. */
        private void gather() {
            people.values().removeIf(fighter -> fighter.figure().isRemoved());
            plan.people().forEach((name, who) -> {
                if (!people.containsKey(name)) come(who).ifPresent(fighter -> people.put(name, fighter));
            });
        }

        private Optional<Fighter> come(Defence.Person who) {
            return ground(who.post().at()).map(at -> Fighter.come(level, at, anchor.yaw(who.post().yaw()), new Fighter.Looks(who.name(), who.skin(), who.hand(), who.shield())).hold(HOLDS));
        }

        /** Whoever nobody sees just now is gone. */
        private void scatter() {
            people.values().removeIf(fighter -> {
                boolean unseen = level.players().stream().noneMatch(player -> Sights.notices(player, fighter.figure().position()));
                if (unseen) fighter.figure().discard();
                return unseen;
            });
        }

        private void leave() {
            if (night != null) dismiss(false);
            people.values().forEach(fighter -> fighter.figure().discard());
            people.clear();
        }

        private void say(String text) {
            say(plan.speaker(), text);
        }

        /** Returns how many ticks it takes to read. */
        private int say(String who, String text) {
            Mannequin figure = Optional.ofNullable(night.strangers.get(who)).or(() -> Optional.ofNullable(people.get(who))).map(Fighter::figure).orElse(null);
            int takes = 0;
            for (ServerPlayer player : night.players) {
                if (figure != null) takes = Math.max(takes, speech.show(player, figure, figure.getDisplayName(), Component.translatable(text)) - level.getServer().getTickCount());
                else speech.call(player, Component.translatable(plan.people().get(plan.speaker()).name()), Component.translatable(text));
            }
            return Math.max(takes, SPOKEN);
        }

        // ---- every tick

        private void tick(int now, List<ServerPlayer> watching) {
            if (now % EVERY_TICKS == 0) {
                join(now, watching);
                if (people.size() < plan.people().size() && !watching.isEmpty()) gather();
            }
            if (night != null) step();
            List<Mob> foes = night == null ? List.of() : night.comers.standing();
            List<Fighter> friends = List.copyOf(people.values());
            people.forEach((name, fighter) -> {
                Defence.Person who = plan.people().get(name);
                boolean with = night != null && (who.follows() || !who.fights() && night.phase == Phase.WON);
                fighter.tick(now, who.fights() ? foes : List.of(), friends, with
                        ? night.players.stream().min((a, b) -> Double.compare(a.distanceToSqr(fighter.figure()), b.distanceToSqr(fighter.figure()))) : Optional.empty());
            });
            if (night != null) guards.computeIfAbsent(id, key -> new ArrayList<>()).forEach(guard -> guard.tick(now, foes, friends, Optional.empty()));
            if (now % 10 == 0) seek(foes);
        }

        /** Whoever comes along while it is their night is in it, also one that is on already. */
        private void join(int now, List<ServerPlayer> watching) {
            for (ServerPlayer player : watching) {
                StoryLookup.Watch watch = story.get().flatMap(s -> s.watch(player)).orElseThrow();
                boolean may = watch.now() && player.isAlive() && player.gameMode.isSurvival() && from(player) <= plan.within() && !RpgScreens.anyOpen(player)
                        && level.getDifficulty() != Difficulty.PEACEFUL && people.size() == plan.people().size() && watch.night() <= plan.nights().size();
                if (!may || night != null && (night.players.contains(player) || night.number != watch.night())) {
                    if (!may) breath.computeIfPresent(player.getUUID(), (id, until) -> until > now + BREATH ? until : null);
                    continue;
                }
                if (night != null) {
                    if (night.phase != Phase.WON && night.phase != Phase.DAWNS) enter(player);
                    continue;
                }
                if (now < breath.computeIfAbsent(player.getUUID(), id -> now + BREATH)) continue;
                breath.clear();
                night = new Running(watch.night(), plan.nights().get(watch.night() - 1), level, knows.contains(player.getUUID()));
                enter(player);
                say(night.plan.opening().filter(opening -> night.again).map(Defence.Opening::beginsAgain).orElse(night.plan.begins()));
            }
        }

        private void enter(ServerPlayer player) {
            night.players.add(player);
            hear(player);
            if (night.dark) dark(player);
            if (night.phase == Phase.FIGHT) count(player);
        }

        /** Nothing of the quiet music of the place in such a night, and something else once they come, until the last of them is down. */
        private void hear(ServerPlayer player) {
            boolean fight = night.phase == Phase.FIGHT || night.phase == Phase.WAITS && night.wave > 0;
            Soundtrack.set(player, Soundtrack.Layer.EVENT, Optional.of(plan.music().filter(music -> fight).orElse(Music.SILENCE)));
        }

        /** Whoever fights one foe sees that one's own bar. */
        private void count(ServerPlayer player) {
            if (night.plan.opening().isEmpty()) night.bar.addPlayer(player);
        }

        private void step() {
            for (ServerPlayer player : List.copyOf(night.players)) {
                if (player.isRemoved() || !player.isAlive() || !player.gameMode.isSurvival() || from(player) > LEAVES) lost(player);
            }
            if (night == null) return;
            night.players.forEach(this::hear);
            night.into++;
            switch (night.phase) {
                case BEGINS -> {
                    if (night.into < (night.plan.opening().isPresent() ? 2 * SPOKEN : SPOKEN)) return;
                    night.players.forEach(player -> Fades.show(player, DARKENS, BLACK, LIGHTENS));
                    night.turn(Phase.FALLS);
                }
                case FALLS -> {
                    if (night.into == DARKENS + 5) {
                        night.dark = true;
                        night.players.forEach(this::dark);
                        townsfolk.empty(plan.place(), true);
                        people.values().forEach(Fighter::toPost);
                        guards.put(id, new ArrayList<>(plan.npcs().stream().flatMap(npc -> npcs.figure(level, npc).stream()).map(Fighter::npc).toList()));
                        night.plan.opening().ifPresent(this::set);
                    }
                    if (night.into < DARKENS + BLACK + LIGHTENS) return;
                    night.players.forEach(player -> Notices.large(player, Notice.Look.PLACE, 60, Component.translatable(night.plan.name())));
                    night.turn(night.plan.opening().isPresent() ? Phase.TALK : Phase.WAITS);
                }
                case TALK -> {
                    if (night.into < night.speaksAt) return;
                    List<Defence.Said> lines = night.plan.opening().orElseThrow().lines(night.again);
                    if (night.spoken < lines.size()) {
                        Defence.Said line = lines.get(night.spoken++);
                        night.speaksAt = night.into + say(line.who(), line.text());
                        return;
                    }
                    dismiss(true);
                    // At once: whoever fights stands there already.
                    night.turn(Phase.WAITS);
                    night.into = SPOKEN;
                }
                case WAITS -> {
                    if (night.into < SPOKEN) return;
                    Defence.Wave wave = night.plan.waves().get(night.wave);
                    // Whoever tries again has heard the first of it, and nobody has just vanished.
                    if (night.wave > 0 || !night.again || night.plan.opening().isEmpty()) say(wave.says());
                    night.comers.plan(wave.parties().stream().map(party -> new Comers.Party(() -> ground(party.from()), () -> ground(party.to()), party.mobs())).toList());
                    if (night.plan.opening().isEmpty()) wave.parties().forEach(party -> ground(party.from()).ifPresent(this::horn));
                    night.comers.send(night.players.getFirst());
                    night.players.forEach(this::count);
                    night.turn(Phase.FIGHT);
                }
                case FIGHT -> {
                    int left = night.comers.left();
                    night.bar.setName(Component.translatable("hud.rpgmod.defence", night.wave + 1, night.plan.waves().size(), left));
                    night.bar.setProgress((float) left / night.comers.size());
                    if (left > 0) {
                        if (night.into % EVERY_TICKS == 0) night.comers.send(night.players.getFirst());
                        return;
                    }
                    night.bar.removeAllPlayers();
                    boolean last = ++night.wave == night.plan.waves().size();
                    if (last) say(night.plan.won());
                    night.turn(last ? Phase.WON : Phase.WAITS);
                }
                case WON -> {
                    if (night.into < SPOKEN + 20) return;
                    night.players.forEach(player -> Fades.show(player, DARKENS, BLACK, LIGHTENS));
                    night.turn(Phase.DAWNS);
                }
                case DAWNS -> {
                    if (night.into < DARKENS + 5) return;
                    Running over = night;
                    end();
                    for (ServerPlayer player : over.players) {
                        light(player);
                        player.setHealth(player.getMaxHealth());
                        RpgEvents.post(new Defended(player, id, over.number, true));
                    }
                }
            }
        }

        /** In the dark everyone takes their place for what is about to be said. */
        private void set(Defence.Opening opening) {
            opening.stands().forEach((name, post) -> ground(post.at()).ifPresent(at -> {
                people.get(name).stand(at, anchor.yaw(post.yaw()));
                people.get(name).toPost();
            }));
            opening.strangers().forEach((name, who) -> {
                if (opening.lines(night.again).stream().anyMatch(line -> line.who().equals(name))) come(who).ifPresent(fighter -> night.strangers.put(name, fighter));
            });
            ground(opening.hides().at()).ifPresent(at -> night.players.forEach(player ->
                    player.teleportTo(level, at.x, at.y, at.z, Set.of(), anchor.yaw(opening.hides().yaw()), 0, true)));
        }

        /** The strangers are gone, and the people of the place run to where they belong. */
        private void dismiss(boolean smoke) {
            night.strangers.forEach((name, fighter) -> {
                Mannequin figure = fighter.figure();
                figure.discard();
                if (!smoke || name.equals(night.plan.opening().orElseThrow().fighter())) return;
                level.sendParticles(ParticleTypes.LARGE_SMOKE, figure.getX(), figure.getY() + 1, figure.getZ(), 40, 0.3, 0.6, 0.3, 0.02);
                level.sendParticles(ParticleTypes.WITCH, figure.getX(), figure.getY() + 1, figure.getZ(), 30, 0.3, 0.6, 0.3, 0);
                level.playSound(null, figure.getX(), figure.getY(), figure.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 1, 0.7F);
            });
            night.strangers.clear();
            night.plan.opening().ifPresent(opening -> opening.stands().keySet().forEach(name -> {
                Defence.Post post = plan.people().get(name).post();
                if (people.containsKey(name)) ground(post.at()).ifPresent(at -> people.get(name).stand(at, anchor.yaw(post.yaw())));
            }));
        }

        private void horn(Vec3 at) {
            for (ServerPlayer player : night.players) {
                Vec3 heard = player.getEyePosition().add(at.subtract(player.position()).normalize().scale(12));
                player.connection.send(new ClientboundSoundPacket(SoundEvents.RAID_HORN, SoundSource.HOSTILE, heard.x, heard.y, heard.z, 2, 1,
                        player.getRandom().nextLong()));
            }
        }

        /** Half of them go for the people of the place, unless the player has just struck them. */
        private void seek(List<Mob> foes) {
            if (plan.people().values().stream().noneMatch(Defence.Person::fights)) return;
            for (int i = 0; i < foes.size(); i += 2) {
                Mob mob = foes.get(i);
                if (mob.getLastHurtByMob() instanceof ServerPlayer || mob.getTarget() instanceof Fighter.Figure) continue;
                people.entrySet().stream().filter(one -> plan.people().get(one.getKey()).fights()).map(one -> one.getValue().figure()).filter(figure -> figure.distanceTo(mob) < 18)
                        .min((a, b) -> Double.compare(a.distanceToSqr(mob), b.distanceToSqr(mob))).ifPresent(mob::setTarget);
            }
        }

        // ---- the end

        /** This player is out of it. The others go on. */
        private void lost(ServerPlayer player) {
            int number = night.number;
            boolean fell = !player.isAlive() && !player.isRemoved();
            boolean first = night.players.getFirst() == player;
            if (night.phase == Phase.FIGHT) knows.add(player.getUUID());
            night.players.remove(player);
            night.bar.removePlayer(player);
            Soundtrack.set(player, Soundtrack.Layer.EVENT, Optional.empty());
            // Whoever came for them comes for the next.
            if (first) raids.get().ifPresent(all -> all.callOff(player));
            if (night.players.isEmpty()) end();
            if (player.hasDisconnected()) return;
            if (!fell) light(player);
            else fallen.put(player.getUUID(), this);
            breath.put(player.getUUID(), level.getServer().getTickCount() + REST);
            RpgEvents.post(new Defended(player, id, number, false));
        }

        private void end() {
            if (!night.players.isEmpty()) raids.get().ifPresent(all -> all.callOff(night.players.getFirst()));
            night.bar.removeAllPlayers();
            night.players.forEach(player -> Soundtrack.set(player, Soundtrack.Layer.EVENT, Optional.empty()));
            dismiss(false);
            night = null;
            Optional.ofNullable(guards.remove(id)).ifPresent(all -> all.forEach(Fighter::toPost));
            townsfolk.empty(plan.place(), false);
            people.values().forEach(Fighter::toPost);
        }

        /** Only this player's sky. The game sends the time again only when somebody changes it. */
        private void dark(ServerPlayer player) {
            level.dimensionType().defaultClock().ifPresent(clock -> player.connection.send(
                    new ClientboundSetTimePacket(level.getGameTime(), Map.of(clock, new ClockNetworkState(MIDNIGHT, 0, 0)))));
        }

        private void light(ServerPlayer player) {
            player.connection.send(level.getServer().clockManager().createFullSyncPacket());
        }
    }

    private final PlaceLookup places;
    private final Npcs npcs;
    private final Townsfolk townsfolk;
    private final Speech speech;
    private final Supplier<Optional<StoryLookup>> story;
    private final Supplier<Optional<RaidLookup>> raids;
    private final DataFolder<Defence> defences = DataFolders.register("defences", (id, json) -> Defence.parse(json), (files, problem) ->
            files.forEach((file, defence) -> defence.check(text -> problem.accept(file + " " + text))));
    private final Map<String, Held> held = new HashMap<>();
    private final Map<String, List<Fighter>> guards = new HashMap<>();
    /** Set up by tests, away from any place. */
    private final Set<String> camps = new HashSet<>();
    /** Whoever lies fallen, and where they get up again. */
    private final Map<UUID, Held> fallen = new HashMap<>();

    Defences(PlaceLookup places, Npcs npcs, Townsfolk townsfolk, Speech speech, Supplier<Optional<StoryLookup>> story, Supplier<Optional<RaidLookup>> raids) {
        this.places = places;
        this.npcs = npcs;
        this.townsfolk = townsfolk;
        this.speech = speech;
        this.story = story;
        this.raids = raids;
    }

    void tick(MinecraftServer server) {
        int now = server.getTickCount();
        Map<String, List<ServerPlayer>> watching = new HashMap<>();
        if (now % EVERY_TICKS == 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                story.get().flatMap(s -> s.watch(player)).ifPresent(watch -> watching.computeIfAbsent(watch.defence(), id -> new ArrayList<>()).add(player));
            }
            defences.all().forEach((file, plan) -> settle(server, file.getPath(), plan, watching.getOrDefault(file.getPath(), List.of())));
        }
        List.copyOf(held.values()).forEach(place -> place.tick(now, watching.getOrDefault(place.id, List.of())));
    }

    private void settle(MinecraftServer server, String id, Defence plan, List<ServerPlayer> watching) {
        Held there = held.get(id);
        if (there == null) {
            PlaceLookup.Anchor anchor = watching.isEmpty() ? null : places.anchor(server, plan.place()).orElse(null);
            if (anchor == null) return;
            Held come = new Held(id, plan, server.overworld(), anchor);
            // Whoever only meets there is not there before.
            if (watching.stream().anyMatch(player -> come.from(player) < COME && (!plan.meets() || story.get().flatMap(s -> s.watch(player)).filter(StoryLookup.Watch::now).isPresent()))) held.put(id, come);
            return;
        }
        if (there.night != null) return;
        // Once nobody's story needs them they go back to where they belong, each as soon as nobody sees it.
        if (watching.isEmpty()) there.scatter();
        if (camps.contains(id)) return;
        boolean near = server.overworld().players().stream().anyMatch(player -> there.from(player) < GO);
        if (near && there.plan == plan && !(watching.isEmpty() && there.people.isEmpty())) return;
        there.leave();
        held.remove(id);
    }

    private static Speech.Voice voice(Held place, String name, Fighter fighter) {
        return new Speech.Voice(place.id + "/" + name, fighter.figure(), Component.translatable(place.plan.people().get(name).name()), place.plan.people().get(name).says(), line -> { });
    }

    /** Who of the people has that look and is this near. */
    private Optional<Map.Entry<Held, String>> one(ServerPlayer player, String person, double near) {
        return held.values().stream().flatMap(place -> place.people.entrySet().stream()
                .filter(one -> place.plan.people().get(one.getKey()).skin().equals(person) && !one.getValue().figure().isRemoved()
                        && one.getValue().figure().level() == player.level() && one.getValue().figure().distanceTo(player) < near)
                .map(one -> Map.entry(place, one.getKey()))).findFirst();
    }

    private boolean needed(MinecraftServer server, Held place) {
        return server.getPlayerList().getPlayers().stream().anyMatch(player -> story.get().flatMap(s -> s.watch(player)).filter(watch -> watch.defence().equals(place.id)).isPresent());
    }

    /** Whoever has stood by the place goes on with the story once nobody's needs them there. */
    @Override
    public Optional<Vec3> called(ServerPlayer player, String person, double near) {
        return one(player, person, near).filter(found -> found.getKey().night == null && !needed(player.level().getServer(), found.getKey())).map(found -> {
            Mannequin figure = found.getKey().people.remove(found.getValue()).figure();
            figure.discard();
            return figure.position();
        });
    }

    @Override
    public Optional<Mannequin> seen(ServerPlayer player, String person) {
        return one(player, person, PRESENT).map(found -> found.getKey().people.get(found.getValue()).figure());
    }

    /** Someone touched it. False if it is none of them, or has nothing to say. */
    boolean touched(ServerPlayer player, Entity entity) {
        for (Held place : held.values()) {
            for (Map.Entry<String, Fighter> one : place.people.entrySet()) {
                if (one.getValue().figure() == entity) return place.night == null && speech.answer(player, voice(place, one.getKey(), one.getValue())).isPresent();
            }
        }
        return false;
    }

    /** Someone who fell in the night gets up in the middle of the place. */
    void respawned(ServerPlayer player) {
        Held place = fallen.remove(player.getUUID());
        if (place == null) return;
        BlockPos column = place.anchor.column(place.plan.wakes().at().x(), place.plan.wakes().at().z());
        place.level.getChunk(column);
        BlockPos at = place.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        // The connection still belongs to who fell: the teleport moves the new one only once the client has answered, and
        // asks a client that takes long to load once more, with the way the new one looks.
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, place.anchor.yaw(place.plan.wakes().yaw()), 0);
        player.teleportTo(place.level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), place.anchor.yaw(place.plan.wakes().yaw()), 0, true);
        player.resetFallDistance();
        Fades.show(player, 0, 20, LIGHTENS);
        Notices.card(player, Notice.Look.DANGER, Component.translatable(place.plan.fell().getFirst()), Component.translatable(place.plan.fell().getLast()));
    }

    void forget(ServerPlayer player) {
        fallen.remove(player.getUUID());
        held.values().stream().filter(place -> place.night != null && place.night.players.contains(player)).forEach(place -> place.lost(player));
    }

    void clear() {
        held.clear();
        guards.clear();
        camps.clear();
        fallen.clear();
    }

    /** Holds such a file around another spot than its place in the stead of the one with that id, for tests. */
    public void camp(String id, JsonElement defence, ServerLevel level, BlockPos middle) {
        held.put(id, new Held(id, Defence.parse(defence), level, new PlaceLookup.Anchor(middle.getX(), middle.getZ(), 0)));
        camps.add(id);
    }

    public void breakUp(String id) {
        camps.remove(id);
        Optional.ofNullable(held.remove(id)).ifPresent(Held::leave);
    }

    /** What part of a night this player is in, for tests: {@code FIGHT} and so on. */
    public Optional<String> phase(ServerPlayer player) {
        return held.values().stream().filter(place -> place.night != null && place.night.players.contains(player)).findFirst().map(place -> place.night.phase.name());
    }

    /** Who fights there and the figures they have now, for tests. */
    public Map<String, Mannequin> people(String id) {
        Map<String, Mannequin> people = new LinkedHashMap<>();
        Optional.ofNullable(held.get(id)).ifPresent(place -> place.people.forEach((name, fighter) -> people.put(name, fighter.figure())));
        return people;
    }

    /** How many of the people there are at somebody, for tests. */
    public long fighting(String id) {
        return Optional.ofNullable(held.get(id)).map(place -> place.people.values().stream().filter(Fighter::fighting).count()).orElse(0L);
    }
}
