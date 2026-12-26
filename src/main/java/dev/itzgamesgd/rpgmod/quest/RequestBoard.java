package dev.itzgamesgd.rpgmod.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.List;

/**
 * What the guild offers one player and how far they are, kept in their profile. All by request id, without the namespace.
 *
 * @param offers what is on the board, the taken one included
 * @param taken  the one they are at, or empty
 * @param count  how many of what it asks for
 * @param last   the one they did last, which does not come up again right away
 * @param done   how many they have done in all
 */
record RequestBoard(List<String> offers, String taken, int count, String last, int done) {
    static final RequestBoard NEW = new RequestBoard(List.of(), "", 0, "", 0);

    private static final Codec<RequestBoard> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("offers", List.of()).forGetter(RequestBoard::offers),
            Codec.STRING.optionalFieldOf("taken", "").forGetter(RequestBoard::taken),
            Codec.INT.optionalFieldOf("count", 0).forGetter(RequestBoard::count),
            Codec.STRING.optionalFieldOf("last", "").forGetter(RequestBoard::last),
            Codec.INT.optionalFieldOf("done", 0).forGetter(RequestBoard::done)).apply(i, RequestBoard::new));

    static final ProfileSection<RequestBoard> SECTION = new ProfileSection<>("requests", CODEC, NEW);

    RequestBoard {
        offers = List.copyOf(offers);
    }

    RequestBoard withOffers(List<String> now) {
        return new RequestBoard(now, taken, count, last, done);
    }

    RequestBoard taking(String request) {
        return new RequestBoard(offers, request, 0, last, done);
    }

    RequestBoard counted(int now) {
        return new RequestBoard(offers, taken, now, last, done);
    }

    /** As if they had done so many. */
    RequestBoard having(int count) {
        return new RequestBoard(offers, "", 0, last, Math.max(done, count));
    }

    /** It is off the board, and the hands are free again. */
    RequestBoard finished() {
        return new RequestBoard(offers.stream().filter(offer -> !offer.equals(taken)).toList(), "", 0, taken, done + 1);
    }
}
