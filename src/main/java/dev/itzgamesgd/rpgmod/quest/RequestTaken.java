package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code {"type": "rpgmod:request_taken"}}: whether the player is at a guild request or has been paid for one. With
 * {@code "done": true}, whether they have done what one asks for and only have to report it.
 */
record RequestTaken(boolean done) implements Condition {
    static RequestTaken parse(Fields fields) {
        return new RequestTaken(fields.has("done") && fields.truth("done"));
    }

    @Override
    public boolean test(ServerPlayer player) {
        return done ? QuestModule.quests().requests().ready(player) : Requests.any(player);
    }

    @Override
    public void fulfil(ServerPlayer player) {
        Requests requests = QuestModule.quests().requests();
        requests.take(player, requests.offers(player).getFirst());
    }
}
