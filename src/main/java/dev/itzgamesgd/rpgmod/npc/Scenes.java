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
import dev.itzgamesgd.rpgmod.core.interact.Saying;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

/**
 * Plays the {@link Scene}s (decision 0057): the person of the story who turns up around a player, runs, waits and talks, or
 * goes about with them (decision 0085). Everyone has their own, which nobody else sees and which is never saved. Whoever is
 * lost turns up again further on, so nothing can go wrong for good.
 */
public final class Scenes implements Npcs.Others {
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
    /** Someone who goes along walks this far ahead of the player and this far beside them, where they are seen, and comes closer from this far. */
    private static final double AHEAD = 4;
    private static final double ABREAST = 2.2;
    private static final double FOLLOWS = 5;
    private static final double BESIDE = 3;
    /** The fastest they are, to catch up with someone who dashes on. */
    private static final double SPRINT = 0.42;
    /** Farther behind than this, or when they have found no way so many times, they turn up again nearer. */
    private static final double LAGS = 38;
    private static final int STUCK = 8;
    /** How near the player whoever attacks them is taken on, and from how much health on somebody is too strong. */
    private static final double HELPS = 14;
    private static final float STRONG = 60;
    /** How far they keep from that one. */
    private static final double CLEAR = 9;
    /** The player is nearly down with less than this share of their health. */
    private static final float NEARLY = 0.35F;
    /** A fight that took this long is worth a word. */
    private static final int A_FIGHT = 60;
    /** Someone who falls is carried this far away, back along the way they came, of which so many seconds are remembered. */
    private static final double CARRIED = 32;
    private static final int REMEMBERS = 120;
    /** Once they can see again. */
    private static final int WAKES = 45;
    /** From how near words said in passing are for the player. */
    private static final double PASSING = 16;
    /** This near they stand still while they point at something or are talked with. */
    private static final double STANDS = 10;
    /** What is remembered as told once someone who goes along has joined, and once they have gone their own way again. */
    private static final String THERE = "/there";
    private static final String GONE = "/gone";
    /** Who has said goodbye is gone this far away. */
    private static final double PARTED = 26;

    /** Someone only one player sees. */
    private static final class Figure extends Fighter.Figure {
        private final UUID watcher;
        /** Whether they fight, and can be fought. */
        private boolean fights;

        private Figure(ServerPlayer watcher) {
            super(watcher.level());
            this.watcher = watcher.getUUID();
        }

        @Override
        public boolean broadcastToPlayer(ServerPlayer player) {
            return player.getUUID().equals(watcher) && super.broadcastToPlayer(player);
        }

        @Override
        public boolean canBeSeenAsEnemy() {
            return fights;
        }

