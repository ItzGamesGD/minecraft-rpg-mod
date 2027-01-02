package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.FindLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.LookedInto;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shows every player what their own story has done to the world (decision 0081), see {@link Sight}. What is far away comes
 * and goes unseen; near a player nothing does while they look at it.
 */
public final class Sights implements Scenes.Elsewhere, Npcs.Others, FindLookup {
    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/sights");
    private static final int CHECK_EVERY_TICKS = 10;
    /** From how far something is there, and until when. People and blocks are not drawn from farther than 64 blocks. */
    private static final double COME = 72;
    private static final double GO = 88;
    /** Nobody comes that far in one tick on foot. */
    private static final double LEAP = 12;
    /** The least of a look that takes something in: the cosine of the angle between the two. */
    private static final double IN_VIEW = 0.35;
    private static final int SPEAKS_TICKS = 60;
    private static final int PAUSES_TICKS = 15;
    /** How far from its spot something beside a road may stand if the ground is no good, and how uneven it may be. */
    private static final int STRAYS = 18;
    /** And how much further from it than it says. */
    private static final int OUT = 5;
    private static final double EVEN = 1.6;
    /** The less of it one sees on the way past it, the rather another spot. One where most of it is hidden is the last resort. */
    private static final double HIDES = 60;
    private static final double HIDDEN = 500;
    /** Two of them by a road that are nearer to each other would look like one, which costs that much: less than one nobody sees. */
    private static final double APART = 12;
    private static final double CROWDED = 200;
    /** From these spots along the road, before and behind it, it is to be seen. */
    private static final int[] SEEN_FROM = {-21, -14, -7, 0, 7, 14, 21};
    private static final double SOUND = 24;
    /** From how far bits in the air can be made out. */
    private static final double DRIFTS = 40;
    /** How high the name of what one can look into stands, how far over whatever is solid of it, and how wide and high it is at least to the hand. */
    private static final double NAME = 1.3;
    private static final double OVER = 0.4;
    private static final float WIDE = 1.6F;
    private static final float HIGH = 1.2F;

    // ---- one thing of what a player sees

    private abstract class Piece {
        private final Optional<Condition> when;
        /** Whether the player was near when last asked, so that nothing has to hide from them that was here first. */
        private boolean near;
        private boolean there;
        boolean done;

        private Piece(Optional<Condition> when) {
            this.when = when;
        }

        /** Where it is, or would be. */
        abstract Vec3 at();

        abstract void come(ServerPlayer player);

        abstract void leave();

        /** The world has taken it. */
        abstract boolean lost();

        void tick(ServerPlayer player, int now) {
        }

        /** Someone touched it. */
        boolean touched(ServerPlayer player, Entity entity) {
            return false;
        }

        /** Whether it is somewhere else for this player. */
        boolean away(ServerPlayer player) {
            return false;
        }

        /** Whether it goes before their eyes. */
        boolean vanishes() {
            return false;
        }

        /** Whether it is in the middle of something that is brought to an end, whatever has become of its condition. */
        boolean busy(ServerPlayer player) {
            return false;
        }

        Stream<Mannequin> figures() {
            return Stream.empty();
        }

        /** @param holds whether the sight as a whole is to be seen */
        private void check(ServerPlayer player, boolean holds) {
            Vec3 at = at();
            double far = player.position().distanceTo(at);
            boolean now = far < (near ? GO : COME) && player.level().isPositionEntityTicking(BlockPos.containing(at));
            boolean arrives = now && !near;
            near = now;
            if (there && lost()) {
                leave();
                there = false;
            }
            // Who is gone for good may come again once it is so another time.
            if (done && !there && !fits(player, holds)) done = false;
            boolean wanted = near && !done && !away(player) && (fits(player, holds) || there && busy(player));
            if (wanted == there || near && !arrives && !(there && vanishes()) && notices(player, at)) return;
            there = wanted;
            if (wanted) come(player);
            else leave();
        }

        private boolean fits(ServerPlayer player, boolean holds) {
            return holds && (when.isEmpty() || when.get().test(player));
        }

        private void end() {
            if (there) leave();
            there = false;
            near = false;
        }
    }

    /** Whether the player would see something come or go there: ahead of them, near enough and with nothing between. */
    static boolean notices(ServerPlayer player, Vec3 at) {
        if (Fades.dark(player)) return false;
        Vec3 way = at.add(0, 1, 0).subtract(player.getEyePosition());
        double far = way.length();
        if (far > 64) return false;
        if (far > 2.5 && way.scale(1 / far).dot(player.getLookAngle()) < IN_VIEW) return false;
        return Ground.sees(player, at);
    }

