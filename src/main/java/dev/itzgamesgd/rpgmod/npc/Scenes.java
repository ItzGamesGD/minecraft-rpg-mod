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
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.event.SceneBegun;
import dev.itzgamesgd.rpgmod.core.event.SceneTold;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

/**
 * Plays the {@link Scene}s (decision 0057): the person of the story who turns up around a player, runs, waits and talks.
 * Everyone has their own, which nobody else sees and which is never saved. Whoever is lost turns up again further on, so
 * nothing can go wrong for good.
 */
public final class Scenes {
    private static final int PLAN_EVERY_TICKS = 10;
    /** Blocks per tick: a frightened run, a little slower than a player who sprints, and one to catch up. */
    private static final double RUN = 0.24;
    private static final double HURRY = 0.29;
    /** Farther than this they have lost each other. */
    private static final double LOST = 72;
    /** From how far words are readable. */
    private static final double HEARD = 40;
    /** After looking this many times for a spot out of sight one in sight has to do. */
    private static final int PATIENCE = 4;
    private static final int WAYS = 4;
    /** Someone who leads waits when the player is this far behind, and goes on when they are this near again. */
    private static final double BEHIND = 13;
    private static final double CLOSE = 7;
    /** And stops this far from enemies. */
    private static final double DANGER = 15;
    /** Ticks: when the story goes on, until the next word, between two lines, and from the last one until what it was about happens. */
    private static final int BREATH = 30;
    private static final int GAP = 20;
    private static final int TOLD = 20;

    /** Someone only one player sees. */
    private static final class Figure extends Mannequin {
        private final UUID watcher;

        private Figure(ServerPlayer watcher) {
            super(net.minecraft.world.entity.EntityTypes.MANNEQUIN, watcher.level());
            this.watcher = watcher.getUUID();
        }

