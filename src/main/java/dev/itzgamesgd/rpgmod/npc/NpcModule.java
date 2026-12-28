package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.EscortLookup;
import dev.itzgamesgd.rpgmod.core.FindLookup;
import dev.itzgamesgd.rpgmod.core.NpcLookup;
import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RaidLookup;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.StoryLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.event.LevelGained;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.VoiceLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.ui.HudType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

/** NPCs placed in villages and the hub, and their dialogues (decision 0026), the people without a name around them (0061) and those of the story (0057), and what the story does to the world (0081). */
public final class NpcModule implements RpgModule {
    private static volatile Npcs npcs;
    private static volatile Townsfolk townsfolk;
    private static volatile Scenes scenes;
    private static volatile Defences defences;
    private static volatile Escorts escorts;
    private static volatile Sights sights;
    private static volatile Speech speech;

    @Override
    public String id() {
        return "npc";
    }

    @Override
    public void initialize(RpgServices services) {
        PlaceLookup places = services.require(PlaceLookup.class);
        Solid.register();
        Speech words = new Speech();
        speech = words;
        Npcs people = new Npcs(places, words);
        Townsfolk others = new Townsfolk(places, people, words);
        npcs = people;
        townsfolk = others;
        Scenes story = new Scenes(places, services.require(TrailLookup.class), people, words, () -> services.find(StoryLookup.class), () -> services.find(RaidLookup.class),
                () -> services.find(CombatLookup.class));
        scenes = story;
        Defences nights = new Defences(places, people, others, words, () -> services.find(StoryLookup.class), () -> services.find(RaidLookup.class));
        defences = nights;
        DataFolder<Prop> props = DataFolders.register("props", (id, json) -> Prop.parse(json), (files, problem) ->
                files.forEach((file, prop) -> prop.check(text -> problem.accept(file + " " + text))));
        Escorts rides = new Escorts(places, services.require(TrailLookup.class), words, props, () -> services.find(StoryLookup.class), () -> services.find(RaidLookup.class));
        escorts = rides;
        Sights views = new Sights(places, services.require(TrailLookup.class), others, people, words, props);
        sights = views;
        people.ask(others);
        people.ask(story);
        people.ask(views);
        story.ask(views);
        story.ask(nights);
        rides.from(story::leaves);
        views.unless(story::has);
        services.register(NpcLookup.class, people);
        services.register(FindLookup.class, views);
        services.register(VoiceLookup.class, words);
        services.register(EscortLookup.class, rides);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            people.tick(server);
            others.tick(server);
            story.tick(server);
            nights.tick(server);
            rides.tick(server);
            views.tick(server);
            words.tick(server);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
            nights.forget(listener.getPlayer());
            rides.forget(listener.getPlayer());
            views.forget(listener.getPlayer().getUUID());
            words.forget(listener.getPlayer().getUUID());
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) story.fell(player);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((before, player, alive) -> {
            story.respawned(player);
            nights.respawned(player);
            rides.respawned(player);
        });
        RpgEvents.listen(LevelGained.class, gained -> story.happened(gained.player(), Companion.On.LEVEL));
        RpgEvents.listen(MobKilled.class, killed -> story.beaten(killed.player(), killed.mob()));
        ServerLifecycleEvents.SERVER_STARTED.register(Townsfolk::begin);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            others.clear();
            story.clear();
            nights.clear();
            rides.clear();
            views.clear();
            words.clear();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> people.register(dispatcher));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            // Tags are not sent to clients, so only the server can tell who this is.
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer server)) return InteractionResult.PASS;
            boolean answered = Npcs.idOf(entity).filter(id -> people.talk(server, id)).isPresent() || others.touched(server, entity) || story.touched(server, entity)
                    || nights.touched(server, entity) || rides.touched(server, entity) || views.touched(server, entity);
            return answered ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
    }

    /** The installed npcs, for tests. */
    public static Npcs npcs() {
        return npcs;
    }

    /** What the story has people say, for the client, to say how it is drawn. */
    public static HudType<DialogueView> speech() {
        return speech.hud();
    }

    public static VoiceLookup voices() {
        return speech;
    }

    /** The people of the story, for tests. */
    public static Scenes scenes() {
        return scenes;
    }

    /** The nights in which a place is fought for, for tests. */
    public static Defences defences() {
        return defences;
    }

    /** The carts on their way, for tests. */
    public static Escorts escorts() {
        return escorts;
    }

    /** What the story has done to the world, for tests. */
    public static Sights sights() {
        return sights;
    }

    /** The people without a name, for tests. */
    public static Townsfolk townsfolk() {
        return townsfolk;
    }
}
