package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.EscortLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RaidLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.StoryLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.Escorted;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.interact.Fixture;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Plays the {@link Escort}s (decision 0071): a cart waits beside the road for whoever is to see it safely home, sets off
 * once they are there, stops for them and for whoever attacks it, and arrives behind a dark screen. Everyone has their own
 * ride, or shares one with whoever stood beside them. Whoever fails goes on from the last attack.
 */
public final class Escorts implements EscortLookup {
    private static final int PLAN_EVERY_TICKS = 20;
    /** From how far the cart is there, and until when. */
    private static final double COME = 80;
    private static final double GO = 110;
    /** This near it sets off, and only while someone is this near it goes on. */
    private static final double JOINS = 9;
    private static final double WITH = 13;
    private static final double LEFT_BEHIND = 64;
    private static final double SPEED = 0.2;
    private static final double GAINS = 0.01;
    /** So far before an attack it waits for those who failed there. */
    private static final int BEFORE = 22;
    private static final int CALL_EVERY = 200;
    private static final int AFTER_A_FIGHT = 40;
    private static final int DARKENS = 25;
    private static final int BLACK = 25;
    private static final int LIGHTENS = 30;
    private static final int PARKED_TICKS = 20 * 120;
    /** The thief: how long he runs, and how much faster than the others. */
    private static final int FLEES = 20 * 9;
    private static final AttributeModifier FAST = new AttributeModifier(RpgIds.id("escort_thief"), 0.55, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

    private enum Phase { WAITS, GREETS, ROLLS, FIGHT, LEAVES, BREAKS }

    /** A road as the cart takes it. */
    interface Road {
        /** Its middle so many blocks along, without a height. */
        Vec3 at(double along);

        /** Which way it goes there, of length 1. */
        default Vec3 ahead(double along) {
            return at(along + 1.5).subtract(at(along - 1.5)).normalize();
        }

        default Vec3 beside(double along, double side) {
            Vec3 ahead = ahead(along);
            return at(along).add(-ahead.z * side, 0, ahead.x * side);
        }
    }

    /** One of the layout's, with the corners between its columns rounded off. */
    private static final class TrailRoad implements Road {
        private static final int STEP = 4;
        private final Map<Integer, Vec3> points = new HashMap<>();
        private final TrailLookup trails;
        private final MinecraftServer server;
        private final String id;

        private TrailRoad(TrailLookup trails, MinecraftServer server, String id) {
            this.trails = trails;
            this.server = server;
            this.id = id;
        }

        private Vec3 column(int point) {
            return trails.column(server, id, Math.max(0, point) * STEP, 0).map(at -> new Vec3(at.getX() + 0.5, 0, at.getZ() + 0.5))
                    .orElseGet(() -> points.getOrDefault(point - 1, Vec3.ZERO));
        }

        private Vec3 point(int point) {
            Vec3 known = points.get(point);
            if (known == null) points.put(point, known = column(point - 1).add(column(point).scale(2)).add(column(point + 1)).scale(0.25));
            return known;
        }

        @Override
        public Vec3 at(double along) {
            int point = Mth.floor(along / STEP);
            double t = along / STEP - point;
            Vec3 a = point(point - 1), b = point(point), c = point(point + 1), d = point(point + 2);
            return b.scale(2).add(c.subtract(a).scale(t)).add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(t * t))
                    .add(b.scale(3).subtract(a).subtract(c.scale(3)).add(d).scale(t * t * t)).scale(0.5);
        }
    }

    /** One cart on its way. */
    private final class Ride {
        private final String id;
        private final Escort plan;
        private final ServerLevel level;
        private final Road road;
        private final List<ServerPlayer> players = new ArrayList<>();
        private final List<Fighter> guards = new ArrayList<>();
        private final Comers comers;
        private final Cart cart;
        private final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
        private final Deque<String> lines = new ArrayDeque<>();
        private final Set<Escort.Word> told = new HashSet<>();
        private final List<Entity> trunk = new ArrayList<>();
        private Phase phase = Phase.WAITS;
        private int into;
        private double at;
        private double speed;
        private double height;
        private double horseHeight;
        private int next;
        private int speakAt;
        private int callAt;
        private Optional<Mob> thief = Optional.empty();
        private Optional<Fighter> chaser = Optional.empty();
        /** Where the thief runs to, and the one after him. */
        private Vec3 hides = Vec3.ZERO;
        private boolean robbed;
        private int givesUp;