        @Override
        public boolean broadcastToPlayer(ServerPlayer player) {
            return player.getUUID().equals(watcher) && super.broadcastToPlayer(player);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    private final PlaceLookup places;
    private final TrailLookup trails;
    private final Speech speech;
    /** Asked for each time: quests and combat start after the npcs do. */
    private final Supplier<Optional<StoryLookup>> story;
    private final Supplier<Optional<RaidLookup>> raids;
    private final Supplier<Optional<CombatLookup>> combat;
    private final DataFolder<Scene> scenes = DataFolders.register("scenes", (id, json) -> Scene.parse(json), (files, problem) ->
            files.forEach((file, scene) -> scene.check(text -> problem.accept(file + " " + text))));
    private final Map<UUID, Act> acts = new HashMap<>();
    /** Set up by tests, whatever the player's quest says. */
    private final Map<UUID, Scene> staged = new HashMap<>();

    Scenes(PlaceLookup places, TrailLookup trails, Speech speech, Supplier<Optional<StoryLookup>> story, Supplier<Optional<RaidLookup>> raids,
           Supplier<Optional<CombatLookup>> combat) {
        this.places = places;
        this.trails = trails;
        this.speech = speech;
        this.story = story;
        this.raids = raids;
        this.combat = combat;
    }

    void tick(MinecraftServer server) {
        int now = server.getTickCount();
        acts.entrySet().removeIf(entry -> {
            boolean gone = server.getPlayerList().getPlayer(entry.getKey()) == null;
            if (gone) entry.getValue().vanish();
            return gone;
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || player.isDeadOrDying()) continue;
            Act act = acts.get(player.getUUID());
            if (now % PLAN_EVERY_TICKS == 0) {
                Optional<String> id = staged.containsKey(player.getUUID()) ? Optional.of("staged") : story.get().flatMap(s -> s.scene(player));
                Scene scene = staged.getOrDefault(player.getUUID(), id.flatMap(file -> scenes.get(RpgIds.id(file))).orElse(null));
                if (act == null && scene != null) acts.put(player.getUUID(), act = new Act());
                if (act != null && scene != act.scene) act.turnTo(player, id.orElse(""), scene, now);
            }
            if (act != null && act.tick(player, now)) acts.remove(player.getUUID());
        }
    }

    void clear() {
        acts.clear();
        staged.clear();
    }

    /** Someone touched it: whoever has just said something says it again. False if it is none of them. */
    boolean touched(ServerPlayer player, Entity entity) {
        Act act = acts.get(player.getUUID());
        if (act == null || act.figure != entity) return false;
        act.last.ifPresent(line -> {
            // A window in the middle of a fight, perhaps from a blow gone astray, would cost health.
            if (combat.get().filter(fights -> fights.fighting(player)).isPresent()) speech.show(player, act.figure, act.name(), line);
            else speech.answer(player, act.figure, act.name(), line);
        });
        return true;
    }

    /** The person who is there for this player. */
    public Optional<Mannequin> figure(ServerPlayer player) {
        return Optional.ofNullable(acts.get(player.getUUID())).map(act -> act.figure);
    }

    /** Whether that person has got to where the scene leads. */
    public boolean arrived(ServerPlayer player) {
        return Optional.ofNullable(acts.get(player.getUUID())).filter(act -> act.there).isPresent();
    }

    /** Plays such a file for this player, whatever they are doing, for tests. */
    public void stage(ServerPlayer player, JsonElement scene) {
        staged.put(player.getUUID(), Scene.parse(scene));
    }

    public void unstage(ServerPlayer player) {
        staged.remove(player.getUUID());
        Act act = acts.remove(player.getUUID());
        if (act != null) act.vanish();
    }

    /** One player's scene. */
    private final class Act {
        private String id = "";
        private Scene scene;
        private Figure figure;
        private String person = "";
        /** Where the figure is about to step, and how far along the road it is if it leads. */
        private final Walker way = new Walker();
        private boolean there;
        private boolean waits;
        /** Whether they have said what comes before they go. */
        private boolean begun;
        /** Where they turned up or hear someone come from, or empty once their pursuers have come from there. */
        private Optional<Vec3> cameFrom = Optional.empty();
        /** Which way along the road that is, or 0. */
        private int side;
        private int bringAt;
        /** Whether whoever they tell of has been sent. */
        private boolean brought;
        private int looked;
        private int partAt;
        private List<String> lines = List.of();
        /** Whether all of them are said, as if there are none. */
        private boolean over = true;
        private int next;
        private int speakAt;
        /** Until then the last line is being read. */
        private int busy;
        private int toldAt = Integer.MAX_VALUE;
        private Optional<Component> last = Optional.empty();

        private void vanish() {
            if (figure != null) figure.discard();
            figure = null;
            way.stop();
            there = false;
            waits = false;
            looked = 0;
        }

        /** The story goes on. The same person goes on from where they are. */
        private void turnTo(ServerPlayer player, String id, Scene scene, int now) {
            boolean same = scene != null && person.equals(scene.person());
            this.id = id;
            this.scene = scene;
            way.stop();
            waits = false;
            cameFrom = Optional.empty();
            brought = false;
            begun = false;
            looked = 0;
            toldAt = Integer.MAX_VALUE;
            partAt = now + 200;
            // Whoever is with the player already need not come.
            there = same && figure != null && scene.move() instanceof Scene.Move.Come && there && figure.distanceTo(player) < CLOSE;
            if (scene == null) return;
            if (!same) vanish();
            person = scene.person();
            bringsLater(now);
            if (figure == null) return;
            say(there ? scene.there() : opening(), false, now);
            speakAt = Math.max(speakAt, now + BREATH);
        }

        /** Those who are told of wait for that line. */
        private void bringsLater(int now) {
            bringAt = scene.brings().map(brings -> brings.with().isPresent() ? Integer.MAX_VALUE : now + brings.after()).orElse(Integer.MAX_VALUE);
        }

        /** Returns whether nothing is left to do. */
        private boolean tick(ServerPlayer player, int now) {
            if (figure != null && (figure.isRemoved() || figure.level() != player.level() || figure.distanceTo(player) > LOST)) vanish();
            if (scene == null) {
                if (figure == null) return true;
                stand(player, false);
                if (now >= partAt || figure.distanceTo(player) > 24 || !Ground.sees(player, figure.position())) vanish();
                return figure == null;
            }
            boolean plans = now % PLAN_EVERY_TICKS == 0;
            if (figure == null) {
                if (!plans) return false;
                Optional<Vec3> spot = appears(player);
                if (spot.isEmpty()) return false;
                come(player, spot.get(), now);
            }
            if (begins() && over && now >= speakAt) say(scene.moving(), false, now);
            if (begins()) stand(player, false);
            else switch (scene.move()) {
                case Scene.Move.Come come -> runTo(player, plans, now);
                case Scene.Move.Lead lead -> lead(player, lead, plans, now);
                case Scene.Move.Go go -> goTo(player, go, plans, now);
            }
            if (plans) bring(player, now);
            talk(player, now);
            if (now >= toldAt) {
                toldAt = Integer.MAX_VALUE;
                RpgEvents.post(new SceneTold(player, id));
            }
            return false;
        }

        private List<String> opening() {
            boolean first = !begun && !scene.first().isEmpty();
            begun = true;
            return first ? scene.first() : scene.moving();
        }

        /** Whether they still have to say what comes before they go. */
        private boolean begins() {
            return !scene.first().isEmpty() && lines == scene.first();
        }

        /** Whether they tell of somebody who is not there yet. */
        private boolean expects() {
            return !brought && scene.brings().flatMap(Scene.Brings::with).isPresent();
        }

        private void come(ServerPlayer player, Vec3 spot, int now) {
            figure = new Figure(player);
            Figures.dress(figure, Optional.of(person), Optional.empty(), false);
            figure.setCustomName(Component.translatable("npc.rpgmod." + person));
            figure.setCustomNameVisible(true);
            figure.snapTo(spot.x, spot.y, spot.z, 0, 0);
            float facing = there && scene.move() instanceof Scene.Move.Go go ? yaw(player, go) : Figures.toward(figure, player.getX(), player.getZ());
            figure.setYRot(facing);
            figure.setYHeadRot(facing);
            figure.setYBodyRot(facing);
            player.level().addFreshEntity(figure);
            cameFrom = Optional.of(spot);
            brought = false;
            bringsLater(now);
            say(there ? List.of() : opening(), false, now);
            RpgEvents.post(new SceneBegun(player, id));
        }

        // ---- where they turn up

        private Optional<Vec3> appears(ServerPlayer player) {
            ServerLevel level = player.level();
            return switch (scene.move()) {
                case Scene.Move.Come come -> {
                    boolean early = come.start().flatMap(start -> places.anchor(level.getServer(), start.place())
                            .map(at -> Math.hypot(player.getX() - at.x(), player.getZ() - at.z()) < start.blocks())).orElse(false);
                    yield early ? Optional.empty() : outOfSight(player, come.far(), come.trail());
                }
                case Scene.Move.Lead lead -> {
                    OptionalInt along = trails.along(level.getServer(), lead.trail(), player.getX(), player.getZ(), 200);
                    // Whoever is past the end needs nobody to show the way.
                    if (along.isEmpty() || along.getAsInt() > lead.to() + BEHIND) yield Optional.empty();
                    List<Vec3> ahead = new ArrayList<>();
                    for (int at = Math.min(lead.to(), along.getAsInt() + 10); at <= Math.min(lead.to(), along.getAsInt() + 40); at += 5) {
                        trails.column(level.getServer(), lead.trail(), at, 0).flatMap(column -> Ground.at(level, column, player.getY())).ifPresent(ahead::add);
                    }
                    yield ahead.stream().filter(spot -> !Ground.sees(player, spot)).findFirst()
                            .or(() -> ++looked < PATIENCE ? Optional.empty() : ahead.stream().findFirst());
                }
                case Scene.Move.Go go -> {
                    // They have had the time to get there.
                    Optional<Vec3> spot = spot(player, go.place(), go.at()).filter(at -> at.distanceTo(player.position()) < LOST - 8);
                    there = spot.isPresent();
                    yield spot;
                }
            };
        }

        /** The ground of such a spot, if it is there and one can stand on it. */
        private Optional<Vec3> spot(ServerPlayer player, String place, Line.Spot spot) {
            ServerLevel level = player.level();
            return places.anchor(level.getServer(), place).flatMap(at -> Ground.at(level, at.column(spot.x(), spot.z()), player.getY()));
        }

        /** Somewhere the player does not see, from where there is a way to them: along the road, or else in front of them. */
        private Optional<Vec3> outOfSight(ServerPlayer player, int far, Optional<String> trail) {
            List<Vec3> spots = new ArrayList<>(alongTheRoad(player, far, trail));
            spots.addAll(around(player, far));
            return reachable(player, spots);
        }

        /** Where whoever they tell of comes from: always the side they themselves came from, as long as there is a road. */
        private Optional<Vec3> behindThem(ServerPlayer player) {
            int far = scene.move() instanceof Scene.Move.Come come ? come.far() : 24;
            List<Vec3> spots = alongTheRoad(player, far, scene.move() instanceof Scene.Move.Come come ? come.trail() : Optional.empty());
            return reachable(player, spots.isEmpty() ? around(player, far) : spots);
        }

        private List<Vec3> alongTheRoad(ServerPlayer player, int far, Optional<String> trail) {
            ServerLevel level = player.level();
            List<Vec3> spots = new ArrayList<>();
            trail.ifPresent(road -> trails.along(level.getServer(), road, player.getX(), player.getZ(), 24).ifPresent(along -> {
                if (side == 0) {
                    Vec3 look = player.getForward();
                    Vec3 on = trails.column(level.getServer(), road, along + 8, 0).map(Vec3::atBottomCenterOf).orElse(player.position()).subtract(player.position());
                    side = on.x * look.x + on.z * look.z >= 0 ? 1 : -1;
                }
                for (int more = 0; more <= 16; more += 8) {
                    for (int beside : new int[] {0, 5, -5, 9, -9}) {
                        int at = along + side * (far + more);
                        if (at >= 0) trails.column(level.getServer(), road, at, beside).flatMap(column -> Ground.at(level, column, player.getY())).ifPresent(spots::add);
                    }
                }
            }));
            return spots;
        }

        private List<Vec3> around(ServerPlayer player, int far) {
            List<Vec3> spots = new ArrayList<>();
            for (int more = 0; more <= 8; more += 8) {
                for (int turn : new int[] {0, 20, -20, 45, -45, 75, -75, 110, -110, 150, -150}) {
                    Vec3 to = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + turn).scale(far + more));
                    Ground.at(player.level(), BlockPos.containing(to), player.getY()).ifPresent(spots::add);
                }
            }
            return spots;
        }

