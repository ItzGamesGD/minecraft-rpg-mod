package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;

/**
 * The people without a name who fill the towns (decision 0061): they stand, sit or walk about and say a line when spoken to.
 * They are there only while someone is near and are never saved, so a changed file or town leaves nobody behind.
 */
public final class Townsfolk implements Npcs.Others {
    /** What people have to talk about who have no name: only what the story gives them. */
    static final Dialogue NOTHING = new Dialogue(List.of(), List.of());
    private static final int CHECK_EVERY_TICKS = 20;
    /** How near someone has to be for a figure to come, and how far for it to go. */
    private static final double COME = 64;
    private static final double GO = 80;
    /** How close someone has to come to be looked at, and to be waited for by someone who walks into them. */
    private static final double LOOK = 5;
    private static final double IN_THE_WAY = 1.8;
    /** After waiting this long they squeeze past. */
    private static final int PATIENCE = 60;
    /** From how far whoever is known here is waved at, how long and how often. */
    private static final double KNOWN = 8;
    private static final int WAVES_TICKS = 34;
    private static final int WAVES_EVERY = 9;
    /** From how far somebody is called over, and how long until they are called again. */
    private static final double CALLED = 11;
    private static final int CALLS_EVERY = 300;
    private static final String TEAM = "rpgmod.townsfolk";

