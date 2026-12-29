package dev.itzgamesgd.rpgmod.npc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.NpcLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.event.TalkedTo;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.core.interact.Saying;
import dev.itzgamesgd.rpgmod.core.interact.Talks;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The people of the world (decision 0026): a still, unhurtable figure with a name and a dialogue. It carries its id as
 * an entity tag, which is saved with it, so there is exactly one at its place however often the server restarts.
 */
public final class Npcs implements NpcLookup {
    /** How close, in blocks, a player has to be to talk and to keep using what was opened. */
    public static final double REACH = 8.0;
    private static final String TAG = "rpgmod.npc.";
    private static final int CHECK_EVERY_TICKS = 40;
    private static final int LOOK_EVERY_TICKS = 3;
    /** Someone who is only there for whoever knows them is there while such a player is this near. */
    private static final double KNOWN = 96;
    /** And this near someone would see them go. */
    private static final double SEEN = 32;
    /** How close someone has to come to be looked at. */
    private static final double LOOK = 6.0;
    /** The dialogue window's one action. Its argument is the number of the answer. */
    public static final String ASK = "ask";

    private final PlaceLookup places;
    private final Speech speech;
    private final DataFolder<NpcDefinition> npcs = DataFolders.register("npcs", (id, json) -> NpcDefinition.parse(json), (files, problem) ->
            files.forEach((file, npc) -> {
                if (!DataFolders.has("dialogues", npc.dialogue())) problem.accept(file + " says unknown dialogue " + npc.dialogue());
                npc.says().forEach(line -> line.check(text -> problem.accept(file + " " + text)));
                npc.when().ifPresent(when -> when.check(text -> problem.accept(file + " " + text)));
            }));
    private final DataFolder<Dialogue> dialogues = DataFolders.register("dialogues", (id, json) -> Dialogue.parse(json), (files, problem) ->
            files.forEach((file, dialogue) -> dialogue.check(text -> problem.accept(file + " " + text))));

    private final ScreenType<DialogueView> screen = RpgScreens.register(RpgIds.id("dialogue"), DialogueView.CODEC, this::pressed);
    /** Whom each player last talked to, and what they could pick, from the top. */
    private final Map<UUID, Talk> talking = new HashMap<>();
    private final List<Others> others = new ArrayList<>();

    private record Talk(Partner partner, List<Talks.Offer> offers, List<Dialogue.Option> options) {
    }

    /**
     * Whom a player talks with.
     *
     * @param id       what a quest calls them
     * @param dialogue what they say when there is nothing else, and what can be asked
     */
    record Partner(String id, Mannequin figure, Component name, Dialogue dialogue) {
    }

    /** People one can talk with who are no npcs: they go about, or have no name (decision 0085). */
    interface Others {
        boolean knows(String id);

        /** Someone of that id, if this player could go and talk with them now. */
        Optional<Partner> partner(ServerPlayer player, String id);

        /** Where this player finds them. */
        Optional<BlockPos> column(ServerPlayer player, String id);

        /** Where this player sees whom that scene is about. */
        default Optional<BlockPos> teller(ServerPlayer player, String scene) {
            return Optional.empty();
        }

        /** Someone of that name who is around, to put in a word. */
        default Optional<Mannequin> beside(ServerPlayer player, String person) {
            return Optional.empty();
        }
    }

    Npcs(PlaceLookup places, Speech speech) {
        this.places = places;
        this.speech = speech;
        speech.answersIn((player, view) -> {
            // Someone without answers: nothing can be asked in this window.
            talking.remove(player.getUUID());
            RpgScreens.open(player, screen, view);
        });
    }

