package dev.itzgamesgd.rpgmod.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the guild offers one player and how far they are, kept in their profile. All by request id, without the namespace.
 *
 * @param offers what is on the board, the taken one included
 * @param taken  the one they are at, or empty
 * @param stage  how many of its stages are over
 * @param count  how many of what the stage asks for
 * @param last   the one they did last, which does not come up again right away
 * @param done   how many they have done in all
 * @param over   the favors they have done, which never come up again
 */
record RequestBoard(List<String> offers, String taken, int stage, int count, String last, int done, Set<String> over) {
    static final RequestBoard NEW = new RequestBoard(List.of(), "", 0, 0, "", 0, Set.of());

    private static final Codec<RequestBoard> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("offers", List.of()).forGetter(RequestBoard::offers),
            Codec.STRING.optionalFieldOf("taken", "").forGetter(RequestBoard::taken),
            Codec.INT.optionalFieldOf("stage", 0).forGetter(RequestBoard::stage),
            Codec.INT.optionalFieldOf("count", 0).forGetter(RequestBoard::count),
            Codec.STRING.optionalFieldOf("last", "").forGetter(RequestBoard::last),
            Codec.INT.optionalFieldOf("done", 0).forGetter(RequestBoard::done),
            Codec.STRING.listOf().<Set<String>>xmap(Set::copyOf, all -> all.stream().sorted().toList()).optionalFieldOf("over", Set.of()).forGetter(RequestBoard::over)).apply(i, RequestBoard::new));

    static final ProfileSection<RequestBoard> SECTION = new ProfileSection<>("requests", CODEC, NEW);

    RequestBoard {
        offers = List.copyOf(offers);
        over = Set.copyOf(over);
    }

    RequestBoard withOffers(List<String> now) {
        return new RequestBoard(now, taken, stage, count, last, done, over);
    }

    RequestBoard taking(String request) {
        return new RequestBoard(offers, request, 0, 0, last, done, over);
    }

    RequestBoard counted(int now) {
        return new RequestBoard(offers, taken, stage, now, last, done, over);
    }

    /** At its next stage. */
    RequestBoard further() {
        return new RequestBoard(offers, taken, stage + 1, 0, last, done, over);
    }

    /** As if they had done so many. */
    RequestBoard having(int count) {
        return new RequestBoard(offers, "", 0, 0, last, Math.max(done, count), over);
    }

    /** It is off the board, for good if it was a favor, and the hands are free again. */
    RequestBoard finished(boolean favor) {
        return new RequestBoard(offers.stream().filter(offer -> !offer.equals(taken)).toList(), "", 0, 0, taken, done + 1,
                favor ? Stream.concat(over.stream(), Stream.of(taken)).collect(Collectors.toSet()) : over);
    }
}