        private Ride(String id, Escort plan, ServerLevel level, Road road, int next) {
            this.id = id;
            this.plan = plan;
            this.level = level;
            this.road = road;
            this.next = next;
            comers = new Comers(level, raids);
            at = start(plan, next);
            height = ground(road.at(at), Double.NaN);
            horseHeight = height;
            Vec3 middle = road.at(at).add(0, height, 0);
            building = true;
            cart = new Cart(level, middle, yaw(road.ahead(at)), plan.driver());
            building = false;
            // Whoever comes once more finds the load as it was left.
            if (plan.attacks().stream().limit(next).anyMatch(attack -> attack.thief().isPresent())) rob();
            int chasing = robbed && plan.guards().size() > 1 ? 1 : 0;
            for (Escort.Guard guard : plan.guards().subList(0, plan.guards().size() - chasing)) guards.add(Fighter.come(level, post(guard), yaw(road.ahead(at)), guard.looks()));
            put();
        }

        private void turn(Phase next) {
            phase = next;
            into = 0;
        }

        /** The ground there, or the same height as before where it is far off. */
        private double ground(Vec3 at, double before) {
            BlockPos column = BlockPos.containing(at);
            double here = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
            return !Double.isNaN(before) && Math.abs(here - before) > 6 ? before : here;
        }

        private Vec3 post(Escort.Guard guard) {
            Vec3 spot = road.beside(at + guard.at().ahead(), guard.at().side());
            return new Vec3(spot.x, ground(spot, height), spot.z);
        }

        /** Around where the cart is attacked: ground somebody can come from. */
        private Optional<Vec3> spot(Escort.Beside beside) {
            Vec3 column = road.beside(at + beside.ahead(), beside.side());
            for (double nearer = 1; nearer > 0.3; nearer -= 0.2) {
                Vec3 middle = road.at(at + beside.ahead() * nearer);
                Optional<Vec3> found = Ground.at(level, BlockPos.containing(middle.add(column.subtract(road.at(at + beside.ahead())).scale(nearer))), height);
                if (found.isPresent()) return found;
            }
            return Optional.empty();
        }

        private void put() {
            Vec3 middle = road.at(at);
            Vec3 front = road.at(at + 1), back = road.at(at - 1), pulls = road.at(at + Cart.reins());
            double front_ = ground(front, height), back_ = ground(back, height);
            // Over a step it goes up and down smoothly.
            double wanted = (ground(middle, height) + front_ + back_) / 3;
            height += Mth.clamp(wanted - height, -0.14, 0.14);
            horseHeight += Mth.clamp(ground(pulls, horseHeight) - horseHeight, -0.2, 0.2);
            Vec3 way = pulls.subtract(road.at(at - 1));
            float pitch = (float) Mth.clamp(Math.toDegrees(Math.atan2(height - horseHeight, Cart.reins())), -14, 14);
            cart.put(new Vec3(middle.x, height, middle.z), yaw(way), pitch, new Vec3(pulls.x, horseHeight, pulls.z), yaw(road.ahead(at + Cart.reins())));
        }

        private double from(Entity one) {
            return one.level() == level ? one.distanceTo(cart.horse()) : Double.MAX_VALUE;
        }

        // ---- what is said

        private void say(String text) {
            lines.add(text);
        }

        private void hush() {
            lines.clear();
            speakAt = 0;
        }

        private void talk(int now) {
            if (lines.isEmpty() || now < speakAt) return;
            Component text = Component.translatable(lines.poll());
            for (ServerPlayer player : players) speakAt = speech.show(player, cart.driver(), cart.driver().getDisplayName(), text) - 15;
        }

        // ---- every tick

