package com.devscafe.citymustgrow.core.formation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Where each soldier stands: his class's block laid out in its shape from its anchor (behind the
 * leader while following, the place held while holding), infantry in front, shooters behind it,
 * horse on the right flank.
 */
class DeploymentTest {

    /** Facing south (+z): ahead is +z, the right hand is -x. */
    private static final Ground LEADER = new Ground(new Point(100, 64, 100), 0);

    private static List<Soldier> soldiers(TroopClass troopClass, String prefix, int count) {
        return IntStream.range(0, count).mapToObj(i -> new Soldier(prefix + i, troopClass)).toList();
    }

    private static Post post(List<Post> posts, String id) {
        return posts.stream().filter(post -> post.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void following_infantry_stands_in_line_a_few_steps_behind_the_leader_facing_his_way() {
        var posts = Deployment.of(Formations.NEW, soldiers(TroopClass.INFANTRY, "i", 3), LEADER);
        assertThat(posts).extracting(Post::id).containsExactly("i0", "i1", "i2");
        double z = 100 - Deployment.FOLLOW_GAP;
        // Right is -x facing south: the first man stands on the left (+x).
        assertThat(post(posts, "i0").at()).isEqualTo(new Point(101.5, 64, z));
        assertThat(post(posts, "i1").at()).isEqualTo(new Point(100, 64, z));
        assertThat(post(posts, "i2").at()).isEqualTo(new Point(98.5, 64, z));
        assertThat(posts).allSatisfy(post -> assertThat(post.facing()).isEqualTo(0));
    }

    @Test
    void holding_troops_stand_from_the_place_held_wherever_the_leader_goes() {
        var held = new Ground(new Point(0, 70, 0), 90);
        var formations = Formations.NEW.order(Group.ALL, Order.HOLD, held);
        var posts = Deployment.of(formations, soldiers(TroopClass.INFANTRY, "i", 1), LEADER);
        assertThat(post(posts, "i0").at()).isEqualTo(new Point(0, 70, 0));
        assertThat(post(posts, "i0").facing()).isEqualTo(90);
        assertThat(post(posts, "i0").stance().movement()).isEqualTo(Movement.HOLD);
    }

    @Test
    void shooters_stand_behind_the_infantry_and_horse_on_its_right_flank() {
        var army = new java.util.ArrayList<Soldier>();
        army.addAll(soldiers(TroopClass.INFANTRY, "i", 4));
        army.addAll(soldiers(TroopClass.RANGED, "r", 2));
        army.addAll(soldiers(TroopClass.CAVALRY, "c", 2));
        var posts = Deployment.of(Formations.NEW, army, LEADER);
        double front = 100 - Deployment.FOLLOW_GAP;
        // Four in line: half-width 2.25; one rank deep.
        assertThat(post(posts, "r0").at().z()).isCloseTo(front - Deployment.RANK_GAP, within(1e-9));
        assertThat(post(posts, "r1").at().z()).isCloseTo(front - Deployment.RANK_GAP, within(1e-9));
        // Horse: right (-x) of the infantry's right end, a flank gap off, its own half-width on.
        double flank = 2.25 + Deployment.FLANK_GAP + 0.75;
        assertThat(post(posts, "c0").at().x()).isCloseTo(100 - flank + 0.75, within(1e-9));
        assertThat(post(posts, "c1").at().x()).isCloseTo(100 - flank - 0.75, within(1e-9));
        assertThat(post(posts, "c0").at().z()).isCloseTo(front, within(1e-9));
    }

    @Test
    void a_deeper_infantry_block_pushes_the_shooters_further_back() {
        var army = new java.util.ArrayList<Soldier>(soldiers(TroopClass.INFANTRY, "i", 12));
        army.addAll(soldiers(TroopClass.RANGED, "r", 1));
        var posts = Deployment.of(Formations.NEW, army, LEADER);
        double front = 100 - Deployment.FOLLOW_GAP;
        assertThat(post(posts, "r0").at().z()).isCloseTo(front - 1.5 - Deployment.RANK_GAP, within(1e-9));
    }

    @Test
    void with_no_infantry_the_shooters_and_horse_take_the_front() {
        var army = new java.util.ArrayList<Soldier>(soldiers(TroopClass.RANGED, "r", 1));
        army.addAll(soldiers(TroopClass.CAVALRY, "c", 1));
        var posts = Deployment.of(Formations.NEW, army, LEADER);
        assertThat(post(posts, "r0").at()).isEqualTo(new Point(100, 64, 100 - Deployment.FOLLOW_GAP));
        assertThat(post(posts, "c0").at()).isEqualTo(new Point(100, 64, 100 - Deployment.FOLLOW_GAP));
    }

    @Test
    void each_post_carries_its_class_stance_and_a_circle_faces_outwards() {
        var formations = Formations.NEW.order(Group.INFANTRY, Order.CIRCLE, LEADER).order(Group.RANGED, Order.HOLD_FIRE, LEADER);
        var army = new java.util.ArrayList<Soldier>(soldiers(TroopClass.INFANTRY, "i", 4));
        army.addAll(soldiers(TroopClass.RANGED, "r", 1));
        var posts = Deployment.of(formations, army, LEADER);
        assertThat(posts.stream().filter(post -> post.troopClass() == TroopClass.INFANTRY).map(Post::facing))
                .containsExactly(0.0, 90.0, 180.0, 270.0);
        assertThat(post(posts, "r0").stance().fireAtWill()).isFalse();
        assertThat(post(posts, "i0").stance().shape()).isEqualTo(Shape.CIRCLE);
    }

    @Test
    void the_same_orders_and_men_always_give_the_same_posts() {
        var army = new java.util.ArrayList<Soldier>(soldiers(TroopClass.INFANTRY, "i", 7));
        army.addAll(soldiers(TroopClass.CAVALRY, "c", 3));
        var formations = Formations.NEW.order(Group.ALL, Order.WEDGE, LEADER);
        assertThat(Deployment.of(formations, army, LEADER)).isEqualTo(Deployment.of(formations, List.copyOf(army), LEADER));
        assertThat(Deployment.of(formations, List.of(), LEADER)).isEmpty();
    }
}