        private Optional<Vec3> reachable(ServerPlayer player, List<Vec3> spots) {
            boolean anywhere = ++looked >= PATIENCE;
            List<Vec3> open = anywhere ? spots : spots.stream().filter(spot -> !Ground.sees(player, spot)).toList();
            // Looking for a way takes its time, so only a few of them at once, and others the next time.
            for (int i = 0; i < Math.min(WAYS, open.size()); i++) {
                Vec3 spot = open.get(((looked - 1) * WAYS + i) % open.size());
                if (Ground.way(player.level(), spot, player.position()).whole()) return Optional.of(spot);
            }
            return Optional.empty();
        }

        // ---- how they go

        private void runTo(ServerPlayer player, boolean plans, int now) {
            double away = figure.distanceTo(player);
            if (!there && away < 4) {
                there = true;
                way.stop();
                say(scene.there(), false, now);
                if (!expects()) hide(player);
            }
            if (plans && !there) plan(player.position());
            if (plans && there && way.idle() && away > 12) hide(player);
            if (!way.walk(figure, there && away >= 16 ? HURRY : RUN)) stand(player, there && !pursuers(player).isEmpty());
        }

        /** Behind the player, seen from whoever is after them. */
        private void hide(ServerPlayer player) {
            Vec3 from = pursuers(player).stream().map(Entity::position).findFirst().or(() -> cameFrom).orElse(figure.position());
            Vec3 off = player.position().subtract(from).multiply(1, 0, 1);
            Vec3 to = player.position().add(off.lengthSqr() < 0.01 ? player.getForward().scale(-5) : off.normalize().scale(5));
            plan(Ground.at(player.level(), BlockPos.containing(to), player.getY()).orElse(player.position()));
        }