        /** Returns whether it is over. */
        private boolean tick(int now) {
            // Its chunk is gone, and it with that.
            if (cart.horse().isRemoved()) {
                List.copyOf(players).forEach(this::lost);
                return true;
            }
            for (ServerPlayer player : List.copyOf(players)) {
                if (player.isRemoved() || !player.isAlive() || !player.gameMode.isSurvival() || from(player) > LEFT_BEHIND) lost(player);
            }
            into++;
            talk(now);
            if (phase != Phase.WAITS && players.isEmpty()) return true;
            switch (phase) {
                case WAITS -> {
                    if (now % PLAN_EVERY_TICKS == 0 && level.players().stream().noneMatch(player -> from(player) < GO)) return true;
                }
                case GREETS -> {
                    if (lines.isEmpty() && now >= speakAt - 30) {
                        level.playSound(null, cart.horse().blockPosition(), SoundEvents.HORSE_AMBIENT, SoundSource.NEUTRAL, 0.8F, 1);
                        turn(Phase.ROLLS);
                    }
                }
                case ROLLS -> roll(now);
                case FIGHT -> fight();
                case LEAVES -> {
                    drive(true);
                    if (into >= DARKENS + 5) {
                        arrive();
                        return true;
                    }
                }
                case BREAKS -> {
                    if (into == 50) players.forEach(player -> Fades.show(player, DARKENS, BLACK, LIGHTENS));
                    if (into < 50 + DARKENS + 5) break;
                    for (ServerPlayer player : List.copyOf(players)) {
                        Vec3 back = again(plan, road, next, level);
                        player.teleportTo(level, back.x, back.y, back.z, Set.of(), yaw(road.ahead(start(plan, next))), 0, true);
                        player.setHealth(player.getMaxHealth());
                        player.resetFallDistance();
                        out(player, false);
                    }
                    return true;
                }
            }
            put();
            List<Mob> foes = comers.standing();
            List<Fighter> friends = List.copyOf(guards);
            for (int i = 0; i < guards.size(); i++) guards.get(i).march(post(plan.guards().get(i)), yaw(road.ahead(at + plan.guards().get(i).at().ahead())));
            guards.forEach(guard -> guard.tick(now, foes, friends, Optional.empty()));
            if (now % 3 == 0) cart.look(level.getNearestPlayer(cart.driver(), 8), cart.driver().yBodyRot);
            if (now % 10 == 0) seek(foes);
            thief.ifPresent(this::flee);
            chaser.ifPresent(guard -> chase(guard, now));
            return false;
        }

        private void enter(ServerPlayer player) {
            players.add(player);
            bar.addPlayer(player);
            name(0);
            if (phase != Phase.WAITS) return;
            plan.greets().forEach(this::say);
            turn(Phase.GREETS);
        }

        private void name(int left) {
            bar.setName(left > 0 ? Component.translatable("hud.rpgmod.escort.attacked", left) : Component.translatable("hud.rpgmod.escort"));
            bar.setProgress(Math.max(0, 1 - (float) cart.blows() / plan.holds()));
        }

        /** Faster or slower, and that much further. */
        private void drive(boolean goes) {
            speed = Mth.clamp(speed + (goes ? GAINS : -2 * GAINS), 0, SPEED);
            at += speed;
            if (speed > 0.05 && level.getGameTime() % 9 == 0) level.playSound(null, cart.horse().blockPosition(), SoundEvents.HORSE_STEP, SoundSource.NEUTRAL, 0.35F, 1);
        }

        private void roll(int now) {
            boolean with = players.stream().anyMatch(player -> from(player) <= WITH);
            boolean ready = guards.stream().allMatch(guard -> guard.astray() < 9);
            drive(with && ready && into > (next > 0 ? AFTER_A_FIGHT : 0));
            if (with) callAt = now + 60;
            else if (now >= callAt && lines.isEmpty()) {
                say(plan.calls());
                callAt = now + CALL_EVERY;
            }
            for (Escort.Word word : plan.words()) if (at >= word.at() && at < word.at() + 8 && told.add(word)) say(word.says());
            if (next < plan.attacks().size() && at >= plan.attacks().get(next).at()) attack(plan.attacks().get(next));
            else if (at >= plan.to()) {
                players.forEach(player -> Fades.show(player, DARKENS, BLACK, LIGHTENS));
                turn(Phase.LEAVES);
            }
        }

        // ---- when it is attacked