    private final class ThingPiece extends Piece {
        /** The file it belongs to. */
        private final String id;
        private final Sight.Thing thing;
        private final Vec3 at;
        private final float yaw;
        private final List<Entity> parts = new ArrayList<>();
        /** What tells that one can look into it, and what the hand meets. */
        private final List<Entity> label = new ArrayList<>();

        private ThingPiece(String id, Sight.Thing thing, Frame frame) {
            super(thing.when());
            this.id = id;
            this.thing = thing;
            at = frame.at(thing.at()).add(0, thing.up(), 0);
            yaw = frame.yaw(thing.yaw());
        }

        @Override
        Vec3 at() {
            return at;
        }

        @Override
        void come(ServerPlayer player) {
            Optional<UUID> only = Optional.of(player.getUUID());
            thing.horse().ifPresent(color -> {
                Shown.Steed horse = new Shown.Steed(player.level(), only, color);
                horse.snapTo(at.x, at.y, at.z, yaw, 0);
                horse.setYHeadRot(yaw);
                horse.setYBodyRot(yaw);
                parts.add(horse);
            });
            thing.prop().flatMap(props::get).ifPresent(prop -> {
                for (Display part : prop.build(player.level(), only, 0)) {
                    part.snapTo(at.x, at.y, at.z, yaw, 0);
                    parts.add(part);
                }
                parts.addAll(prop.walls(player.level(), only, at, yaw));
            });
            thing.text().ifPresent(text -> {
                Shown.Words words = new Shown.Words(player.level(), only, Component.translatable(text).withStyle(ChatFormatting.BLACK), (float) thing.size());
                // Just before the board.
                Vec3 face = at.add(Cart.ahead(yaw).scale(0.09));
                words.snapTo(face.x, face.y, face.z, yaw, 0);
                parts.add(words);
            });
            parts.forEach(player.level()::addFreshEntity);
            label(player);
        }

        /** The thing itself stays as it is, so this comes and goes even while they look at it. */
        private void label(ServerPlayer player) {
            Sight.Find find = thing.find().orElse(null);
            if (find == null) return;
            boolean wanted = find.when().isEmpty() || find.when().get().test(player);
            if (wanted != label.isEmpty()) return;
            if (!wanted) {
                clear(label);
                return;
            }
            Shown.Words over = Shown.Words.over(player.level(), Optional.of(player.getUUID()), Component.translatable(find.text()), 1);
            over.snapTo(at.x, at.y + Math.max(NAME, tall() + OVER), at.z, 0, 0);
            Shown.Touch touch = new Shown.Touch(player.level(), Optional.of(player.getUUID()), WIDE, (float) Math.max(HIGH, tall()));
            touch.snapTo(at.x, at.y, at.z, 0, 0);
            label.addAll(List.of(over, touch));
            label.forEach(player.level()::addFreshEntity);
        }

        /** How high what stands in the way of a player is. */
        private double tall() {
            return thing.prop().flatMap(props::get).stream().flatMap(prop -> prop.solid().stream()).mapToDouble(box -> box.at().y + box.high()).max().orElse(0);
        }

        private static void clear(List<Entity> some) {
            some.forEach(Entity::discard);
            some.clear();
        }

        @Override
        void tick(ServerPlayer player, int now) {
            if (super.there && now % CHECK_EVERY_TICKS == 0) label(player);
            Sight.Drift drift = thing.drift().orElse(null);
            if (drift == null || !super.there || now % drift.every() != 0 || player.distanceToSqr(at) > DRIFTS * DRIFTS) return;
            RandomSource random = player.getRandom();
            drift.particle().ifPresent(bits -> player.level().sendParticles(player, bits, true, false, at.x + (2 * random.nextDouble() - 1) * drift.wide(), at.y + random.nextDouble() * 0.5,
                    at.z + (2 * random.nextDouble() - 1) * drift.wide(), 1, 0, 0, 0, 0));
        }

        @Override
        boolean touched(ServerPlayer player, Entity entity) {
            if (!(entity instanceof Shown.Touch) || !label.contains(entity)) return false;
            Optional<String> note = thing.find().flatMap(Sight.Find::note);
            if (note.isPresent()) player.sendOverlayMessage(Component.translatable(note.get()));
            else RpgEvents.post(new LookedInto(player, id));
            return true;
        }

