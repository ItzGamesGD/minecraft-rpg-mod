package dev.itzgamesgd.rpgmod.client;

import dev.itzgamesgd.rpgmod.RpgMod;
import dev.itzgamesgd.rpgmod.client.combat.ClassScreen;
import dev.itzgamesgd.rpgmod.client.combat.MoveKeys;
import dev.itzgamesgd.rpgmod.client.combat.boss.BossRenderer;
import dev.itzgamesgd.rpgmod.client.combat.boss.LeaderRenderer;
import dev.itzgamesgd.rpgmod.client.combat.mob.BanditRenderer;
import dev.itzgamesgd.rpgmod.client.combat.mob.GoblinRenderer;
import dev.itzgamesgd.rpgmod.client.combat.skill.SkillHud;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusHud;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.client.gear.ExchangeScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneScreen;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.client.quest.ObjectiveHud;
import dev.itzgamesgd.rpgmod.client.quest.QuestTracker;
import dev.itzgamesgd.rpgmod.client.quest.RequestScreen;
import dev.itzgamesgd.rpgmod.client.quest.TrackerArrow;
import dev.itzgamesgd.rpgmod.client.ui.ClientHuds;
import dev.itzgamesgd.rpgmod.client.ui.ClientScreens;
import dev.itzgamesgd.rpgmod.client.ui.FadeHud;
import dev.itzgamesgd.rpgmod.client.waypoint.WaypointScreen;
import dev.itzgamesgd.rpgmod.client.zone.BarrierWalls;
import dev.itzgamesgd.rpgmod.client.zone.DungeonScreen;
import dev.itzgamesgd.rpgmod.client.zone.TrainingScreen;
import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.classes.ClassView;
import dev.itzgamesgd.rpgmod.combat.dummy.Dummies;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.combat.status.StatusView;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.exchange.ExchangeView;
import dev.itzgamesgd.rpgmod.gear.rune.RunesView;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import dev.itzgamesgd.rpgmod.npc.DialogueView;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.quest.RequestsView;
import dev.itzgamesgd.rpgmod.waypoint.WaypointModule;
import dev.itzgamesgd.rpgmod.waypoint.WaypointsView;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonView;
import dev.itzgamesgd.rpgmod.zone.training.TrainingView;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.renderer.entity.NoopRenderer;

public final class RpgModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientScreens.install();
        ScreenType<SmithingView> smithing = GearModule.smithingWindow().type();
        ClientScreens.register(smithing, view -> new SmithingScreen(smithing, view));
        ScreenType<ExchangeView> exchange = GearModule.exchange().type();
        ClientScreens.register(exchange, view -> new ExchangeScreen(exchange, view));
        ScreenType<WaypointsView> waypoints = WaypointModule.waypoints().screen();
        ClientScreens.register(waypoints, view -> new WaypointScreen(waypoints, view));
        ScreenType<RunesView> runes = GearModule.runes().window().type();
        ClientScreens.register(runes, view -> new RuneScreen(runes, view));
        ScreenType<DungeonView> dungeons = ZoneModule.dungeons().window();
        ClientScreens.register(dungeons, view -> new DungeonScreen(dungeons, view));
        ScreenType<TrainingView> trainings = ZoneModule.trainings().window();
        ClientScreens.register(trainings, view -> new TrainingScreen(trainings, view));
        ScreenType<RequestsView> requests = QuestModule.quests().requests().window();
        ClientScreens.register(requests, view -> new RequestScreen(requests, view));
        ScreenType<ClassView> classes = ClassSelection.current().screen();
        ClientScreens.register(classes, view -> new ClassScreen(classes, view));
        ScreenType<DialogueView> dialogue = NpcModule.npcs().screen();
        ClientScreens.register(dialogue, view -> new DialogueScreen(dialogue, view));
        for (Goblin.Kind kind : Goblin.Kind.values()) {
            if (kind.goblin()) EntityRendererRegistry.register(Goblins.type(kind), context -> new GoblinRenderer(context, kind));
            else EntityRendererRegistry.register(Goblins.type(kind), BanditRenderer::new);
        }
        EntityRendererRegistry.register(Bosses.type(Bosses.Kind.BANDIT_CHIEF), context -> new BossRenderer(context, "bandit_chief", 1.3F));
        EntityRendererRegistry.register(Bosses.type(Bosses.Kind.GOBLIN_LEADER), LeaderRenderer::new);
        EntityRendererRegistry.register(Bosses.type(Bosses.Kind.SPARRING_KNIGHT), context -> new BossRenderer(context, "npc/knight", 1.05F));
        // The town's own blocks are what one sees of it.
        EntityRendererRegistry.register(Dummies.type(), NoopRenderer::new);
        ClientHuds.install();
        ScreenType<StatusView> status = Status.current().screen();
        ClientScreens.register(status, view -> new StatusScreen(status, view));
        ClientHuds.register(Status.current().hud(), StatusHud.INSTANCE::show);
        StatusHud.install();
        ClientHuds.register(Skills.current().hud(), SkillHud.INSTANCE::show);
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Skills.current().hud().id(), SkillHud.INSTANCE);
        BarrierWalls.install();
        ClientHuds.register(QuestModule.quests().hud(), ObjectiveHud.INSTANCE::show);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, QuestModule.quests().hud().id(), ObjectiveHud.INSTANCE);
        PictureInPictureRendererRegistry.register(renderer -> new TrackerArrow());
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, QuestTracker.ID, QuestTracker.INSTANCE);
        ClientHuds.register(Fades.HUD, FadeHud.INSTANCE::show);
        HudElementRegistry.addLast(Fades.HUD.id(), FadeHud.INSTANCE);
        MoveKeys.install();
        RpgMod.LOGGER.info("rpgmod client initialization complete.");
    }
}