        @Override
        public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
            return fights && super.hurtServer(level, source, amount);
        }
    }

    /** Where else a person of the story is to be seen. */
    interface Elsewhere {
        /** They leave what they are at there to go with this player, if they are no farther away. Where they stood. */
        Optional<Vec3> called(ServerPlayer player, String person, double near);

        /** The same person there, to put in a word. */
        Optional<Mannequin> seen(ServerPlayer player, String person);
    }

    private final PlaceLookup places;
    private final TrailLookup trails;
    private final Npcs npcs;
    private final Speech speech;
    private final List<Elsewhere> elsewhere = new ArrayList<>();
    /** Asked for each time: quests and combat start after the npcs do. */
    private final Supplier<Optional<StoryLookup>> story;
    private final Supplier<Optional<RaidLookup>> raids;
    private final Supplier<Optional<CombatLookup>> combat;
    private final DataFolder<Scene> scenes = DataFolders.register("scenes", (id, json) -> Scene.parse(json), (files, problem) ->
            files.forEach((file, scene) -> scene.check(text -> problem.accept(file + " " + text))));
    private final DataFolder<Companion> companions = DataFolders.register("companions", (id, json) -> Companion.parse(json), (files, problem) ->
            files.forEach((file, companion) -> companion.check(text -> problem.accept(file + " " + text))));
    private final Map<UUID, Act> acts = new HashMap<>();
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
        carried.clear();
        staged.clear();
    }

    /** Says who else may have one of the people at the moment. */
    void ask(Elsewhere other) {
        elsewhere.add(other);
    }

    private Optional<Vec3> called(ServerPlayer player, String person, double near) {
        return elsewhere.stream().flatMap(other -> other.called(player, person, near).stream()).findFirst();
    }

    private boolean fighting(ServerPlayer player) {
        return combat.get().filter(fights -> fights.fighting(player)).isPresent();
    }

    /** Someone touched it: one can talk with whom one knows, and anybody else says again what they have just said. False if it is none of them. */
    boolean touched(ServerPlayer player, Entity entity) {
        Act act = acts.get(player.getUUID());
        if (act == null || act.figure != entity) return false;
        // A window in the middle of a fight, perhaps from a blow gone astray, would cost health.
        if (fighting(player)) act.last.ifPresent(line -> speech.show(player, act.figure, act.name(), line));
        else if (!act.talkWith(player)) act.last.ifPresent(line -> speech.answer(player, act.figure, act.name(), line));
        return true;
    }

    // ---- whom one knows

    private Optional<Act> with(ServerPlayer player, String person) {
        return Optional.ofNullable(acts.get(player.getUUID())).filter(act -> act.figure != null && act.person.equals(person));
    }

    /** Whether this person is around this player, and so nowhere else for them. */
    boolean has(ServerPlayer player, String person) {
        return with(player, person).isPresent();
    }

    /** This person is needed elsewhere, and is not seen in two places: they go on there from where they were. */
    Optional<Vec3> leaves(ServerPlayer player, String person) {
        return with(player, person).map(act -> {
            Vec3 at = act.figure.position();
            act.vanish();
            return at;
        });
    }

    @Override
    public boolean knows(String id) {
        return companions.get(RpgIds.id(id)).isPresent();
    }

    @Override
    public Optional<Npcs.Partner> partner(ServerPlayer player, String id) {
        return with(player, id).flatMap(act -> companions.get(RpgIds.id(id)).flatMap(companion -> npcs.dialogue(companion.dialogue()))
                .map(dialogue -> new Npcs.Partner(id, act.figure, Component.translatable(Saying.name(id)), dialogue)));
    }

    @Override
    public Optional<BlockPos> column(ServerPlayer player, String id) {
        return with(player, id).map(act -> act.figure.blockPosition());
    }

    @Override
    public Optional<BlockPos> teller(ServerPlayer player, String scene) {
        return Optional.ofNullable(acts.get(player.getUUID())).filter(act -> act.figure != null && act.id.equals(scene)).map(act -> act.figure.blockPosition());
    }

    @Override
    public Optional<Mannequin> beside(ServerPlayer player, String person) {
        return with(player, person).<Mannequin>map(act -> act.figure).or(() -> elsewhere.stream().flatMap(other -> other.seen(player, person).stream()).findFirst());
    }

    /** Something has happened to this player for which whoever goes along with them has a word. */
    void happened(ServerPlayer player, Companion.On on) {
        Act act = acts.get(player.getUUID());
        if (act != null && act.along().isPresent()) act.react(player, on, player.level().getServer().getTickCount());
    }

    /** Whoever was too strong for them is beaten. */
    void beaten(ServerPlayer player, Mob mob) {
        if (mob.getMaxHealth() >= STRONG) happened(player, Companion.On.BEATEN);
    }

    /** The player falls: whom they know and have beside them takes them away from there. */
    void fell(ServerPlayer player) {
        Act act = acts.get(player.getUUID());
        if (act == null || act.figure == null || !knows(act.person) || act.figure.distanceTo(player) > LAGS) return;
        act.safe(player).ifPresent(spot -> carried.put(player.getUUID(), spot));
    }

    /** And wakes up there. */
    void respawned(ServerPlayer player) {
        Vec3 spot = carried.remove(player.getUUID());
        Act act = acts.get(player.getUUID());
        ServerLevel level = player.level().getServer().overworld();
        if (spot == null || act == null || player.level() != level) return;
        level.getChunk(BlockPos.containing(spot));
        raids.get().ifPresent(all -> all.callOff(player));
        // See Defences.respawned.
        player.snapTo(spot.x, spot.y, spot.z, player.getYRot(), 0);
        player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), player.getYRot(), 0, true);
        player.setHealth(player.getMaxHealth());
        player.resetFallDistance();
        Fades.show(player, 0, 30, 40);
        act.wakes = true;
        act.vanish();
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
        /** How far they were from the player when they last looked for the way. */
        private double lastAway;
        private List<String> lines = List.of();
        /** Whether all of them are said, as if there are none. */
        private boolean over = true;
        private int next;
        private int speakAt;
        /** Until then the last line is being read. */
        private int busy;
        private int toldAt = Integer.MAX_VALUE;
        private Optional<Component> last = Optional.empty();

        /** What is left to say of something said in passing, and what they have asked the player and got no answer to. */
        private final Deque<Saying> words = new ArrayDeque<>();
        private Optional<Saying> asked = Optional.empty();
        private Optional<Vec3> points = Optional.empty();
        /** Whether what they say is a goodbye, and whether they have said it. */
        private boolean leaving;
        private boolean gone;
        private final Map<Companion.On, Integer> rests = new EnumMap<>(Companion.On.class);
        /** Someone who goes along: how they fight, whom, who is too strong for them, and since when there is somebody. */
        private Optional<Fighter> fighter = Optional.empty();
        private List<Mob> foes = List.of();
        private Optional<Mob> strong = Optional.empty();
        private int foughtSince = -1;
        private int stuck;
        /** Whether the player is about to wake up beside them, and when they say something about it. */
        private boolean wakes;
        private int wokeAt = Integer.MAX_VALUE;
        /** Where the player goes to: how far in a tick, evened out. */
        private Vec3 pace = Vec3.ZERO;
        private Vec3 was = Vec3.ZERO;
        /** Where the player was while nobody was after them, once a second, the latest last. */
        private final Deque<Vec3> steps = new ArrayDeque<>();

        private void vanish() {
            if (figure != null) figure.discard();
            figure = null;
            way.stop();
            there = false;
            waits = false;
            looked = 0;
            fighter = Optional.empty();
            stuck = 0;
        }

        private Optional<Scene.Move.Along> along() {
            return scene != null && scene.move() instanceof Scene.Move.Along along ? Optional.of(along) : Optional.empty();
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
            words.clear();
            asked = Optional.empty();
            points = Optional.empty();
            leaving = false;
            gone = Told.has(player, id + GONE);
            // Whoever is with the player already need not come.
            there = same && figure != null && (scene.move() instanceof Scene.Move.Come && there && figure.distanceTo(player) < CLOSE
                    || scene.move() instanceof Scene.Move.Along && figure.distanceTo(player) < PASSING);
            if (scene == null) return;
            if (!same) vanish();
            person = scene.person();
            bringsLater(now);
            if (figure == null) return;
            equip(player);
            if (along().isPresent()) {
                if (there) meet(player, scene.first(), now);
                else say(List.of(), false, now);
            } else say(there ? scene.there() : opening(), false, now);
            speakAt = Math.max(speakAt, now + BREATH);
        }

        /** What they fight with, if they do in this scene, and nothing otherwise. */
        private void equip(ServerPlayer player) {
            Optional<Scene.Move.Along> along = along();
            figure.fights = along.flatMap(Scene.Move.Along::hand).isPresent();
            fighter = figure.fights ? Optional.of(Fighter.helper(figure, player, along.get().power()).hold(HELPS)) : Optional.empty();
            figure.setItemSlot(EquipmentSlot.MAINHAND, along.flatMap(Scene.Move.Along::hand).flatMap(BuiltInRegistries.ITEM::getOptional).map(ItemStack::new).orElse(ItemStack.EMPTY));
            figure.setItemSlot(EquipmentSlot.OFFHAND, along.filter(Scene.Move.Along::shield).isPresent() ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
            figure.setCustomName(name());
        }

        /** Someone who goes along says why, but only once. */
        private void meet(ServerPlayer player, List<String> lines, int now) {
            String what = id + (lines == scene.first() ? "/first" : THERE);
            boolean said = lines.isEmpty() || Told.has(player, what);
            say(said ? List.of() : lines, false, now);
            if (said) toldAt = now + TOLD;
            else Told.tell(player, what);
        }

        /** Those who are told of wait for that line. */
        private void bringsLater(int now) {
            bringAt = scene.brings().map(brings -> brings.with().isPresent() ? Integer.MAX_VALUE : now + brings.after()).orElse(Integer.MAX_VALUE);
        }

        /** Returns whether nothing is left to do. */
        private boolean tick(ServerPlayer player, int now) {
            follow(player, now);
            if (figure != null && (figure.isRemoved() || figure.level() != player.level() || figure.distanceTo(player) > (along().isPresent() ? LAGS : LOST))) vanish();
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
            else if (npcs.talksWith(player, figure)) {
                // Nobody walks on while they talk with each other.
                way.stop();
                stand(player, false);
            } else switch (scene.move()) {
                case Scene.Move.Come come -> runTo(player, plans, now);
                case Scene.Move.Lead lead -> lead(player, lead, plans, now);
                case Scene.Move.Go go -> goTo(player, go, plans, now);
                case Scene.Move.Along along -> goAlong(player, along, plans, now);
            }
            if (figure == null) return false;
            if (now >= wokeAt) {
                wokeAt = Integer.MAX_VALUE;
                react(player, Companion.On.FELL, now);
            }
            if (plans) bring(player, now);
            talk(player, now);
            chat(player, plans, now);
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
            return along().isEmpty() && !scene.first().isEmpty() && lines == scene.first();
        }

        /** Whether they tell of somebody who is not there yet. */
        private boolean expects() {
            return !brought && scene.brings().flatMap(Scene.Brings::with).isPresent();
        }

        private void come(ServerPlayer player, Vec3 spot, int now) {
            figure = new Figure(player);
            Figures.dress(figure, Optional.of(companions.get(RpgIds.id(person)).flatMap(Companion::skin).orElse(person)), Optional.empty(), false);
            figure.setCustomNameVisible(true);
            figure.snapTo(spot.x, spot.y, spot.z, 0, 0);
            equip(player);
            tag();
            float facing = there && scene.move() instanceof Scene.Move.Go go ? yaw(player, go) : Figures.toward(figure, player.getX(), player.getZ());
            figure.setYRot(facing);
            figure.setYHeadRot(facing);
            figure.setYBodyRot(facing);
            player.level().addFreshEntity(figure);
            cameFrom = Optional.of(spot);
            brought = false;
            bringsLater(now);
            if (along().isPresent()) {
                // Nobody is pushed aside by them.
                Townsfolk.letPass(figure);
                say(List.of(), false, now);
            } else say(there ? List.of() : opening(), false, now);
            RpgEvents.post(new SceneBegun(player, id));
            if (!wakes) return;
            wakes = false;
            wokeAt = now + WAKES;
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
                    Optional<Vec3> from = called(player, person, LOST - 8);
                    if (from.isPresent()) yield from;
                    // They have had the time to get there.
                    Optional<Vec3> spot = spot(player, go.place(), go.at()).filter(at -> at.distanceTo(player.position()) < LOST - 8);
                    there = spot.isPresent();
                    yield spot;
                }
                case Scene.Move.Along along -> {
                    if (gone || staysOut(player, along) || along.joins().filter(when -> !when.test(player)).isPresent() && !Told.has(player, id + THERE)) yield Optional.empty();
                    yield called(player, person, LAGS).or(() -> Fades.dark(player) ? next(player) : Optional.empty()).or(() -> behind(player));
                }
            };
        }

        /** Beside the player, who does not see how they get there. */
        private Optional<Vec3> next(ServerPlayer player) {
            for (int turn : new int[] {35, -35, 70, -70, 110, -110, 180}) {
                Vec3 to = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + turn).scale(BESIDE));
                Optional<Vec3> at = Ground.at(player.level(), BlockPos.containing(to), player.getY()).filter(spot -> Math.abs(spot.y - player.getY()) < 2);
                if (at.isPresent()) return at;
            }
            return Optional.empty();
        }

        /** Behind the player, where they do not look, with a way to them. */
        private Optional<Vec3> behind(ServerPlayer player) {
            List<Vec3> spots = new ArrayList<>();
            for (int far = 13; far <= 19; far += 3) {
                for (int turn : new int[] {180, 155, -155, 130, -130, 105, -105}) {
                    Vec3 to = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + turn).scale(far));
                    Ground.at(player.level(), BlockPos.containing(to), player.getY()).filter(spot -> !Sights.notices(player, spot)).ifPresent(spots::add);
                }
            }
            looked++;
            for (int i = 0; i < Math.min(WAYS, spots.size()); i++) {
                Vec3 spot = spots.get(((looked - 1) * WAYS + i) % spots.size());
                if (Ground.way(player.level(), spot, player.position()).whole()) return Optional.of(spot);
            }
            return Optional.empty();
        }

        /** Whether the player is where they do not go along. */
        private boolean staysOut(ServerPlayer player, Scene.Move.Along along) {
            return along.stays().stream().anyMatch(stay -> places.anchor(player.level().getServer(), stay.place())
                    .filter(at -> Math.hypot(player.getX() - at.x(), player.getZ() - at.z()) < stay.blocks()).isPresent());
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
            // Nobody hides who is not followed.
            boolean hides = scene.brings().isPresent();
            if (!there && away < 4) {
                there = true;
                way.stop();
                say(scene.there(), false, now);
                if (hides && !expects()) hide(player);
            }
            if (plans && !there) plan(player.position());
            if (!hides && there && away < BESIDE) way.stop();
            if (plans && there && way.idle() && away > (hides ? 12 : FOLLOWS)) {
                if (hides) hide(player);
                else plan(player.position());
            }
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
            // Nobody can answer someone who runs on.
            if (asked.isPresent() && now < busy) {
                way.stop();
                stand(player, false);
                return;
            }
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

        // ---- someone who goes along (decision 0085)

        /** Remembers how the player moves and where they were safe. */
        private void follow(ServerPlayer player, int now) {
            Vec3 at = player.position();
            Vec3 step = at.subtract(was).multiply(1, 0, 1);
            was = at;
            if (step.length() < 2) pace = pace.scale(0.85).add(step.scale(0.15));
            if (now % 20 != 0 || player.level() != player.level().getServer().overworld() || !stands(player)) return;
            if (!steps.isEmpty() && steps.getLast().distanceTo(at) < 2 || !after(player, 24).isEmpty()) return;
            // Whoever was somewhere else altogether is not carried back there.
            if (!steps.isEmpty() && steps.getLast().distanceTo(at) > 24) steps.clear();
            steps.addLast(at);
            if (steps.size() > REMEMBERS) steps.removeFirst();
        }

        /** On firm ground, whatever the player's own game says. */
        private static boolean stands(ServerPlayer player) {
            return !player.isInWater() && !player.level().noCollision(player, player.getBoundingBox().move(0, -0.6, 0));
        }

        /** Where whoever has fallen here is out of danger: far enough back along the way they came. */
        private Optional<Vec3> safe(ServerPlayer player) {
            Vec3 best = null;
            for (Iterator<Vec3> back = steps.descendingIterator(); back.hasNext(); ) {
                best = back.next();
                if (best.distanceTo(player.position()) >= CARRIED) break;
            }
            return Optional.ofNullable(best).filter(spot -> spot.distanceTo(player.position()) >= CARRIED / 2);
        }

        /** All who are after the player or this one. */
        private List<Mob> after(ServerPlayer player, double near) {
            return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(near, 8, near), mob -> mob instanceof Enemy && mob.isAlive()
                    && (mob.getTarget() == player || figure != null && mob.getTarget() == figure));
        }

        private void goAlong(ServerPlayer player, Scene.Move.Along along, boolean plans, int now) {
            if (leaving && words.isEmpty() && now >= busy) {
                leaving = false;
                gone = true;
                Told.tell(player, id + GONE);
            }
            if (gone) {
                part(player, plans);
                return;
            }
            double away = figure.distanceTo(player);
            if (!there && away < FOLLOWS) {
                there = true;
                way.stop();
                meet(player, scene.there(), now);
            }
            if (plans) {
                List<Mob> all = after(player, HELPS + 6);
                foes = all.stream().filter(mob -> mob.getMaxHealth() < STRONG).toList();
                Optional<Mob> now2 = all.stream().filter(mob -> mob.getMaxHealth() >= STRONG).findFirst();
                if (strong.isEmpty() && now2.isPresent()) react(player, Companion.On.STRONG, now);
                strong = now2;
                fought(player, all.isEmpty(), now);
            }
            if (along.power() > 1 && now % 5 == 0) shine(player);
            boolean busy = fighter.filter(Fighter::fighting).isPresent();
            if (fighter.isPresent() && there && (busy || !foes.isEmpty())) {
                way.stop();
                fighter.get().tick(now, foes, List.of(), Optional.of(player));
                return;
            }
            if (strong.isPresent()) {
                keepClear(player, strong.get(), plans);
                return;
            }
            if (staysOut(player, along)) {
                way.stop();
                stand(player, false);
                if (there && plans) react(player, Companion.On.STAYS, now);
                return;
            }
            if (points.isPresent() && now < busyUntil() && away < STANDS) {
                way.stop();
                figure.setYRot(Mth.approachDegrees(figure.getYRot(), Figures.toward(figure, points.get().x, points.get().z), 20));
                figure.setYHeadRot(figure.getYRot());
                return;
            }
            keepUp(player, plans, away);
        }

        private int busyUntil() {
            return words.isEmpty() ? busy : Integer.MAX_VALUE;
        }

        /** Away from the player, until they are out of sight. */
        private void part(ServerPlayer player, boolean plans) {
            if (figure.distanceTo(player) > PARTED || figure.distanceTo(player) > BEHIND && !Sights.notices(player, figure.position())) {
                vanish();
                return;
            }
            if (plans && way.idle()) {
                Vec3 off = figure.position().subtract(player.position()).multiply(1, 0, 1);
                Vec3 out = off.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : off.normalize();
                for (int turn : new int[] {0, 40, -40, 80, -80}) {
                    Ground.at(player.level(), BlockPos.containing(figure.position().add(out.yRot(turn * Mth.DEG_TO_RAD).scale(14))), figure.getY()).ifPresent(this::plan);
                    if (!way.idle()) break;
                }
            }
            if (!way.walk(figure, RUN)) stand(player, false);
        }

        /** Whether a fight has begun or is over. */
        private void fought(ServerPlayer player, boolean calm, int now) {
            if (!calm) {
                if (foughtSince < 0) foughtSince = now;
                if (player.getHealth() < player.getMaxHealth() * NEARLY && react(player, Companion.On.HURT, now)) {
                    // One of them comes over.
                    foes.stream().filter(mob -> mob.getTarget() == player).findFirst().ifPresent(mob -> mob.setTarget(figure));
                }
                return;
            }
            if (foughtSince >= 0 && now - foughtSince > A_FIGHT && now >= busy) react(player, Companion.On.WON, now);
            foughtSince = -1;
        }

        /** The light of the violet stone on someone who has one. */
        private void shine(ServerPlayer player) {
            Vec3 hand = figure.position().add(Vec3.directionFromRotation(0, figure.getYRot() + 60).scale(0.45)).add(0, 0.8, 0);
            player.level().sendParticles(player, ParticleTypes.WITCH, false, false, hand.x, hand.y, hand.z, 2, 0.08, 0.15, 0.08, 0);
        }

        /** Out of the way of someone too strong, but there. */
        private void keepClear(ServerPlayer player, Mob from, boolean plans) {
            double near = figure.distanceTo(from);
            if (plans && way.idle()) {
                Vec3 off = figure.position().subtract(from.position()).multiply(1, 0, 1);
                Vec3 out = off.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : off.normalize();
                if (near < CLEAR) Ground.at(player.level(), BlockPos.containing(figure.position().add(out.scale(6))), figure.getY()).ifPresent(this::plan);
                else if (near > 2 * CLEAR) plan(from.position().add(out.scale(CLEAR + 3)));
            }
            if (way.walk(figure, near < CLEAR ? HURRY : RUN)) return;
            figure.setPose(Pose.STANDING);
            figure.setYRot(Mth.approachDegrees(figure.getYRot(), Figures.toward(figure, from.getX(), from.getZ()), 20));
            figure.setYHeadRot(figure.getYRot());
        }

        /** Beside the player and a little ahead, where they see them; and up to them once they stand. */
        private void keepUp(ServerPlayer player, boolean plans, double away) {
            double fast = pace.length();
            boolean moves = fast > 0.06;
            Vec3 on = moves ? pace.normalize() : Vec3.ZERO;
            Vec3 off = figure.position().subtract(player.position()).multiply(1, 0, 1);
            double ahead = off.dot(on);
            if (plans && (moves || away > FOLLOWS)) {
                // On the side on which they are already.
                double side = off.x * -on.z + off.z * on.x >= 0 ? ABREAST : -ABREAST;
                Vec3 to = player.position().add(on.scale(AHEAD + 8 * fast)).add(-on.z * side, 0, on.x * side);
                Optional<Vec3> beside = !moves ? Optional.empty() : Ground.at(player.level(), BlockPos.containing(to), player.getY()).filter(spot -> Math.abs(spot.y - player.getY()) < 4);
                way.stop();
                beside.ifPresent(this::plan);
                if (way.idle()) plan(player.position());
                boolean lost = way.idle() || away > 12 && away >= lastAway;
                stuck = lost ? stuck + 1 : 0;
                lastAway = away;
            }
            if (!moves && away <= BESIDE) way.stop();
            if (stuck > STUCK && !Sights.notices(player, figure.position())) {
                vanish();
                return;
            }
            // As fast as the player, and faster until they are beside them.
            double speed = moves ? Mth.clamp(fast + (ahead < 1 ? 0.1 : ahead < AHEAD ? 0.03 : -0.05), 0.08, SPRINT) : RUN;
            if (away > 12) speed = SPRINT;
            if (!way.walk(figure, speed) && !moves) stand(player, false);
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
            return Component.translatable(Saying.name(person));
        }

        /** Above their head stands who they are, and whether they wait for an answer. */
        private void tag() {
            if (figure != null) figure.setCustomName(asked.isEmpty() ? name() : Component.translatable("npc.rpgmod.asks", name()).withStyle(ChatFormatting.YELLOW));
        }

        private void talk(ServerPlayer player, int now) {
            if (over || figure == null || now < speakAt || figure.distanceTo(player) > HEARD) return;
            // Someone who goes along helps first and talks afterwards.
            if (along().isPresent() && !calm(player)) return;
            // Behind a window nobody would read it.
            if (RpgScreens.anyOpen(player)) {
                speakAt = now + GAP;
                return;
            }
            Component text = Component.translatable(lines.get(next));
            speakAt = busy = speech.show(player, figure, name(), text) + GAP;
            last = Optional.of(text);
            boolean arrived = !scene.there().isEmpty() && lines == scene.there() || along().isPresent() && lines == scene.first();
            if (waits && lines == scene.waiting() || arrived && expects() && cameFrom.isPresent()) figure.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            if (arrived && expects() && scene.brings().get().with().get() == next) bringAt = now + scene.brings().get().after();
            over = ++next >= lines.size();
            if (arrived && over) toldAt = now + TOLD;
        }

        private boolean calm(ServerPlayer player) {
            return foes.isEmpty() && strong.isEmpty() && !fighting(player);
        }

        /** Something in passing, when all is calm: what comes next of it, or the first thing that fits now. */
        private void chat(ServerPlayer player, boolean plans, int now) {
            boolean leads = scene.move() instanceof Scene.Move.Lead && !waits;
            if (scene.talks().isEmpty() || !over || now < speakAt || !there && !leads || figure.distanceTo(player) > PASSING) return;
            if (!calm(player)) return;
            if (RpgScreens.anyOpen(player)) {
                speakAt = now + GAP;
                return;
            }
            if (!words.isEmpty()) {
                Saying next = words.poll();
                Optional<Mannequin> speaker = next.by().isEmpty() ? Optional.of(figure) : npcs.beside(player, next.by().get());
                if (speaker.isPresent() && next.fits(player)) utter(player, speaker.get(), next);
                return;
            }
            if (!plans) return;
            for (int i = 0; i < scene.talks().size(); i++) {
                Scene.Moment moment = scene.talks().get(i);
                String what = id + "/" + i;
                if (now - busy < moment.after() * 20 || Told.has(player, what) || moment.when().filter(when -> !when.test(player)).isPresent()) continue;
                Told.tell(player, what);
                words.addAll(moment.says());
                leaving = moment.leaves();
                points = moment.toward().flatMap(toward -> toward.place().map(place -> spot(player, place, new Line.Spot(toward.x(), toward.z())))
                        .orElseGet(() -> trails.column(player.level().getServer(), toward.trail().orElseThrow(), toward.x(), toward.z()).map(Vec3::atBottomCenterOf)));
                points.ifPresent(spot -> figure.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true));
                return;
            }
        }

        private void utter(ServerPlayer player, Mannequin speaker, Saying saying) {
            Component text = Component.translatable(saying.text());
            Component name = saying.by().<Component>map(person -> Component.translatable(Saying.name(person))).orElse(name());
            boolean asks = !saying.answers().isEmpty();
            speakAt = busy = (asks ? speech.ask(player, speaker, name, text) : speech.show(player, speaker, name, text)) + GAP;
            last = Optional.of(text);
            if (!asks) return;
            asked = Optional.of(saying);
            tag();
        }

        /** The player has come up to them: for what the story has them say, for what they have asked, or only to talk. False if there is nothing. */
        private boolean talkWith(ServerPlayer player) {
            Npcs.Partner partner = partner(player, person).orElse(null);
            if (partner == null) return false;
            if (npcs.discuss(player, partner)) {
                words.clear();
                return true;
            }
            if (asked.filter(saying -> saying.fits(player)).isPresent()) {
                npcs.question(player, partner, asked.get(), () -> {
                    asked = Optional.empty();
                    tag();
                });
                return true;
            }
            // Someone who is about to say something, or in a hurry, says that again.
            return along().isPresent() && over && words.isEmpty() && npcs.talk(player, person);
        }

        /** They say a word for this, unless they have just done so. */
        private boolean react(ServerPlayer player, Companion.On on, int now) {
            if (figure == null || now < rests.getOrDefault(on, 0) || figure.distanceTo(player) > PASSING && on != Companion.On.STAYS || RpgScreens.anyOpen(player)) return false;
            Optional<Line> line = companions.get(RpgIds.id(person)).flatMap(companion -> speech.pick(player, person + "/" + on, companion.reacts(on)));
            if (line.isEmpty()) return false;
            rests.put(on, now + on.rests);
            Component text = line.get().to(player);
            speakAt = busy = speech.show(player, figure, name(), text) + GAP;
            last = Optional.of(text);
            return true;
        }
    }
}