        @Override
        void leave() {
            clear(parts);
            clear(label);
        }

        @Override
        boolean lost() {
            return Stream.concat(parts.stream(), label.stream()).anyMatch(Entity::isRemoved);
        }
    }

    private final class PersonPiece extends Piece {
        private final String id;
        private final Sight.Person who;
        private final Frame frame;
        private final Vec3 home;
        private final float yaw;
        private Shown.Person figure;
        private Shown.Block seat;
        private Actor actor;
        private final Caller caller;
        /** They themselves, earlier. */
        private Optional<Piece> earlier = Optional.empty();
        private boolean met;
        /** While they speak or wave they do nothing else. */
        private int busyUntil = Integer.MIN_VALUE;
        private int wavesUntil = Integer.MIN_VALUE;

        private PersonPiece(String id, Sight.Person who, Frame frame) {
            super(who.when());
            this.id = id;
            this.who = who;
            this.frame = frame;
            home = frame.at(who.at()).add(0, who.up(), 0);
            yaw = frame.yaw(who.yaw());
            caller = new Caller(who.calls(), who.name().isPresent());
        }

        @Override
        Vec3 at() {
            return figure == null ? home : figure.position();
        }

        @Override
        void come(ServerPlayer player) {
            Optional<UUID> only = Optional.of(player.getUUID());
            figure = new Shown.Person(player.level(), only);
            Figures.dress(figure, Optional.of(who.skin()), who.hand(), who.child());
            who.name().ifPresent(name -> Cart.named(figure, name));
            if (who.shield()) figure.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            figure.snapTo(home.x, home.y, home.z, yaw, 0);
            figure.setYHeadRot(yaw);
            figure.setYBodyRot(yaw);
            if (who.sits()) {
                seat = new Shown.Block(player.level(), only);
                seat.snapTo(home.x, home.y, home.z, yaw, 0);
                player.level().addFreshEntity(seat);
                figure.startRiding(seat, true, false);
            }
            actor = new Actor(figure, frame, who.sits(), who.pose());
            player.level().addFreshEntity(figure);
            Townsfolk.letPass(figure);
            met = false;
            actor.play(who.does(), true);
        }

        @Override
        void leave() {
            if (figure != null) figure.discard();
            if (seat != null) seat.discard();
            caller.leave();
            figure = null;
            seat = null;
            actor = null;
        }

        @Override
        boolean lost() {
            return figure.isRemoved();
        }

        @Override
        boolean away(ServerPlayer player) {
            return with.test(player, who.skin()) || earlier.filter(piece -> piece.there).isPresent();
        }

        @Override
        boolean vanishes() {
            return done && actor.vanished();
        }

        @Override
        boolean busy(ServerPlayer player) {
            return npcs.talksWith(player, figure) || met && !actor.idle();
        }

        @Override
        void tick(ServerPlayer player, int now) {
            if (actor == null || figure.isRemoved()) return;
            // Whoever is talked with does nothing else until a moment later.
            if (npcs.talksWith(player, figure)) hold(now + PAUSES_TICKS, Optional.empty());
            if (!met && now >= busyUntil && now % 5 == 0 && who.meets().filter(meeting -> figure.distanceToSqr(player) < meeting.within() * meeting.within()
                    && (meeting.when().isEmpty() || meeting.when().get().test(player)) && notices(player, figure.position())).isPresent()) {
                met = true;
                actor.play(who.meets().get().does(), false);
            } else if (actor.idle() && !who.does().isEmpty()) actor.play(who.does(), true);
            actor.tick(now, Optional.of(player));
            if (actor.gone()) done = true;
            if (vanishes()) {
                super.check(player, false);
                return;
            }
            caller.tick(figure, List.of(player), now);
            if (now >= busyUntil && now % CHECK_EVERY_TICKS == 0 && caller.calls(figure, player, now)) {
                wavesUntil = now + Caller.WAVES_TICKS;
                hold(wavesUntil, Optional.of(player.position()));
            }
            Caller.wave(figure, now, wavesUntil);
        }

        private void hold(int until, Optional<Vec3> toward) {
            busyUntil = until;
            actor.hold(until, toward);
        }

