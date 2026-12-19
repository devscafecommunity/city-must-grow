package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;

/** People and villages for the missions' tests. */
final class QuestFixtures {

    static final long DAY = 400;
    static final VillageId VILLAGE = new VillageId(new UUID(11, 13));
    static final UUID PLAYER = new UUID(7, 7);
    static final UUID OTHER_PLAYER = new UUID(8, 8);

    private QuestFixtures() {
    }

    static Inhabitant person(int n) {
        return new Inhabitant(new InhabitantId(new UUID(n * 977L, n * 31L + 5)), "P" + n, "Costa", List.of(), Optional.empty(), 0,
                Inhabitant.State.LIVING, 0, Optional.empty());
    }

    static List<Inhabitant> people(int count) {
        return IntStream.range(1, count + 1).mapToObj(QuestFixtures::person).toList();
    }

    static QuestContext village(int count) {
        return new QuestContext(VILLAGE, people(count), DAY);
    }

    static Function<InhabitantId, String> names(List<Inhabitant> people) {
        return id -> people.stream().filter(person -> person.id().equals(id)).map(Inhabitant::given).findFirst().orElse("?");
    }
}
