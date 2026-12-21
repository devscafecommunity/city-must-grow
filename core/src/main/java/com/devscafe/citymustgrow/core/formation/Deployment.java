package com.devscafe.citymustgrow.core.formation;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Where each soldier stands (decision formacoes §3): each class forms its own block in its shape,
 * from its anchor (a few steps behind the leader while following or charging, the ground held while
 * holding), in the army's order of battle: infantry in front, shooters behind the infantry's last
 * rank, horse on the infantry's right flank. Within a class the soldiers take the places in the order
 * given (the order they joined).
 */
public final class Deployment {

    /** How far behind his leader a following formation's front stands, in blocks. */
    public static final double FOLLOW_GAP = 3;
    /** Between the infantry's last rank and the shooters' first. */
    public static final double RANK_GAP = 2;
    /** Between the infantry's right end and the horse's left end. */
    public static final double FLANK_GAP = 3;

    private Deployment() {
    }

    /** The posts of {@code soldiers} under {@code formations}, their leader standing on {@code leader}. */
    public static List<Post> of(Formations formations, List<Soldier> soldiers, Ground leader) {
        var byClass = new EnumMap<TroopClass, List<Soldier>>(TroopClass.class);
        soldiers.forEach(soldier -> byClass.computeIfAbsent(soldier.troopClass(), any -> new ArrayList<>()).add(soldier));
        var blocks = new EnumMap<TroopClass, List<Slot>>(TroopClass.class);
        byClass.forEach((troopClass, men) -> blocks.put(troopClass, formations.of(troopClass).shape().slots(men.size())));
        var infantry = blocks.getOrDefault(TroopClass.INFANTRY, List.of());
        var posts = new ArrayList<Post>(soldiers.size());
        byClass.forEach((troopClass, men) -> {
            var stance = formations.of(troopClass);
            var anchor = stance.held().orElseGet(() -> leader.step(-FOLLOW_GAP));
            var slots = blocks.get(troopClass);
            var offset = offset(troopClass, infantry, slots);
            for (int i = 0; i < men.size(); i++) {
                var slot = slots.get(i);
                posts.add(new Post(men.get(i).id(), troopClass, anchor.place(offset.right() + slot.right(), offset.forward() + slot.forward()),
                        anchor.facing() + slot.turn(), stance));
            }
        });
        return order(posts, soldiers);
    }

    /** Where a class's block stands from its anchor, by the infantry's block. */
    private static Slot offset(TroopClass troopClass, List<Slot> infantry, List<Slot> own) {
        if (infantry.isEmpty() || troopClass == TroopClass.INFANTRY) {
            return new Slot(0, 0, 0);
        }
        return troopClass == TroopClass.RANGED ? new Slot(0, -(depth(infantry) + RANK_GAP), 0)
                : new Slot(halfWidth(infantry) + FLANK_GAP + halfWidth(own), 0, 0);
    }

    private static double depth(List<Slot> slots) {
        return -slots.stream().mapToDouble(Slot::forward).min().orElse(0);
    }

    private static double halfWidth(List<Slot> slots) {
        return slots.stream().mapToDouble(slot -> Math.abs(slot.right())).max().orElse(0);
    }

    /** The posts in the order the soldiers were given. */
    private static List<Post> order(List<Post> posts, List<Soldier> soldiers) {
        Map<String, Post> byId = new java.util.LinkedHashMap<>();
        posts.forEach(post -> byId.put(post.id(), post));
        return soldiers.stream().map(soldier -> byId.get(soldier.id())).toList();
    }
}