        @Override
        boolean touched(ServerPlayer player, Entity entity) {
            if (figure == null || entity != figure) return false;
            int until = player.level().getServer().getTickCount() + SPEAKS_TICKS;
            if (npcs.discuss(player, partner())) {
                hold(until, Optional.empty());
                return true;
            }
            return speech.answer(player, new Speech.Voice("sight/" + id, figure, partner().name(), who.says(), line -> hold(until,
                    line.toward().flatMap(toward -> toward.spot()).map(spot -> frame.at(new Act.Spot(spot.x(), spot.z())))))).isPresent();
        }

        private Npcs.Partner partner() {
            return new Npcs.Partner(id, figure, who.name().or(who::who).<Component>map(Component::translatable).orElse(Component.empty()), Townsfolk.NOTHING);
        }

        @Override
        Stream<Mannequin> figures() {
            return Stream.ofNullable(figure);
        }
    }

    /** A cart on the road, one way and then once more. */
    private final class TravellerPiece extends Piece {
        private final String id;
        private final Sight.Traveller who;
        private final Road road;
        private final double length;
        private double at;
        private Footing footing;
        private Cart cart;
        private int heldUntil;
        private boolean waved;

        private TravellerPiece(String id, Sight.Traveller who, MinecraftServer server) {
            super(Optional.empty());
            this.id = id;
            this.who = who;
            Road whole = Road.of(trails, server, who.trail());
            Road way = who.from() < who.to() ? along -> whole.at(who.from() + along) : Road.back(whole, who.from());
            road = along -> way.beside(along, who.side());
            length = Math.abs(who.to() - who.from());
            at = length * Math.floorMod(id.hashCode(), 100) / 100;
        }

        @Override
        Vec3 at() {
            if (cart != null) return cart.horse().position();
            Vec3 there = road.at(at);
            ServerLevel level = server().overworld();
            BlockPos column = BlockPos.containing(there);
            return there.add(0, level.isPositionEntityTicking(column) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()) : 64, 0);
        }

        private MinecraftServer server() {
            return trailServer;
        }

        @Override
        void come(ServerPlayer player) {
            Optional<UUID> only = Optional.of(player.getUUID());
            footing = new Footing(player.level(), road, at);
            Shown.Person driver = new Shown.Person(player.level(), only);
            Figures.dress(driver, Optional.of(who.skin()), Optional.empty(), false);
            cart = new Cart(player.level(), only, who.props().stream().flatMap(prop -> props.get(prop).stream()).toList(), Optional.empty(), who.horse(), driver, footing.middle(at),
                    Road.yaw(road.ahead(at)));
            footing.put(cart, at);
        }

        @Override
        void leave() {
            if (cart != null) cart.discard();
            cart = null;
            waved = false;
        }

        @Override
        boolean lost() {
            return cart.horse().isRemoved();
        }

        @Override
        void tick(ServerPlayer player, int now) {
            // Away from everyone it goes on as well.
            boolean goes = now >= heldUntil && (cart == null || !inTheWay(player));
            if (goes) at += who.speed();
            if (at > length) {
                // The next one comes along the same way, once this one is out of sight.
                if (cart != null && player.distanceToSqr(cart.horse()) < 64 * 64 && notices(player, cart.horse().position())) {
                    at = length;
                    return;
                }
                super.end();
                at = 0;
                return;
            }
            if (cart == null) return;
            footing.put(cart, at);
            boolean near = player.distanceToSqr(cart.driver()) < 100;
            cart.look(near ? player : null, cart.driver().yBodyRot);
            if (near && !waved && notices(player, cart.driver().position())) {
                waved = true;
                cart.driver().swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            }
            if (goes && now % 9 == 0 && player.distanceToSqr(cart.horse()) < SOUND * SOUND) Actor.hear(player, Holder.direct(SoundEvents.HORSE_STEP), cart.horse().position(), 0.35F, 1);
        }

        private boolean inTheWay(ServerPlayer player) {
            Vec3 way = player.position().subtract(cart.horse().position());
            return way.horizontalDistance() < 3.5 && way.dot(Cart.ahead(cart.horse().getYRot())) > 0;
        }

        @Override
        boolean touched(ServerPlayer player, Entity entity) {
            if (cart == null || !cart.owns(entity)) return false;
            heldUntil = player.level().getServer().getTickCount() + SPEAKS_TICKS;
            speech.answer(player, new Speech.Voice("sight/" + id, cart.driver(), Component.translatable(who.who().orElse("")), who.says(), line -> { }));
            // Whatever they say, nobody rides away on it.
            return true;
        }