        private void attack(Escort.Attack attack) {
            hush();
            say(attack.begins());
            cart.horse().playSound(SoundEvents.HORSE_ANGRY, 1, 1);
            if (attack.blocked()) block();
            comers.plan(attack.parties().stream().map(party -> new Comers.Party(() -> spot(party.from()), () -> Optional.of(cart.driver().position()), party.mobs())).toList());
            comers.send(players.getFirst());
            turn(Phase.FIGHT);
        }

        private void block() {
            Vec3 across = road.at(at + 7);
            BlockPos ground = BlockPos.containing(across.x, ground(across, height), across.z);
            float yaw = yaw(road.ahead(at + 7));
            building = true;
            for (int i = -3; i < 3; i++) {
                trunk.add(Cart.FIXTURE.block(level, "trunk", ground, yaw, "minecraft:spruce_log[axis=x]", new float[] {1, 0.95F, 0.95F}, new float[] {i, 0, -0.5F}, Fixture.STRAIGHT, false, 0));
            }
            building = false;
        }

        private void fight() {
            Escort.Attack attack = plan.attacks().get(next);
            drive(false);
            int left = comers.left();
            name(left);
            if (cart.blows() >= plan.holds()) {
                hush();
                say(plan.breaks());
                callOff();
                turn(Phase.BREAKS);
                return;
            }
            // While everyone is busy.
            if (attack.thief().isPresent() && !robbed && left <= (comers.size() + 1) / 2) steal(attack.thief().get());
            if (left > 0) {
                if (into % PLAN_EVERY_TICKS == 0) comers.send(players.getFirst());
                return;
            }
            if (thief.isPresent()) return;
            say(attack.won());
            comers.clear();
            cart.mend();
            name(0);
            if (!trunk.isEmpty()) {
                Entity middle = trunk.get(trunk.size() / 2);
                level.playSound(null, middle.blockPosition(), SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1, 0.7F);
                level.sendParticles(ParticleTypes.POOF, middle.getX(), middle.getY() + 0.5, middle.getZ(), 24, 1.6, 0.3, 1.6, 0.02);
                trunk.forEach(Entity::discard);
                trunk.clear();
            }
            next++;
            turn(Phase.ROLLS);
        }

        /** Every other one goes for the cart, unless the player has just struck them. The rest go for whoever is near. */
        private void seek(List<Mob> foes) {
            for (int i = 0; i < foes.size(); i++) {
                Mob mob = foes.get(i);
                if (mob.getLastHurtByMob() instanceof ServerPlayer || i % 2 == 1 && mob.getTarget() != null && mob.getTarget().isAlive()) continue;
                Optional<LivingEntity> guard = guards.stream().map(Fighter::figure).map(LivingEntity.class::cast).min(Comparator.comparingDouble(mob::distanceToSqr));
                mob.setTarget(i % 4 == 1 ? guard.orElse(cart.driver()) : cart.driver());
            }
        }

        private void rob() {
            robbed = true;
            cart.robbed();
        }

