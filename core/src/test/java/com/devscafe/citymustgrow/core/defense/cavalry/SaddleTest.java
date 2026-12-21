package com.devscafe.citymustgrow.core.defense.cavalry;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Action;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Beast;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Purpose;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Situation;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Way;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Whether a mounted troop rides, gets off, goes back to its horse or asks for another: one row per rule. */
class SaddleTest {

    /** A knight on his horse on an open way, idle, long settled: the baseline every row changes one thing of. */
    private static final Situation RIDING = new Situation(true, Beast.BESIDE, true, Way.OPEN, Purpose.IDLE, false, true);
    /** The same knight on foot beside his horse. */
    private static final Situation ON_FOOT = RIDING.withRiding(false);

    static Stream<Arguments> table() {
        return Stream.of(
                // Who has no steed in its troop any more gives the horse back, wherever it is.
                row("no steed wanted, horse beside", RIDING.withWanted(false), Action.RELEASE),
                row("no steed wanted, horse near", ON_FOOT.withWanted(false).withBeast(Beast.NEAR), Action.RELEASE),
                row("no steed wanted, horse cut off", ON_FOOT.withWanted(false).withBeast(Beast.CUT_OFF), Action.RELEASE),
                row("no steed wanted, horse unseen", ON_FOOT.withWanted(false).withBeast(Beast.UNSEEN), Action.RELEASE),
                row("no steed wanted, none kept", ON_FOOT.withWanted(false).withBeast(Beast.NONE), Action.STAY),
                row("no steed wanted, the horse was lost", ON_FOOT.withWanted(false).withBeast(Beast.LOST), Action.STAY),
                // The troop comes with its horse; a lost one is the village's to replace.
                row("never had one", ON_FOOT.withBeast(Beast.NONE), Action.CALL),
                row("never had one, not settled", ON_FOOT.withBeast(Beast.NONE).withSettled(false), Action.CALL),
                row("lost", ON_FOOT.withBeast(Beast.LOST), Action.REPLACE),
                // In the saddle.
                row("riding, open way", RIDING, Action.STAY),
                row("riding to bed", RIDING.withResting(true), Action.DISMOUNT),
                row("riding on duty, only on foot", RIDING.withPurpose(Purpose.DUTY).withWay(Way.FOOT_ONLY), Action.DISMOUNT),
                row("riding on duty, a low roof ahead", RIDING.withPurpose(Purpose.DUTY).withWay(Way.CRAMPED), Action.DISMOUNT),
                row("riding on duty, only on foot, just mounted",
                        RIDING.withPurpose(Purpose.DUTY).withWay(Way.FOOT_ONLY).withSettled(false), Action.STAY),
                row("riding on duty, nobody gets there", RIDING.withPurpose(Purpose.DUTY).withWay(Way.BARRED), Action.STAY),
                row("riding on duty, open way", RIDING.withPurpose(Purpose.DUTY), Action.STAY),
                row("riding a stroll only on foot", RIDING.withWay(Way.FOOT_ONLY), Action.DROP_WAY),
                row("riding a stroll under a low roof", RIDING.withWay(Way.CRAMPED), Action.DROP_WAY),
                row("riding a stroll, just mounted", RIDING.withWay(Way.FOOT_ONLY).withSettled(false), Action.DROP_WAY),
                // On foot.
                row("on foot beside the horse", ON_FOOT, Action.MOUNT),
                row("on foot beside the horse, on duty", ON_FOOT.withPurpose(Purpose.DUTY), Action.MOUNT),
                row("on foot beside the horse, just got off", ON_FOOT.withSettled(false), Action.STAY),
                row("on foot, resting", ON_FOOT.withResting(true), Action.STAY),
                row("on foot, the way is only on foot", ON_FOOT.withWay(Way.FOOT_ONLY), Action.STAY),
                row("on foot under a low roof", ON_FOOT.withWay(Way.CRAMPED), Action.STAY),
                row("on foot, nobody gets there", ON_FOOT.withWay(Way.BARRED), Action.STAY),
                row("on foot, horse near", ON_FOOT.withBeast(Beast.NEAR), Action.FETCH),
                row("on foot, horse near, just got off", ON_FOOT.withBeast(Beast.NEAR).withSettled(false), Action.STAY),
                row("on foot, horse cut off", ON_FOOT.withBeast(Beast.CUT_OFF), Action.STAY),
                row("on foot, horse unseen", ON_FOOT.withBeast(Beast.UNSEEN), Action.STAY),
                row("on foot, horse unseen and the way only on foot", ON_FOOT.withBeast(Beast.UNSEEN).withWay(Way.FOOT_ONLY),
                        Action.STAY));
    }

    private static Arguments row(String name, Situation situation, Action expected) {
        return Arguments.of(name, situation, expected);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("table")
    void decides(String name, Situation situation, Action expected) {
        assertThat(Saddle.decide(situation).action()).as(name).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("table")
    void saysWhy(String name, Situation situation, Action expected) {
        assertThat(Saddle.decide(situation).why()).as(name).isNotBlank();
    }
}