        @Override
        Stream<Mannequin> figures() {
            return Stream.ofNullable(cart).map(Cart::driver);
        }
    }

    /** All of one sight, for one player. */
    private final class Showing {
        private final Sight sight;
        private final List<Piece> pieces = new ArrayList<>();
        private final Set<Piece> civil = new HashSet<>();

        private Showing(Identifier id, Sight sight, Frame frame, MinecraftServer server) {
            this.sight = sight;
            for (Sight.Thing thing : sight.things()) pieces.add(new ThingPiece(id.getPath(), thing, frame));
            Map<String, Piece> people = new HashMap<>();
            sight.people().forEach((name, person) -> {
                PersonPiece piece = new PersonPiece(id.getPath() + "/" + name, person, frame);
                piece.earlier = person.after().map(people::get);
                people.put(name, piece);
                pieces.add(piece);
                if (!person.stays()) civil.add(piece);
            });
            sight.carts().forEach((name, traveller) -> pieces.add(new TravellerPiece(id.getPath() + "/" + name, traveller, server)));
        }

        private void check(ServerPlayer player) {
            boolean holds = sight.when().isEmpty() || sight.when().get().test(player);
            boolean fought = sight.where().place().filter(townsfolk::empty).isPresent();
            for (Piece piece : pieces) {
                if (fought && civil.contains(piece)) piece.end();
                else piece.check(player, holds);
            }
        }

        private void end() {
            pieces.forEach(Piece::end);
        }
    }

    private static final class Viewer {
        private final Map<Sight, Showing> showings = new IdentityHashMap<>();
        private Vec3 last = Vec3.ZERO;
    }

    private final PlaceLookup places;
    private final TrailLookup trails;
    private final Townsfolk townsfolk;
    private final Npcs npcs;
    private final Speech speech;
    private final DataFolder<Prop> props;
    private final DataFolder<Sight> sights = DataFolders.register("sights", (id, json) -> Sight.parse(json), (files, problem) ->
            files.forEach((file, sight) -> sight.check(text -> problem.accept(file + " " + text))));
    /** Whether someone of the story, by their picture, goes about with a player at the moment. */
    private BiPredicate<ServerPlayer, String> with = (player, person) -> false;
    private final Map<UUID, Viewer> viewers = new HashMap<>();
    /** Where each sight is, once its part of the world has been seen. Empty if there is no room for it. */
    private final Map<Sight, Optional<Frame>> frames = new IdentityHashMap<>();
    private MinecraftServer trailServer;

    Sights(PlaceLookup places, TrailLookup trails, Townsfolk townsfolk, Npcs npcs, Speech speech, DataFolder<Prop> props) {
        this.places = places;
        this.trails = trails;
        this.townsfolk = townsfolk;
        this.npcs = npcs;
        this.speech = speech;
        this.props = props;
    }

    void tick(MinecraftServer server) {
        trailServer = server;
        int now = server.getTickCount();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Viewer viewer = viewers.computeIfAbsent(player.getUUID(), id -> new Viewer());
            boolean here = player.level() == server.overworld();
            // Whoever is suddenly somewhere else is not to see things pop up.
            boolean leapt = viewer.last.distanceToSqr(player.position()) > LEAP * LEAP;
            viewer.last = player.position();
            if (leapt || Fades.dark(player) || Math.floorMod(now + player.getId(), CHECK_EVERY_TICKS) == 0) {
                if (here) check(server, player, viewer);
                else viewer.showings.values().forEach(Showing::end);
            }
            if (here) viewer.showings.values().forEach(showing -> showing.pieces.forEach(piece -> piece.tick(player, now)));
        }
    }

    private void check(MinecraftServer server, ServerPlayer player, Viewer viewer) {
        viewer.showings.entrySet().removeIf(entry -> {
            boolean stale = !camps.contains(entry.getKey()) && sights.all().values().stream().noneMatch(sight -> sight == entry.getKey());
            if (stale) entry.getValue().end();
            return stale;
        });
        sights.all().forEach((id, sight) -> {
            if (viewer.showings.containsKey(sight)) return;
            frame(server, id, sight).ifPresent(frame -> viewer.showings.put(sight, new Showing(id, sight, frame, server)));
        });
        viewer.showings.values().forEach(showing -> showing.check(player));
    }

    // ---- where it is

    private Optional<Frame> frame(MinecraftServer server, Identifier id, Sight sight) {
        Optional<Frame> known = frames.get(sight);
        if (known != null) return known;
        ServerLevel level = server.overworld();
        Sight.Where where = sight.where();
        if (where.place().isPresent()) return places.anchor(server, where.place().get()).flatMap(anchor -> {
            Act.Spot ground = where.ground().orElse(new Act.Spot(0, 0));
            BlockPos column = anchor.column((int) ground.x(), (int) ground.z());
            if (where.strays() > 0) return around(level, sight, column, anchor.yaw(0));
            if (!level.isPositionEntityTicking(column)) return Optional.empty();
            Frame frame = Frame.of(level, anchor, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()), where.ground().isPresent());
            frames.put(sight, Optional.of(frame));
            return Optional.of(frame);
        });
        if (where.road().isPresent()) return beside(level, id, sight, where.road().get());
        // Nothing but carts, which know their own way.
        return trails.column(server, sight.carts().values().iterator().next().trail(), 0, 0).map(start -> new Frame(level, Vec3.atBottomCenterOf(start), 0, false, false));
    }

    /** Whether everything around is there to be looked at. */
    private static boolean loaded(ServerLevel level, BlockPos column) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (!level.isPositionEntityTicking(column.offset(x * 16, 0, z * 16))) return false;
        return true;
    }

    /** Out in the wild: near that spot, where the ground is most even. There always is such a place, so that nobody looks for it in vain. */
    private Optional<Frame> around(ServerLevel level, Sight sight, BlockPos column, float turn) {
        if (!loaded(level, column)) return Optional.empty();
        int strays = sight.where().strays();
        Frame best = null;
        double least = Double.MAX_VALUE;
        for (int x = -strays; x <= strays; x++) for (int z = -strays; z <= strays; z++) {
            double far = Math.hypot(x, z);
            if (far > strays || far >= least) continue;
            Vec3 there = Vec3.atBottomCenterOf(column.offset(x, 0, z));
            Frame frame = new Frame(level, there.with(Direction.Axis.Y, height(level, there)), turn, false, false);
            double cost = unevenness(frame, sight) * 40 + far;
            if (cost >= least) continue;
            least = cost;
            best = frame;
        }
        Optional<Frame> found = Optional.of(best);
        frames.put(sight, found);
        return found;
    }

    /** Beside a road: the nearest spot around, rather on its own side, with room for all of it on even ground and in sight of whoever comes along. */
    private Optional<Frame> beside(ServerLevel level, Identifier id, Sight sight, Sight.Beside beside) {
        BlockPos column = trails.column(level.getServer(), beside.trail(), beside.at(), 0).orElse(null);
        if (column == null || !loaded(level, column)) return Optional.empty();
        Road road = Road.of(trails, level.getServer(), beside.trail());
        Frame best = null;
        double least = Double.MAX_VALUE;
        int[] sides = beside.side() == 0 ? new int[] {0} : new int[] {1, -1};
        List<Vec3> others = others(level, sight);
        // From where it should be outwards, so that few have to be looked at closely.
        for (int step = 0; step <= 2 * STRAYS; step++) {
            int along = step % 2 == 0 ? -step / 2 : (step + 1) / 2;
            double at = beside.at() + along;
            for (int more = 0; more <= (beside.side() == 0 ? 0 : OUT); more++) {
                for (int side : sides) {
                    double out = side * (beside.side() + Integer.signum(beside.side()) * more);
                    Frame frame = Frame.beside(level, road, at, out, height(level, road.beside(at, out)), side < 0);
                    double rough = unevenness(frame, sight);
                    double cost = rough * 40 + Math.abs(along) + 1.5 * more + (side < 0 ? 12 : 0);
                    if (others.stream().anyMatch(other -> other.subtract(frame.middle()).horizontalDistance() < APART)) cost += CROWDED;
                    if (rough > EVEN || cost >= least) continue;
                    if (side != 0) {
                        cost += 8 * Math.max(0, Math.abs(frame.middle().y - height(level, road.at(at))) - 1);
                        // Looked at last, because it takes longest.
                        if (cost < least) cost += hidden(frame, road, at, sight);
                        if (cost >= least) continue;
                    }
                    least = cost;
                    best = frame;
                }
            }
        }
        Optional<Frame> found = Optional.ofNullable(best);
        if (found.isEmpty()) LOGGER.warn("no room for {} beside {} at {}", id, beside.trail(), beside.at());
        frames.put(sight, found);
        return found;
    }

    /** Where the other sights by a road are, or are meant to be. */
    private List<Vec3> others(ServerLevel level, Sight sight) {
        List<Vec3> others = new ArrayList<>();
        for (Sight other : sights.all().values()) {
            Sight.Beside beside = other.where().road().orElse(null);
            if (other == sight || beside == null) continue;
            Optional<Frame> frame = frames.get(other);
            if (frame == null) others.add(Road.of(trails, level.getServer(), beside.trail()).beside(beside.at(), beside.side()));
            else frame.map(Frame::middle).ifPresent(others::add);
        }
        return others;
    }

    private static double height(ServerLevel level, Vec3 at) {
        BlockPos column = BlockPos.containing(at);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
    }

    /** What it costs that not all of its people and things are to be seen from everywhere on the way past them. */
    private static double hidden(Frame frame, Road road, double at, Sight sight) {
        List<Vec3> marks = Stream.concat(sight.people().values().stream().flatMap(person -> Stream.of(0.6, 1.5).map(up -> frame.at(person.at()).add(0, up, 0))),
                sight.things().stream().filter(thing -> thing.drift().isEmpty()).map(thing -> frame.at(thing.at()).add(0, 0.5, 0))).toList();
        int hidden = 0;
        for (int far : SEEN_FROM) {
            Vec3 there = road.at(at + far);
            Vec3 eyes = there.add(0, height(frame.level(), there) + 1.6, 0);
            for (Vec3 mark : marks) if (Ground.hides(frame.level(), eyes, mark)) hidden++;
        }
        double share = (double) hidden / (SEEN_FROM.length * Math.max(1, marks.size()));
        return HIDES * share + (share > 0.5 ? HIDDEN : 0);
    }

    /** By how much the ground of its things and people differs from their middle; far too much where nobody can stand. */
    private static double unevenness(Frame frame, Sight sight) {
        double worst = 0;
        for (Sight.Thing thing : sight.things()) {
            if (thing.drift().isPresent()) continue;
            Vec3 at = frame.at(thing.at());
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) worst = Math.max(worst, off(frame, at.x + x, at.z + z));
        }
        for (Sight.Person person : sight.people().values()) worst = Math.max(worst, off(frame, frame.at(person.at()).x, frame.at(person.at()).z) - 1);
        return worst;
    }

    private static double off(Frame frame, double x, double z) {
        return Math.abs(frame.ground(x, z).orElse(frame.middle().y + 9) - frame.middle().y);
    }

    // ---- for others

    void unless(BiPredicate<ServerPlayer, String> with) {
        this.with = with;
    }

    private Stream<Piece> shown(ServerPlayer player, String person) {
        return Stream.ofNullable(viewers.get(player.getUUID())).flatMap(viewer -> viewer.showings.values().stream()).flatMap(showing -> showing.pieces.stream())
                .filter(piece -> piece.there && piece instanceof PersonPiece one && one.who.skin().equals(person));
    }

    @Override
    public Optional<Vec3> called(ServerPlayer player, String person, double near) {
        return shown(player, person).filter(piece -> piece.at().distanceTo(player.position()) < near).findFirst().map(piece -> {
            Vec3 at = piece.at();
            piece.end();
            return at;
        });
    }

    @Override
    public Optional<Mannequin> seen(ServerPlayer player, String person) {
        return shown(player, person).flatMap(Piece::figures).findFirst();
    }

    // ---- by the name of their file and their own, like hunters_hurt/hunter (decision 0085)

    private static Optional<Identifier> file(String id) {
        return id.indexOf('/') > 0 ? Optional.of(RpgIds.id(id.substring(0, id.indexOf('/')))) : Optional.empty();
    }

    private Optional<Sight.Person> person(String id) {
        return file(id).flatMap(sights::get).map(sight -> sight.people().get(id.substring(id.indexOf('/') + 1)));
    }

    private Optional<PersonPiece> there(ServerPlayer player, String id) {
        return Stream.ofNullable(viewers.get(player.getUUID())).flatMap(viewer -> viewer.showings.values().stream()).flatMap(showing -> showing.pieces.stream())
                .filter(piece -> piece.there && piece instanceof PersonPiece one && one.id.equals(id)).map(PersonPiece.class::cast).findFirst();
    }

    @Override
    public boolean knows(String id) {
        return person(id).isPresent();
    }

    @Override
    public Optional<Npcs.Partner> partner(ServerPlayer player, String id) {
        return there(player, id).map(PersonPiece::partner);
    }

    @Override
    public Optional<BlockPos> column(ServerPlayer player, String id) {
        if (person(id).isEmpty()) return Optional.empty();
        return there(player, id).map(piece -> BlockPos.containing(piece.at())).or(() -> column(player, sights.get(file(id).orElseThrow()).orElseThrow(), person(id).orElseThrow().at()));
    }

    /** Where in the world that spot of it is, or about where as long as nobody has been near. */
    private Optional<BlockPos> column(ServerPlayer player, Sight sight, Act.Spot at) {
        Sight.Where where = sight.where();
        Act.Spot from = where.built().isPresent() ? new Act.Spot(0, 0) : where.ground().orElse(new Act.Spot(0, 0));
        return Optional.ofNullable(frames.get(sight)).flatMap(frame -> frame).map(frame -> BlockPos.containing(frame.at(at)))
                .or(() -> where.place().flatMap(place -> places.anchor(player.level().getServer(), place)).map(anchor -> anchor.column((int) (from.x() + at.x()), (int) (from.z() + at.z()))))
                .or(() -> where.road().flatMap(road -> trails.column(player.level().getServer(), road.trail(), road.at(), road.side())));
    }

    /** The one thing to look into in a sight of that name. */
    private Optional<Sight.Thing> thing(String find) {
        return sights.get(RpgIds.id(find)).flatMap(sight -> sight.things().stream().filter(thing -> thing.find().isPresent()).findFirst());
    }

    @Override
    public boolean known(String find) {
        return thing(find).isPresent();
    }

    @Override
    public Optional<BlockPos> where(ServerPlayer player, String find) {
        return thing(find).flatMap(thing -> column(player, sights.get(RpgIds.id(find)).orElseThrow(), thing.at()));
    }

    @Override
    public Optional<Mannequin> beside(ServerPlayer player, String person) {
        return there(player, person).map(piece -> piece.figure);
    }

    /** Someone touched it. False if it is nothing of this player's, or has nothing to say. */
    public boolean touched(ServerPlayer player, Entity entity) {
        Viewer viewer = viewers.get(player.getUUID());
        return viewer != null && viewer.showings.values().stream().flatMap(showing -> showing.pieces.stream()).anyMatch(piece -> piece.touched(player, entity));
    }

    void forget(UUID player) {
        Viewer viewer = viewers.remove(player);
        if (viewer != null) viewer.showings.values().forEach(Showing::end);
    }

    void clear() {
        viewers.clear();
        frames.clear();
        camps.clear();
    }

    // ---- for tests

    private final Set<Sight> camps = Collections.newSetFromMap(new IdentityHashMap<>());

    /** Shows this player such a file around another spot than its own. */
    public void camp(ServerPlayer player, String id, JsonElement json, BlockPos middle) {
        Sight sight = Sight.parse(json);
        camps.add(sight);
        Frame frame = new Frame(player.level(), Vec3.atBottomCenterOf(middle), 0, true, false);
        viewers.computeIfAbsent(player.getUUID(), who -> new Viewer()).showings.put(sight, new Showing(RpgIds.id(id), sight, frame, player.level().getServer()));
    }

    public void breakUp(ServerPlayer player) {
        forget(player.getUUID());
    }

    /** Whoever of a sight this player sees now. */
    public List<Mannequin> figures(ServerPlayer player) {
        return Optional.ofNullable(viewers.get(player.getUUID())).stream().flatMap(viewer -> viewer.showings.values().stream()).flatMap(showing -> showing.pieces.stream())
                .filter(piece -> piece.there).flatMap(Piece::figures).toList();
    }

    /** Which sights have found their ground, and which have none. */
    public Map<Identifier, Boolean> grounds() {
        Map<Identifier, Boolean> found = new HashMap<>();
        sights.all().forEach((id, sight) -> Optional.ofNullable(frames.get(sight)).ifPresent(frame -> found.put(id, frame.isPresent())));
        return found;
    }

    /** The middle of a sight, once its part of the world has been seen. */
    @Override
    public Optional<Vec3> middle(String id) {
        return sights.get(RpgIds.id(id)).flatMap(sight -> Optional.ofNullable(frames.get(sight)).flatMap(frame -> frame)).map(Frame::middle);
    }
}