        private void steal(Escort.Thief plan) {
            rob();
            Vec3 behind = cart.driver().position().subtract(Cart.ahead(cart.driver().yBodyRot).scale(3));
            Vec3 from = Ground.at(level, BlockPos.containing(behind), height).orElse(new Vec3(behind.x, height, behind.z));
            hides = spot(plan.to()).orElse(from);
            thief = raids.get().flatMap(all -> all.join(players.getFirst(), List.of(plan.mob()), from, hides).stream().findFirst());
            thief.ifPresent(mob -> {
                mob.setPermanentlyInvulnerable(true);
                // To be seen among the others and between the trees.
                mob.setGlowingTag(true);
                mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.getValue(plan.takes())));
                mob.getAttribute(Attributes.MOVEMENT_SPEED).addOrReplacePermanentModifier(FAST);
                mob.removeAllGoals(goal -> true);
            });
            hush();
            say(plan.says());
            // One guard goes after him, and finds out where he went. The other stays with the cart.
            if (guards.size() < 2) return;
            chaser = Optional.of(guards.removeLast());
            chaser.get().leave(hides);
            givesUp = level.getServer().getTickCount() + FLEES + 40;
        }

        private void flee(Mob mob) {
            mob.setTarget(null);
            if (mob.tickCount % 5 == 0) mob.getNavigation().moveTo(hides.x, hides.y, hides.z, 1.3);
            if (mob.tickCount < FLEES && !mob.isRemoved() && mob.position().distanceTo(hides) > 3) return;
            mob.discard();
            thief = Optional.empty();
        }

        private void chase(Fighter guard, int now) {
            guard.tick(now, List.of(), List.of(), Optional.empty());
            if (now < givesUp && guard.astray() > 3) return;
            guard.figure().discard();
            chaser = Optional.empty();
        }

        // ---- the end

        private void arrive() {
            PlaceLookup.Anchor anchor = places.anchor(level.getServer(), plan.arrives().place()).orElse(null);
            List<ServerPlayer> there = List.copyOf(players);
            if (anchor != null) {
                Vec3 at = standing(anchor.column(plan.arrives().at().x(), plan.arrives().at().z()));
                there.forEach(player -> player.teleportTo(level, at.x, at.y, at.z, Set.of(), anchor.yaw(plan.arrives().yaw()), 0, true));
                Vec3 parks = standing(anchor.column(plan.arrives().cart().x(), plan.arrives().cart().z()));
                parked.removeIf(one -> one.ends(parks));
                parked.add(new Parked(level, parks, anchor.yaw(plan.arrives().cartYaw()), plan.driver(), robbed));
            }
            for (ServerPlayer player : there) {
                player.setHealth(player.getMaxHealth());
                player.resetFallDistance();
                out(player, true);
            }
        }

        private Vec3 standing(BlockPos column) {
            level.getChunk(column);
            return Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column));
        }

        /** This player is out of it. The others go on. */
        private void lost(ServerPlayer player) {
            boolean fell = !player.isAlive() && !player.isRemoved();
            boolean first = players.getFirst() == player;
            if (first) callOff();
            if (fell) fallen.put(player.getUUID(), new Back(plan, road, next));
            out(player, false);
        }

        private void out(ServerPlayer player, boolean arrived) {
            players.remove(player);
            bar.removePlayer(player);
            if (arrived) resume.remove(player.getUUID());
            else resume.put(player.getUUID(), next);
            if (!player.hasDisconnected()) RpgEvents.post(new Escorted(player, id, arrived));
        }

        private void callOff() {
            if (!players.isEmpty()) raids.get().ifPresent(all -> all.callOff(players.getFirst()));
            thief = Optional.empty();
        }

        private void end() {
            callOff();
            bar.removeAllPlayers();
            cart.discard();
            guards.forEach(guard -> guard.figure().discard());
            chaser.ifPresent(guard -> guard.figure().discard());
            trunk.forEach(Entity::discard);
        }
    }

    /**
     * A cart that has arrived, for a while. It is a new one: what is moved to where the world is not ready yet is lost.
     * Whoever sat on it is at the market from now on.
     */
    private final class Parked {
        private final ServerLevel level;
        private final Vec3 at;
        private final float yaw;
        private final Escort.Driver driver;
        private final boolean robbed;
        private int left = PARKED_TICKS;
        private Cart cart;

        private Parked(ServerLevel level, Vec3 at, float yaw, Escort.Driver driver, boolean robbed) {
            this.level = level;
            this.at = at;
            this.yaw = yaw;
            this.driver = driver;
            this.robbed = robbed;
        }

        /** Returns whether it is over. */
        private boolean tick() {
            if (left-- <= 0) return true;
            if (cart != null) return cart.horse().isRemoved() || left % PLAN_EVERY_TICKS == 0 && level.players().stream().noneMatch(player -> player.distanceToSqr(at) < GO * GO);
            Vec3 pulls = at.add(Cart.ahead(yaw).scale(Cart.reins()));
            if (!level.isPositionEntityTicking(BlockPos.containing(at)) || !level.isPositionEntityTicking(BlockPos.containing(pulls))) return false;
            building = true;
            cart = new Cart(level, at, yaw, driver);
            building = false;
            cart.driver().discard();
            if (robbed) cart.robbed();
            cart.put(at, yaw, 0, pulls, yaw);
            return false;
        }

        /** Makes room for the next one. Returns whether it was there. */
        private boolean ends(Vec3 where) {
            if (at.distanceTo(where) > 1) return false;
            if (cart != null) cart.discard();
            return true;
        }
    }

    /** Where someone who fell goes on. */
    private record Back(Escort plan, Road road, int next) {
    }

    private final PlaceLookup places;
    private final TrailLookup trails;
    private final Speech speech;
    private final Supplier<Optional<StoryLookup>> story;
    private final Supplier<Optional<RaidLookup>> raids;
    private final DataFolder<Escort> escorts = DataFolders.register("escorts", (id, json) -> Escort.parse(json), (files, problem) ->
            files.forEach((file, escort) -> escort.check(text -> problem.accept(file + " " + text))));
    private final List<Ride> rides = new ArrayList<>();
    private final List<Parked> parked = new ArrayList<>();
    /** At which attack each player failed. It is not kept over a restart. */
    private final Map<UUID, Integer> resume = new HashMap<>();
    private final Map<UUID, Back> fallen = new HashMap<>();
    private final List<Entity> strays = new ArrayList<>();
    /** While one is put together its parts belong to nobody yet. */
    private boolean building;

    Escorts(PlaceLookup places, TrailLookup trails, Speech speech, Supplier<Optional<StoryLookup>> story, Supplier<Optional<RaidLookup>> raids) {
        this.places = places;
        this.trails = trails;
        this.speech = speech;
        this.story = story;
        this.raids = raids;
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!building && entity.entityTags().stream().anyMatch(tag -> tag.startsWith(Cart.TAG)) && !ours(entity)) strays.add(entity);
        });
    }

    private boolean ours(Entity entity) {
        return rides.stream().anyMatch(ride -> ride.cart.owns(entity) || ride.trunk.contains(entity)) || parked.stream().anyMatch(one -> one.cart != null && one.cart.owns(entity));
    }

    private static float yaw(Vec3 way) {
        return (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90;
    }

    private static int start(Escort plan, int next) {
        return next == 0 ? plan.from() : Math.max(plan.from(), plan.attacks().get(Math.min(next, plan.attacks().size() - 1)).at() - BEFORE);
    }

    /** Beside the cart as it waits. */
    private static Vec3 again(Escort plan, Road road, int next, ServerLevel level) {
        Vec3 beside = road.beside(start(plan, next) - 4, 2);
        BlockPos column = BlockPos.containing(beside);
        level.getChunk(column);
        return new Vec3(beside.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()), beside.z);
    }

    void tick(MinecraftServer server) {
        strays.forEach(Entity::discard);
        strays.clear();
        int now = server.getTickCount();
        if (now % PLAN_EVERY_TICKS == 0) for (ServerPlayer player : server.overworld().players()) plan(player);
        for (Ride ride : List.copyOf(rides)) {
            if (!ride.tick(now)) continue;
            ride.end();
            rides.remove(ride);
        }
        for (Parked one : List.copyOf(parked)) if (one.tick()) {
            one.ends(one.at);
            parked.remove(one);
        }
    }

    private Optional<Ride> rideOf(ServerPlayer player) {
        return rides.stream().filter(ride -> ride.players.contains(player)).findFirst();
    }

    /** Has a cart wait for whoever is to go with one, and sets it off once they are there. */
    private void plan(ServerPlayer player) {
        String id = story.get().flatMap(s -> s.escort(player)).orElse(null);
        Escort plan = id == null ? null : escorts.get(RpgIds.id(id)).orElse(null);
        if (plan == null || !player.isAlive() || !player.gameMode.isSurvival() || player.level().getDifficulty() == Difficulty.PEACEFUL || rideOf(player).isPresent()) return;
        int next = resume.getOrDefault(player.getUUID(), 0);
        Optional<Ride> beside = rides.stream().filter(ride -> ride.id.equals(id) && ride.from(player) <= JOINS
                && (ride.phase == Phase.WAITS && ride.next == next || ride.phase == Phase.GREETS || ride.phase == Phase.ROLLS || ride.phase == Phase.FIGHT)).findFirst();
        if (beside.isPresent()) {
            if (!RpgScreens.anyOpen(player)) beside.get().enter(player);
            return;
        }
        if (rides.stream().anyMatch(ride -> ride.id.equals(id) && ride.phase == Phase.WAITS && ride.next == next)) return;
        BlockPos start = trails.column(player.level().getServer(), plan.trail(), start(plan, next), 0).orElse(null);
        if (start == null || Math.hypot(start.getX() - player.getX(), start.getZ() - player.getZ()) > COME || !player.level().isPositionEntityTicking(start)) return;
        rides.add(new Ride(id, plan, player.level(), new TrailRoad(trails, player.level().getServer(), plan.trail()), next));
    }

    @Override
    public Optional<BlockPos> where(ServerPlayer player, String escort) {
        Ride ride = rideOf(player).orElse(null);
        if (ride != null) {
            return ride.comers.standing().stream().filter(LivingEntity::isAlive).min(Comparator.comparingDouble(player::distanceToSqr)).map(Entity::blockPosition)
                    .or(() -> Optional.of(ride.cart.horse().blockPosition()));
        }
        return escorts.get(RpgIds.id(escort)).flatMap(plan -> trails.column(player.level().getServer(), plan.trail(), start(plan, resume.getOrDefault(player.getUUID(), 0)), 0));
    }

    /** Someone touched it. A cart is not for riding: whoever sits on it says something instead. False if it is none of ours. */
    boolean touched(ServerPlayer player, Entity entity) {
        Ride ride = rides.stream().filter(one -> one.cart.owns(entity) || one.guards.stream().anyMatch(guard -> guard.figure() == entity)).findFirst().orElse(null);
        if (ride == null) return false;
        if (ride.phase == Phase.ROLLS && ride.lines.isEmpty()) ride.say(ride.plan.calls());
        return true;
    }

    /** Someone who fell on the way gets up beside the cart. */
    void respawned(ServerPlayer player) {
        Back back = fallen.remove(player.getUUID());
        if (back == null) return;
        ServerLevel level = player.level().getServer().overworld();
        Vec3 at = again(back.plan(), back.road(), back.next(), level);
        float yaw = yaw(back.road().ahead(start(back.plan(), back.next())));
        // See Defences.respawned.
        player.snapTo(at.x, at.y, at.z, yaw, 0);
        player.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw, 0, true);
        player.resetFallDistance();
        Fades.show(player, 0, 20, LIGHTENS);
        Notices.card(player, Notice.Look.DANGER, Component.translatable("message.rpgmod.escort.fell"), Component.translatable("message.rpgmod.escort.fell.again"));
    }

    void forget(ServerPlayer player) {
        fallen.remove(player.getUUID());
        rideOf(player).ifPresent(ride -> ride.lost(player));
    }

    void clear() {
        rides.clear();
        parked.clear();
        resume.clear();
        fallen.clear();
        strays.clear();
    }

    /** Sets one off along a straight line with this player, for tests. */
    public void ride(ServerPlayer player, String id, JsonElement escort, Vec3 from, Vec3 ahead) {
        Escort plan = Escort.parse(escort);
        Vec3 way = ahead.normalize();
        Ride ride = new Ride(id, plan, player.level(), along -> from.add(way.scale(along)), 0);
        rides.add(ride);
        ride.enter(player);
    }

    /** What part of a ride this player is in, for tests: {@code FIGHT} and so on. */
    public Optional<String> phase(ServerPlayer player) {
        return rideOf(player).map(ride -> ride.phase.name());
    }

    /** Whoever attacks this player's cart now, for tests. */
    public List<Mob> attackers(ServerPlayer player) {
        return rideOf(player).map(ride -> ride.comers.standing().stream().filter(Entity::isAlive).toList()).orElse(List.of());
    }

    /** The horse that draws this player's cart, for tests. */
    public Optional<Entity> horse(ServerPlayer player) {
        return rideOf(player).map(ride -> ride.cart.horse());
    }

    /** How many blows this player's cart has taken since the last fight, for tests. */
    public int blows(ServerPlayer player) {
        return rideOf(player).map(ride -> ride.cart.blows()).orElse(0);
    }

    /** Ends all of this player's, for tests. */
    public void stop(ServerPlayer player) {
        resume.remove(player.getUUID());
        rides.stream().filter(ride -> ride.players.contains(player)).toList().forEach(ride -> {
            ride.end();
            rides.remove(ride);
        });
    }
}