    /** Asks these too when someone is talked with who is no npc. */
    void ask(Others more) {
        others.add(more);
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<DialogueView> screen() {
        return screen;
    }

    /** The npc an entity is, if it is one. */
    public static Optional<String> idOf(Entity entity) {
        return entity.entityTags().stream().filter(t -> t.startsWith(TAG)).map(t -> t.substring(TAG.length())).findFirst();
    }

    @Override
    public Optional<BlockPos> column(MinecraftServer server, String npcId) {
        return npcs.get(RpgIds.id(npcId)).flatMap(npc -> places.anchor(server, npc.place()).map(anchor -> anchor.column(npc.dx(), npc.dz())));
    }

    @Override
    public Optional<BlockPos> column(ServerPlayer player, String npcId) {
        return column(player.level().getServer(), npcId).or(() -> others.stream().flatMap(more -> more.column(player, npcId).stream()).findFirst());
    }

    @Override
    public Optional<BlockPos> teller(ServerPlayer player, String scene) {
        return others.stream().flatMap(more -> more.teller(player, scene).stream()).findFirst();
    }

    @Override
    public boolean knows(String npcId) {
        return npcs.get(RpgIds.id(npcId)).isPresent() || others.stream().anyMatch(more -> more.knows(npcId));
    }

    @Override
    public Optional<BlockPos> indoors(ServerLevel level, String npcId) {
        return npcs.get(RpgIds.id(npcId)).flatMap(npc -> npc.floor().flatMap(floor -> places.anchor(level.getServer(), npc.place()).map(anchor -> floor.at(level, anchor, anchor.column(npc.dx(), npc.dz())))));
    }

    /** Where its feet are. */
    private static BlockPos at(ServerLevel level, NpcDefinition npc, PlaceLookup.Anchor anchor) {
        BlockPos column = anchor.column(npc.dx(), npc.dz());
        return npc.floor().map(floor -> floor.at(level, anchor, column)).orElseGet(() -> column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ())));
    }

    /** The one that stands at its place, if it is there now. */
    Optional<Mannequin> figure(ServerLevel level, String id) {
        return npcs.get(RpgIds.id(id)).flatMap(npc -> places.anchor(level.getServer(), npc.place()).map(anchor -> at(level, npc, anchor))).flatMap(at -> level.getEntitiesOfClass(Mannequin.class,
                new AABB(at).inflate(4, 16, 4),
                m -> idOf(m).filter(id::equals).isPresent()).stream().findFirst());
    }

    /** Makes sure the npc stands at its place, if that part of the world is loaded. */
    void tick(MinecraftServer server) {
        if (server.getTickCount() % LOOK_EVERY_TICKS == 0) look(server);
        if (server.getTickCount() % CHECK_EVERY_TICKS != 0) return;
        ServerLevel level = server.overworld();
        npcs.all().forEach((file, npc) -> places.anchor(server, npc.place()).ifPresent(anchor -> {
            BlockPos column = anchor.column(npc.dx(), npc.dz());
            if (!level.areEntitiesLoaded(ChunkPos.pack(column)) || !level.isPositionEntityTicking(column)) return;
            BlockPos at = at(level, npc, anchor);
            boolean known = npc.when().isEmpty() || level.players().stream().anyMatch(player -> player.distanceToSqr(Vec3.atCenterOf(at)) < KNOWN * KNOWN && npc.when().get().test(player));
            if (known) ensure(level, file.getPath(), at, anchor.yaw(npc.yaw()));
            // Whoever is to be elsewhere does not vanish before anyone's eyes.
            else if (level.players().stream().noneMatch(player -> player.distanceToSqr(Vec3.atCenterOf(at)) < SEEN * SEEN)) figure(level, file.getPath()).ifPresent(Entity::discard);
        }));
    }

    /** Exactly one of this npc around the column: spawns it if it is missing and removes any extra. */
    public void ensure(ServerLevel level, String id, BlockPos at, float yaw) {
        List<Mannequin> found = level.getEntitiesOfClass(Mannequin.class,
                new AABB(at).inflate(4, 16, 4), m -> idOf(m).filter(id::equals).isPresent());
        if (found.isEmpty()) spawn(level, id, at, yaw);
        else found.stream().skip(1).forEach(Entity::discard);
    }

    /** Puts a new one there, facing that way. Empty if there is no npc of that id. */
    public Optional<Mannequin> spawn(ServerLevel level, String id, BlockPos at, float yaw) {
        NpcDefinition npc = npcs.get(RpgIds.id(id)).orElse(null);
        if (npc == null) return Optional.empty();
        Mannequin figure = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
        Figures.dress(figure, npc.skin(), npc.hand(), false);
        figure.setCustomName(Component.translatable(npc.name()));
        figure.setCustomNameVisible(true);
        figure.addTag(TAG + id);
        figure.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0.0F);
        figure.setYHeadRot(yaw);
        figure.setYBodyRot(yaw);
        level.addFreshEntity(figure);
        return Optional.of(figure);
    }

    /** Shows what the npc says. False if they are not there, or have no readable dialogue. */
    @Override
    public boolean talk(ServerPlayer player, String id) {
        Partner partner = partner(player, id).orElse(null);
        if (partner == null) return false;
        if (discuss(player, partner)) return true;
        List<Line> greetings = partner.dialogue().greetings(player);
        if (greetings.isEmpty()) return false;
        Component greeting = npcs.get(RpgIds.id(id)).flatMap(npc -> speech.tell(player, npc.says())).orElseGet(() ->
                greetings.get(player.getRandom().nextInt(greetings.size())).to(player));
        RpgEvents.post(new TalkedTo(player, id));
        show(player, partner, partner.figure(), partner.name(), greeting, Talks.offers(player, id), partner.dialogue().options(player));
        return true;
    }

    /** Has them say what this player is to hear from them now, because of where they are in the game. False if that is nothing. */
    boolean discuss(ServerPlayer player, Partner partner) {
        List<Saying> opening = Talks.opening(player, partner.id());
        if (opening.isEmpty()) return false;
        // What is said was asked for before the event, which may move the player on to where they have nothing to say.
        open(player, partner, opening, false, who -> RpgEvents.post(new TalkedTo(who, partner.id())));
        return true;
    }

    /** Has them ask once more what they have asked in passing, to be answered now. */
    void question(ServerPlayer player, Partner partner, Saying asked, Runnable answered) {
        open(player, partner, List.of(asked), false, who -> answered.run());
    }

    /**
     * Says these one after the other, and the player answers where there is something to answer. Whoever leaves before the
     * last one hears it all again.
     *
     * @param told whether something was said before
     * @param ends what happens as the last one is said
     */
    void open(ServerPlayer player, Partner partner, List<Saying> sayings, boolean told, Consumer<ServerPlayer> ends) {
        int next = 0;
        // Each is asked about only when it is its turn: an answer may have changed what is so.
        while (next < sayings.size() && !isSaid(player, sayings.get(next))) next++;
        if (next == sayings.size()) {
            ends.accept(player);
            RpgScreens.close(player, screen);
            return;
        }
        Saying now = sayings.get(next);
        List<Saying> rest = sayings.subList(next + 1, sayings.size());
        Mannequin speaker = now.by().flatMap(person -> beside(player, person)).orElse(partner.figure());
        Component name = now.by().<Component>map(person -> Component.translatable(Saying.name(person))).orElse(partner.name());
        List<Talks.Offer> answers = new ArrayList<>();
        for (Saying.Answer answer : now.answers()) answers.add(new Talks.Offer(Component.translatable(answer.label()), who -> {
            Rules.apply(answer.effects(), who).ifPresent(gained -> Notices.card(who, Notice.Look.DONE, Component.translatable("message.rpgmod.quest.gained"), gained));
            open(who, partner, Stream.concat(answer.says().stream(), rest.stream()).toList(), true, ends);
            return Optional.empty();
        }));
        if (answers.isEmpty() && rest.stream().anyMatch(more -> isSaid(player, more))) answers.add(new Talks.Offer(Component.translatable("dialogue.rpgmod.next"), who -> {
            open(who, partner, rest, true, ends);
            return Optional.empty();
        }));
        if (!answers.isEmpty()) {
            show(player, partner, speaker, name, Component.translatable(now.text()), answers, List.of());
            return;
        }
        ends.accept(player);
        // Small talk does not fit after something longer.
        show(player, partner, speaker, name, Component.translatable(now.text()), Talks.offers(player, partner.id()),
                partner.dialogue().options(player).stream().filter(option -> !told || option.action().isPresent()).toList());
    }

    private boolean isSaid(ServerPlayer player, Saying saying) {
        return saying.fits(player) && (saying.by().isEmpty() || beside(player, saying.by().get()).isPresent());
    }

    /** Someone else who stands around while two talk. */
    Optional<Mannequin> beside(ServerPlayer player, String person) {
        return nearby(player, person).or(() -> others.stream().flatMap(more -> more.beside(player, person).stream()).filter(figure -> near(player, figure)).findFirst());
    }

    /** Whether that is someone this player is talking with right now. */
    boolean talksWith(ServerPlayer player, Entity figure) {
        Talk talk = talking.get(player.getUUID());
        return talk != null && talk.partner().figure() == figure && RpgScreens.anyOpen(player);
    }

    private Optional<Partner> partner(ServerPlayer player, String id) {
        Dialogue dialogue = npcs.get(RpgIds.id(id)).flatMap(npc -> dialogues.get(npc.dialogue())).orElse(null);
        if (dialogue == null) return others.stream().flatMap(more -> more.partner(player, id).stream()).filter(partner -> near(player, partner.figure())).findFirst();
        return nearby(player, id).map(figure -> new Partner(id, figure, npcs.get(RpgIds.id(id)).<Component>map(npc -> Component.translatable(npc.name())).orElse(Component.empty()), dialogue));
    }

    /** What there is to talk about with someone who is no npc. */
    Optional<Dialogue> dialogue(Identifier id) {
        return dialogues.get(id);
    }

    private void show(ServerPlayer player, Partner partner, Component text) {
        show(player, partner, partner.figure(), partner.name(), text, Talks.offers(player, partner.id()), partner.dialogue().options(player));
    }

    private void show(ServerPlayer player, Partner partner, Mannequin speaker, Component name, Component text, List<Talks.Offer> offers, List<Dialogue.Option> options) {
        talking.put(player.getUUID(), new Talk(partner, offers, options));
        speech.quiet(player);
        List<Component> answers = new ArrayList<>();
        offers.forEach(offer -> answers.add(offer.label()));
        options.forEach(option -> answers.add(Component.translatable(option.label())));
        RpgScreens.open(player, screen, new DialogueView(speaker.getId(), name, text, List.copyOf(answers)));
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        if (!action.equals(ASK)) return;
        try {
            answer(player, Integer.parseInt(argument));
        } catch (NumberFormatException e) {
            // Not something the window sends.
        }
    }

    /** Picks an answer of the open window, counted from its top. */
    public void answer(ServerPlayer player, int number) {
        Talk talk = talking.get(player.getUUID());
        if (talk == null || number < 0) return;
        if (number >= talk.offers.size()) {
            int option = number - talk.offers.size();
            if (option < talk.options.size()) ask(player, talk.partner.id(), talk.options.get(option));
            return;
        }
        Partner partner = reach(player, talk.partner.id());
        if (partner != null) talk.offers.get(number).take().apply(player).ifPresent(text -> show(player, partner, text));
    }

    /** Runs what was picked, if the player is really next to that npc, and shows the answer if there is one. */
    public void ask(ServerPlayer player, String id, int option) {
        List<Dialogue.Option> options = partner(player, id).map(partner -> partner.dialogue().options()).orElse(List.of());
        if (option >= 0 && option < options.size()) ask(player, id, options.get(option));
        else reach(player, id);
    }

    private void ask(ServerPlayer player, String id, Dialogue.Option picked) {
        Partner partner = reach(player, id);
        if (partner == null) return;
        Mannequin figure = partner.figure();
        Optional<Component> answer = picked.say().<Component>map(Component::translatable).or(() -> picked.action().flatMap(action ->
                Interactions.run(action, player, () -> !figure.isRemoved() && figure.level() == player.level() && figure.distanceTo(player) <= REACH)));
        answer.ifPresent(text -> show(player, partner, text));
    }

    /** Whom the player talks with, if they are still next to them. If not, the talk is over. */
    private Partner reach(ServerPlayer player, String id) {
        Partner partner = partner(player, id).orElse(null);
        if (partner == null) {
            RpgScreens.close(player, screen);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.npc.too_far"));
        }
        return partner;
    }

    /** Figures turn their heads to whoever stands in front of them. */
    private void look(MinecraftServer server) {
        Set<Mannequin> done = new HashSet<>();
        for (ServerPlayer near : server.getPlayerList().getPlayers()) {
            for (Mannequin figure : near.level().getEntitiesOfClass(Mannequin.class, near.getBoundingBox().inflate(LOOK + 3), m -> idOf(m).isPresent())) {
                if (!done.add(figure)) continue;
                Figures.look(figure, figure.yBodyRot, near.level().getNearestPlayer(figure, LOOK));
            }
        }
    }

    private static Optional<Mannequin> nearby(ServerPlayer player, String id) {
        return player.level().getEntitiesOfClass(Mannequin.class, player.getBoundingBox().inflate(REACH),
                m -> m.distanceTo(player) <= REACH && idOf(m).filter(id::equals).isPresent()).stream().findFirst();
    }

    private static boolean near(ServerPlayer player, Mannequin figure) {
        return !figure.isRemoved() && figure.level() == player.level() && figure.distanceTo(player) <= REACH;
    }

    /** {@code /rpgmod npc summon <id>} (operators) puts one where the command runs, for worlds without its place. */
    void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        Predicate<CommandSourceStack> operator = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("npc")
                .then(Commands.literal("summon").requires(operator).then(Commands.argument("id", StringArgumentType.word())
                        .executes(this::summonCommand)))));
    }

    private int summonCommand(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(c, "id");
        // The command's own position and facing, so that "execute positioned ... rotated ..." works.
        boolean spawned = spawn(player.level(), id, BlockPos.containing(c.getSource().getPosition()),
                c.getSource().getRotation().y).isPresent();
        if (!spawned) c.getSource().sendFailure(Component.translatable("message.rpgmod.npc.unknown", id));
        return spawned ? 1 : 0;
    }
}
