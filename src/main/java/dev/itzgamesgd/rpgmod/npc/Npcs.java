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
import dev.itzgamesgd.rpgmod.core.interact.Talks;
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
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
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
            files.forEach((file, dialogue) -> dialogue.options().forEach(option ->
                option.action().filter(action -> !Interactions.exists(action))
                        .ifPresent(action -> problem.accept(file + " offers unknown action " + action)))));

    private final ScreenType<DialogueView> screen = RpgScreens.register(RpgIds.id("dialogue"), DialogueView.CODEC, this::pressed);
    /** Whom each player last talked to, and what they could pick, from the top. */
    private final Map<UUID, Talk> talking = new HashMap<>();

    private record Talk(String npc, List<Talks.Offer> offers, List<Dialogue.Option> options) {
    }

    Npcs(PlaceLookup places, Speech speech) {
        this.places = places;
        this.speech = speech;
        speech.listenTo(this::voices);
        speech.answersIn((player, view) -> {
            // Someone without answers: nothing can be asked in this window.
            talking.remove(player.getUUID());
            RpgScreens.open(player, screen, view);
        });
    }

    /** Those around the player who also say something in passing. */
    private Stream<Speech.Voice> voices(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Mannequin.class, player.getBoundingBox().inflate(Speech.HEAR), m -> idOf(m).isPresent()).stream()
                .flatMap(m -> idOf(m).flatMap(id -> npcs.get(RpgIds.id(id)).map(npc -> new Speech.Voice(id, m, Component.translatable(npc.name()), npc.says(), line -> { }))).stream());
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

    /** The one that stands at its place, if it is there now. */
    Optional<Mannequin> figure(ServerLevel level, String id) {
        return column(level.getServer(), id).flatMap(column -> level.getEntitiesOfClass(Mannequin.class,
                new AABB(column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()))).inflate(4, 16, 4),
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
            BlockPos at = column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()));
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

    /** Shows what the npc says. False if it has no readable dialogue. */
    @Override
    public boolean talk(ServerPlayer player, String id) {
        Dialogue dialogue = dialogueOf(id);
        Mannequin figure = dialogue == null ? null : nearby(player, id).orElse(null);
        if (figure == null) return false;
        List<String> greetings = dialogue.text();
        List<Component> opening = Talks.opening(player, id);
        if (opening.isEmpty()) {
            opening = List.of(npcs.get(RpgIds.id(id)).flatMap(npc -> speech.tell(player, npc.says())).orElseGet(() ->
                    Component.translatable(greetings.get(player.getRandom().nextInt(greetings.size())))));
        }
        open(player, id, figure, dialogue, opening, false);
        return true;
    }

    /** Says these one after the other. They have talked once the last one is said; whoever leaves before that hears it all again. */
    private void open(ServerPlayer player, String id, Mannequin figure, Dialogue dialogue, List<Component> lines, boolean told) {
        if (lines.size() > 1) {
            show(player, id, figure, lines.getFirst(), List.of(new Talks.Offer(Component.translatable("dialogue.rpgmod.next"), who -> {
                open(who, id, figure, dialogue, lines.subList(1, lines.size()), true);
                return Optional.empty();
            })), List.of());
            return;
        }
        // What is said was asked for before the event, which may move the player on to where this npc has nothing to say.
        RpgEvents.post(new TalkedTo(player, id));
        // Small talk does not fit after something longer.
        show(player, id, figure, lines.getFirst(), Talks.offers(player, id), dialogue.options().stream().filter(option -> !told || option.action().isPresent()).toList());
    }

    private Dialogue dialogueOf(String id) {
        return npcs.get(RpgIds.id(id)).flatMap(npc -> dialogues.get(npc.dialogue())).orElse(null);
    }

    private void show(ServerPlayer player, String id, Mannequin figure, Dialogue dialogue, Component text) {
        show(player, id, figure, text, Talks.offers(player, id), dialogue.options());
    }

    private void show(ServerPlayer player, String id, Mannequin figure, Component text, List<Talks.Offer> offers, List<Dialogue.Option> options) {
        talking.put(player.getUUID(), new Talk(id, offers, options));
        speech.hush(player);
        List<Component> answers = new ArrayList<>();
        offers.forEach(offer -> answers.add(offer.label()));
        options.forEach(option -> answers.add(Component.translatable(option.label())));
        RpgScreens.open(player, screen, new DialogueView(figure.getId(), npcs.get(RpgIds.id(id)).<Component>map(n -> Component.translatable(n.name()))
                .orElse(Component.empty()), text, List.copyOf(answers)));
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
            if (option < talk.options.size()) ask(player, talk.npc, dialogueOf(talk.npc), talk.options.get(option));
            return;
        }
        Dialogue dialogue = dialogueOf(talk.npc);
        Mannequin figure = dialogue == null ? null : reach(player, talk.npc);
        if (figure == null) return;
        talk.offers.get(number).take().apply(player).ifPresent(text -> show(player, talk.npc, figure, dialogue, text));
    }

    /** Runs what was picked, if the player is really next to that npc, and shows the answer if there is one. */
    public void ask(ServerPlayer player, String id, int option) {
        Dialogue dialogue = dialogueOf(id);
        if (dialogue != null && option >= 0 && option < dialogue.options().size()) ask(player, id, dialogue, dialogue.options().get(option));
    }

    private void ask(ServerPlayer player, String id, Dialogue dialogue, Dialogue.Option picked) {
        Mannequin figure = dialogue == null ? null : reach(player, id);
        if (figure == null) return;
        Optional<Component> answer = picked.say().<Component>map(Component::translatable).or(() -> picked.action().flatMap(action ->
                Interactions.run(action, player, () -> !figure.isRemoved() && figure.level() == player.level() && figure.distanceTo(player) <= REACH)));
        answer.ifPresent(text -> show(player, id, figure, dialogue, text));
    }

    /** The npc next to the player. If there is none any more, the talk is over. */
    private Mannequin reach(ServerPlayer player, String id) {
        Mannequin figure = nearby(player, id).orElse(null);
        if (figure == null) {
            RpgScreens.close(player, screen);
            player.sendOverlayMessage(Component.translatable("message.rpgmod.npc.too_far"));
        }
        return figure;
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