        private void lead(ServerPlayer player, Scene.Move.Lead lead, boolean plans, int now) {
            ServerLevel level = player.level();
            double away = figure.distanceTo(player);
            if (plans && !there) {
                int at = trails.along(level.getServer(), lead.trail(), figure.getX(), figure.getZ(), 200).orElse(0);
                int behind = at - trails.along(level.getServer(), lead.trail(), player.getX(), player.getZ(), 200).orElse(at);
                boolean danger = behind > -3 && !level.getEntitiesOfClass(LivingEntity.class, figure.getBoundingBox().inflate(DANGER, 6, DANGER),
                        e -> e instanceof Enemy && e.isAlive()).isEmpty();
                waits = danger || behind > 0 && away > (waits ? CLOSE : BEHIND);
                if (waits) way.stop();
                if (danger) {
                    say(scene.danger(), false, now);
                    // There is no time to hear the other out.
                    if (next == 0) speakAt = now;
                }
                // What they have to say comes before calling the player.
                else if (waits && (over || lines != scene.moving())) say(scene.waiting(), true, now);
                if (!waits) {
                    if (at + 2 >= lead.to()) {
                        there = true;
                        say(scene.there(), false, now);
                    } else if (way.left() < 3) {
                        way.stop();
                        List<Vec3> road = new ArrayList<>();
                        for (int step = 4; step <= 12; step += 4) {
                            trails.column(level.getServer(), lead.trail(), Math.min(at + step, lead.to()), 0).flatMap(column -> Ground.at(level, column, figure.getY())).ifPresent(road::add);
                        }
                        // From one point of the road to the next, or they would cut its corners.
                        way.go(figure, road);
                    }
                }
            }
            if (!way.walk(figure, away < BEHIND && !waits ? RUN : HURRY)) stand(player, waits && lines == scene.danger());
        }

