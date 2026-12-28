package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.DungeonLookup;
import dev.itzgamesgd.rpgmod.core.EscortLookup;
import dev.itzgamesgd.rpgmod.core.FindLookup;
import dev.itzgamesgd.rpgmod.core.HuntLookup;
import dev.itzgamesgd.rpgmod.core.NpcLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.StartLookup;
import dev.itzgamesgd.rpgmod.core.StoryLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.rule.Rules;

/** Quests: main path, discovery and guild daily quests. For now only the main path, one quest at a time (decision 0036). */
public final class QuestModule implements RpgModule {
    private static volatile Quests quests;

    @Override
    public String id() {
        return "quest";
    }

    @Override
    public void initialize(RpgServices services) {
        PlaceLookup places = services.require(PlaceLookup.class);
        Rules.effect("rpgmod:travel", fields -> Trip.parse(places, fields));
        quests = new Quests(places, services.require(TrailLookup.class), services.require(NpcLookup.class), services.require(FindLookup.class), services.require(DungeonLookup.class),
                services.require(EscortLookup.class), () -> services.find(HuntLookup.class), () -> services.find(CombatLookup.class), () -> services.find(StartLookup.class));
        quests.install();
        services.register(StoryLookup.class, quests);
        Rules.condition("rpgmod:quest_finished", fields -> new QuestFinished(fields.text("quest")));
        Rules.condition("rpgmod:story", InStory::parse);
        Rules.condition("rpgmod:requests_done", fields -> new RequestsDone(fields.whole("count", 1, 1000)));
        Rules.condition("rpgmod:request_taken", RequestTaken::parse);
        Rules.condition("rpgmod:request_at", AtRequest::parse);
        Rules.condition("rpgmod:favor_open", fields -> new FavorOpen(fields.text("request")));
        Rules.condition("rpgmod:favor_done", fields -> new FavorDone(fields.text("request")));
    }

    /** The installed quests, for the client and tests. */
    public static Quests quests() {
        return quests;
    }
}