    private static final class Figure extends Mannequin {
        private Figure(ServerLevel level) {
            super(EntityTypes.MANNEQUIN, level);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    private static final class Seat extends Display.BlockDisplay {
        private Seat(ServerLevel level) {
            super(EntityTypes.BLOCK_DISPLAY, level);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    /**
     * Nobody is pushed aside by someone who walks past. The client moves its own player, and what it knows of who pushes
     * whom are the teams. Whoever is gone leaves the team by themselves, except when the server stops.
     */
    static void letPass(Mannequin figure) {
        Scoreboard scoreboard = figure.level().getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(TEAM);
        if (team == null) {
            team = scoreboard.addPlayerTeam(TEAM);
            team.setCollisionRule(Team.CollisionRule.NEVER);
        }
        scoreboard.addPlayerToTeam(figure.getScoreboardName(), team);
    }

    /** Before anyone comes: those of the last time are gone. */
    static void begin(MinecraftServer server) {
        PlayerTeam team = server.getScoreboard().getPlayerTeam(TEAM);
        if (team != null) server.getScoreboard().removePlayerTeam(team);
    }

    /** One of them in the world, with or without a figure at the moment. */
    private final class Resident {
        private final String id;
        private final Town.Person who;
        private final Settlement home;
        private final Vec3 spot;
        private final float yaw;
        private final Route route;
        private Figure figure;
        private Seat seat;
        /** While they speak they stand still, and if they point somewhere they face it. */
        private int speaksUntil = Integer.MIN_VALUE;
        private Optional<Vec3> points = Optional.empty();
        private int wavesUntil = Integer.MIN_VALUE;
        /** Whom they have waved at, and for what. */
        private final Set<String> greeted = new HashSet<>();
        /** Who was called over, and until when that will do. */
        private final Map<UUID, Integer> called = new HashMap<>();
        private int waited;

        private Resident(String id, Town.Person who, Settlement home) {
            this.id = id;
            this.who = who;
            this.home = home;
            List<Vec3> way = who.walk().stream().map(home::at).toList();
            this.spot = way.getFirst().add(0, who.up(), 0);
            this.yaw = home.anchor.yaw(who.yaw());
            this.route = who.walks() ? new Route(way, Math.floorMod(id.hashCode(), 100) / 100.0) : null;
        }

        private Vec3 at() {
            return route == null ? spot : route.at();
        }

        private void check() {
            Vec3 at = at();
            double wanted = figure == null ? COME : GO;
            boolean near = home.level.isPositionEntityTicking(BlockPos.containing(at))
                    && home.level.players().stream().anyMatch(player -> player.distanceToSqr(at) < wanted * wanted);
            near &= !deserted.contains(home.town.place());
            if (figure != null && (figure.isRemoved() || !near)) leave();
            if (figure == null && near && hasRoom()) come();
        }

        /** A world from before the town was dressed has no chair here, or something in the way. */
        private boolean hasRoom() {
            if (route != null) return true;
            BlockPos feet = BlockPos.containing(spot);
            return home.level.getBlockState(feet).getCollisionShape(home.level, feet).isEmpty() != who.sits();
        }

        private void come() {
            Vec3 at = at();
            float facing = route == null ? yaw : route.yaw();
            figure = new Figure(home.level);
            Figures.dress(figure, Optional.of(who.skin()), who.hand(), who.child());
            figure.snapTo(at.x, at.y, at.z, facing, 0);
            figure.setYHeadRot(facing);
            figure.setYBodyRot(facing);
            if (who.sits()) {
                seat = new Seat(home.level);
                seat.snapTo(at.x, at.y, at.z, facing, 0);
                home.level.addFreshEntity(seat);
                figure.startRiding(seat, true, false);
            }
            home.level.addFreshEntity(figure);
            letPass(figure);
        }

        private void leave() {
            if (figure != null) figure.discard();
            if (seat != null) seat.discard();
            figure = null;
            seat = null;
        }

        private void tick(int now) {
            if (figure == null || figure.isRemoved()) return;
            if (now % 10 == 0 && now >= speaksUntil && figure.getRandom().nextInt(3) == 0) greet(now);
            if (now < wavesUntil && (wavesUntil - now) % WAVES_EVERY == 0) figure.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            if (now < speaksUntil) {
                points.ifPresentOrElse(this::face, () -> look(route == null ? yaw : figure.getYRot()));
                return;
            }
            if (route == null) {
                if (figure.getYRot() != yaw) figure.setYRot(yaw);
                look(yaw);
                return;
            }
            Vec3 before = route.at();
            float ahead = route.yaw();
            waited = inTheWay(ahead) ? waited + 1 : 0;
            if (waited > 0 && waited < PATIENCE || !home.level.isPositionEntityTicking(BlockPos.containing(before)) || !route.walk(who.speed(), figure.getRandom())) {
                look(figure.getYRot());
                return;
            }
            float facing = Mth.approachDegrees(figure.getYRot(), ahead, 15);
            Vec3 at = route.at();
            figure.snapTo(at.x, at.y, at.z, facing, 0);
            figure.setYHeadRot(facing);
        }

        /** Waves at someone who has done something for the town or could do something for them, if they come from the front. */
        private void greet(int now) {
            for (ServerPlayer player : home.level.players()) {
                double far = player.distanceToSqr(figure);
                if (far > CALLED * CALLED || Math.abs(Mth.wrapDegrees(Figures.toward(figure, player.getX(), player.getZ()) - figure.getYRot())) > 80) continue;
                if (now >= called.getOrDefault(player.getUUID(), 0) && who.calls().filter(calls -> calls.test(player)).isPresent()) {
                    called.put(player.getUUID(), now + CALLS_EVERY);
                    wave(now, player);
                    return;
                }
                if (far > KNOWN * KNOWN) continue;
                for (int i = home.town.greets().size() - 1; i >= 0; i--) {
                    if (greeted.contains(player.getUUID() + "/" + i) || !home.town.greets().get(i).test(player)) continue;
                    // What came before is old by now.
                    for (int j = 0; j <= i; j++) greeted.add(player.getUUID() + "/" + j);
                    wave(now, player);
                    return;
                }
            }
        }

        private void wave(int now, ServerPlayer player) {
            speaksUntil = now + WAVES_TICKS;
            wavesUntil = now + WAVES_TICKS;
            points = Optional.of(player.position());
        }

        private void look(float body) {
            Figures.look(figure, body, figure.level().getNearestPlayer(figure, LOOK));
        }

        private boolean inTheWay(float ahead) {
            Player player = figure.level().getNearestPlayer(figure, IN_THE_WAY);
            return player != null && Math.abs(Mth.wrapDegrees(Figures.toward(figure, player.getX(), player.getZ()) - ahead)) < 70;
        }

        private void face(Vec3 there) {
            float to = Figures.toward(figure, there.x, there.z);
            // Someone on a chair only turns the head.
            if (seat != null) {
                figure.setYHeadRot(Mth.approachDegrees(figure.getYHeadRot(), yaw + Mth.clamp(Mth.wrapDegrees(to - yaw), -80, 80), 25));
                return;
            }
            figure.setYRot(Mth.approachDegrees(figure.getYRot(), to, 25));
            figure.setYHeadRot(figure.getYRot());
        }

        private String name() {
            return home.id + "/" + id;
        }

        private Npcs.Partner partner() {
            return new Npcs.Partner(name(), figure, who.called().<Component>map(Component::translatable).orElse(Component.translatable("townsfolk.rpgmod." + home.id)), NOTHING);
        }

        private Speech.Voice voice() {
            return new Speech.Voice(name(), figure, who.called().<Component>map(Component::translatable).orElse(Component.translatable("townsfolk.rpgmod." + home.id)), who.says(), line -> {
                speaksUntil = home.level.getServer().getTickCount() + 60;
                points = line.toward().flatMap(home::there);
                if (points.isPresent()) figure.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            });
        }
    }

    /** A town somewhere in the world. */
    public final class Settlement {
        private final String id;
        private final Town town;
        private final ServerLevel level;
        private final PlaceLookup.Anchor anchor;
        private final int street;
        private final List<Resident> residents = new ArrayList<>();

        private Settlement(String id, Town town, ServerLevel level, PlaceLookup.Anchor anchor, int street) {
            this.id = id;
            this.town = town;
            this.level = level;
            this.anchor = anchor;
            this.street = street;
            town.people().forEach((name, person) -> residents.add(new Resident(name, person, this)));
        }

        private Vec3 at(Line.Spot spot) {
            return Vec3.atBottomCenterOf(anchor.column(spot.x(), spot.z()).atY(street));
        }

        private Optional<Vec3> there(Line.Toward toward) {
            return toward.spot().map(this::at).or(() -> toward.npc().flatMap(npc -> npcs.column(level.getServer(), npc)).map(Vec3::atBottomCenterOf));
        }

        private void tick(int now) {
            for (int i = 0; i < residents.size(); i++) {
                if ((now + i) % CHECK_EVERY_TICKS == 0) residents.get(i).check();
                residents.get(i).tick(now);
            }
        }

        private void leave() {
            residents.forEach(Resident::leave);
        }

        /** The figure of one of its people while it is there. */
        public Optional<Mannequin> figure(String person) {
            return residents.stream().filter(r -> r.id.equals(person)).findFirst().map(r -> r.figure);
        }
    }

    private final PlaceLookup places;
    private final Npcs npcs;
    private final Speech speech;
    private final DataFolder<Town> towns = DataFolders.register("townsfolk", (id, json) -> Town.parse(json), (files, problem) ->
            files.forEach((file, town) -> {
                town.greets().forEach(condition -> condition.check(text -> problem.accept(file + " greets " + text)));
                town.people().forEach((name, person) -> {
                    person.calls().ifPresent(calls -> calls.check(text -> problem.accept(file + " " + name + " calls " + text)));
                    person.says().forEach(line -> line.check(text -> problem.accept(file + " " + name + " " + text)));
                });
            }));
    private final Map<Identifier, Settlement> settled = new HashMap<>();
    /** Places whose people are inside. */
    private final Set<String> deserted = new HashSet<>();
    /** Set up by tests, away from any place. */
    private final List<Settlement> camps = new ArrayList<>();

    Townsfolk(PlaceLookup places, Npcs npcs, Speech speech) {
        this.places = places;
        this.npcs = npcs;
        this.speech = speech;
    }

    void tick(MinecraftServer server) {
        int now = server.getTickCount();
        if (now % CHECK_EVERY_TICKS == 0) settle(server);
        settled.values().forEach(settlement -> settlement.tick(now));
        camps.forEach(camp -> camp.tick(now));
    }

    /** Gives every town whose street is loaded its people, and takes them away again when its file has changed. */
    private void settle(MinecraftServer server) {
        settled.entrySet().removeIf(entry -> {
            boolean stale = towns.get(entry.getKey()).filter(town -> town == entry.getValue().town).isEmpty();
            if (stale) entry.getValue().leave();
            return stale;
        });
        ServerLevel level = server.overworld();
        towns.all().forEach((id, town) -> {
            if (!settled.containsKey(id)) places.anchor(server, town.place()).ifPresent(anchor -> {
                BlockPos column = anchor.column(town.ground().x(), town.ground().z());
                if (!level.isPositionEntityTicking(column)) return;
                int street = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
                settled.put(id, new Settlement(id.getPath(), town, level, anchor, street));
            });
        });
    }

    /** Whether its people are inside. */
    boolean empty(String place) {
        return deserted.contains(place);
    }

    /** Everyone goes inside, or comes out again: when the place is fought for (decision 0070). */
    void empty(String place, boolean empty) {
        if (empty) deserted.add(place);
        else deserted.remove(place);
        residents().filter(resident -> resident.home.town.place().equals(place)).forEach(Resident::check);
    }

    private Stream<Resident> residents() {
        return Stream.concat(settled.values().stream(), camps.stream()).flatMap(settlement -> settlement.residents.stream());
    }

    /** Someone touched it: they say what the story has them say, or one line. False if it is none of them, or has nothing to say. */
    public boolean touched(ServerPlayer player, Entity entity) {
        return residents().filter(resident -> resident.figure == entity).findFirst()
                .filter(resident -> npcs.discuss(player, resident.partner()) || speech.answer(player, resident.voice()).isPresent()).isPresent();
    }

    // ---- by the name of their file and their own, like forest_village/herbalist (decision 0085)

    private Optional<Resident> resident(String id) {
        return residents().filter(resident -> resident.name().equals(id)).findFirst();
    }

    @Override
    public boolean knows(String id) {
        int cut = id.indexOf('/');
        return cut > 0 && towns.get(RpgIds.id(id.substring(0, cut))).filter(town -> town.people().containsKey(id.substring(cut + 1))).isPresent();
    }

    @Override
    public Optional<Npcs.Partner> partner(ServerPlayer player, String id) {
        return resident(id).filter(resident -> resident.figure != null).map(Resident::partner);
    }

    @Override
    public Optional<BlockPos> column(ServerPlayer player, String id) {
        if (!knows(id)) return Optional.empty();
        Town town = towns.get(RpgIds.id(id.substring(0, id.indexOf('/')))).orElseThrow();
        Line.Spot spot = town.people().get(id.substring(id.indexOf('/') + 1)).walk().getFirst();
        // Before anyone has been near, they are known to be somewhere.
        return resident(id).map(resident -> BlockPos.containing(resident.at()))
                .or(() -> places.anchor(player.level().getServer(), town.place()).map(anchor -> anchor.column(spot.x(), spot.z())));
    }

    @Override
    public Optional<Mannequin> beside(ServerPlayer player, String person) {
        return resident(person).map(resident -> resident.figure);
    }

    void clear() {
        settled.clear();
        camps.clear();
        deserted.clear();
    }

    /** What this player hears someone say now. */
    public Optional<Component> words(ServerPlayer player) {
        return speech.heard(player);
    }

    /** Settles the people of such a file around another spot than their place, for tests. */
    public Settlement camp(String id, JsonElement town, ServerLevel level, BlockPos middle) {
        Settlement camp = new Settlement(id, Town.parse(town), level, new PlaceLookup.Anchor(middle.getX(), middle.getZ(), 0), middle.getY());
        camps.add(camp);
        return camp;
    }

    public void breakUp(Settlement camp) {
        camp.leave();
        camps.remove(camp);
    }
}