        private void goTo(ServerPlayer player, Scene.Move.Go go, boolean plans, int now) {
            if (plans && !there && way.idle()) {
                Vec3 to = places.anchor(player.level().getServer(), go.place()).flatMap(at -> Ground.at(player.level(), at.column(go.at().x(), go.at().z()), figure.getY())).orElse(null);
                if (to != null && figure.position().distanceTo(to) < 1.5) {
                    there = true;
                } else if (to != null) {
                    plan(to);
                    // Nowhere to go from here. They are there the next time the player looks.
                    if (way.idle() && !Ground.sees(player, figure.position())) vanish();
                    if (figure == null) return;
                }
            }
            if (way.walk(figure, HURRY)) return;
            if (there && figure.distanceTo(player) > 6) {
                figure.setYRot(Mth.approachDegrees(figure.getYRot(), yaw(player, go), 15));
                figure.setYHeadRot(figure.getYRot());
            } else {
                stand(player, false);
                if (there && over && lines != scene.there()) say(scene.there(), false, now);
            }
        }

        private float yaw(ServerPlayer player, Scene.Move.Go go) {
            return places.anchor(player.level().getServer(), go.place()).map(at -> at.yaw(go.yaw())).orElse(go.yaw());
        }

        private void plan(Vec3 to) {
            way.go(figure, to);
        }

        private void stand(ServerPlayer player, boolean cowers) {
            figure.setPose(cowers ? Pose.CROUCHING : Pose.STANDING);
            Vec3 at = cowers ? pursuers(player).stream().min(Comparator.comparingDouble(figure::distanceToSqr)).map(Entity::position).orElse(player.position())
                    : there && expects() ? cameFrom.orElse(player.position()) : player.position();
            figure.setYRot(Mth.approachDegrees(figure.getYRot(), Figures.toward(figure, at.x, at.z), 20));
            figure.setYHeadRot(figure.getYRot());
        }

        // ---- who comes after them

        private List<? extends LivingEntity> pursuers(ServerPlayer player) {
            return raids.get().map(all -> all.standing(player)).orElse(List.of());
        }

        /** Sends them after the player, and again if they were lost before the story went on. */
        private void bring(ServerPlayer player, int now) {
            if (scene.brings().isEmpty() || figure == null || !pursuers(player).isEmpty()) return;
            // Someone who tells of them looks that way before they come.
            if (there && expects() && cameFrom.isEmpty()) cameFrom = behindThem(player);
            if (now < bringAt) return;
            Optional<Vec3> from = cameFrom.filter(spot -> !expects() || !Ground.sees(player, spot)).or(() -> behindThem(player));
            cameFrom = Optional.empty();
            from.ifPresent(spot -> {
                raids.get().ifPresent(all -> all.send(player, scene.brings().get().mobs(), spot));
                brought = true;
                bringAt = now + 100;
                if (there) hide(player);
            });
        }

        // ---- what they say

        /** From now on they say these, one after the other, or the ones they are at. */
        private void say(List<String> lines, boolean again, int now) {
            if (this.lines == lines && !(again && over)) return;
            // Called out again only after a while.
            speakAt = this.lines == lines ? now + 60 : Math.max(now, busy);
            this.lines = lines;
            next = 0;
            over = lines.isEmpty();
        }

        private Component name() {
            return Component.translatable("npc.rpgmod." + person);
        }

        private void talk(ServerPlayer player, int now) {
            if (over || figure == null || now < speakAt || figure.distanceTo(player) > HEARD) return;
            // Behind a window nobody would read it.
            if (RpgScreens.anyOpen(player)) {
                speakAt = now + GAP;
                return;
            }
            Component text = Component.translatable(lines.get(next));
            speakAt = busy = speech.show(player, figure, name(), text) + GAP;
            last = Optional.of(text);
            boolean arrived = !scene.there().isEmpty() && lines == scene.there();
            if (waits && lines == scene.waiting() || arrived && expects() && cameFrom.isPresent()) figure.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            if (arrived && expects() && scene.brings().get().with().get() == next) bringAt = now + scene.brings().get().after();
            over = ++next >= lines.size();
            if (arrived && over) toldAt = now + TOLD;
        }
    }
}
