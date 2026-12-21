package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.List;

/**
 * The designs of the workshops' yards ({@link WorkshopDesign}), one for each {@link Workshop}.
 *
 * <p>Each yard is the same depth at every grade (the workshop grows on its lot: the same house,
 * more in its yard). Row 0 is the fence; the last row, under the house's eaves, is kept clear to
 * walk along; the rows between are the trade's. The yard either side of the way in is a
 * <em>stretch</em>: the longer one ({@code main}) has what the trade is known by, the shorter one
 * ({@code side}) its workstations. Each stretch is listed from the yard's corner in, towards the
 * way in, and nothing is put in the way in, nor in the column either side of it but a pen's fence.
 */
final class Designs {

    private Designs() {
    }

    /** The stretches of a yard either side of its way in, and the way each runs in. */
    record Stretches(List<Integer> main, Facing mainIn, List<Integer> side, Facing sideIn) {

        static Stretches of(WorkYard yard) {
            var before = new ArrayList<Integer>();
            for (int along = 1; along <= yard.door() - 2; along++) {
                before.add(along);
            }
            var after = new ArrayList<Integer>();
            for (int along = yard.length() - 2; along >= yard.door() + 2; along--) {
                after.add(along);
            }
            // From the corner in: before the door the yard runs EAST towards it, after the door WEST.
            return before.size() >= after.size()
                    ? new Stretches(before, Facing.EAST, after, Facing.WEST)
                    : new Stretches(after, Facing.WEST, before, Facing.EAST);
        }
    }

    /**
     * The workstations, in row 1 of the columns given (each with the cell before it free to stand
     * in), as many as there are columns; the rest go inside.
     */
    static void stations(WorkYard yard, List<Role> stations, List<Integer> columns) {
        for (int i = 0; i < stations.size() && i < columns.size(); i++) {
            yard.station(1, columns.get(i), stations.get(i), Facing.SOUTH);
        }
    }

    /** A lean-to over rows 1 to {@code lastRow} of these columns, at {@code y}, rising towards the house. */
    static void leanTo(WorkYard yard, List<Integer> columns, int lastRow, int y) {
        for (int along : columns) {
            for (int row = 1; row <= lastRow; row++) {
                yard.set(row, along, y, Role.AWNING, Facing.SOUTH);
            }
        }
    }

    /** A post from the ground up to under {@code y}. */
    static void post(WorkYard yard, int row, int along, int y) {
        for (int up = 1; up < y; up++) {
            yard.set(row, along, up, Role.POST);
        }
    }

    /** The columns of a stretch from {@code from} on, at most {@code count}. */
    static List<Integer> take(List<Integer> columns, int from, int count) {
        return columns.subList(Math.min(from, columns.size()), Math.min(from + count, columns.size()));
    }

    /**
     * A crane: a mast on the given cell, its jib one row out towards the house at {@code height},
     * a chain hanging two cells from its end over the floor.
     */
    static void crane(WorkYard yard, int row, int along, int height) {
        post(yard, row, along, height + 1);
        yard.set(row + 1, along, height, Role.BEAM);
        yard.set(row + 1, along, height - 1, Role.CHAIN);
        yard.set(row + 1, along, height - 2, Role.CHAIN);
    }

    /**
     * The builder's workshop: the timber it builds with stacked at the corner and stone beside it;
     * its tables along the yard. From the second grade a crane lifts the stone; at the third a
     * second stack of timber.
     */
    static final class Builders implements WorkshopDesign {

        @Override
        public int rows(int grade) {
            return 5;
        }

        @Override
        public void draw(WorkYard yard, List<Role> stations) {
            var s = Stretches.of(yard);
            var main = s.main();
            if (main.isEmpty()) {
                stations(yard, stations, s.side());
                return;
            }
            // Timber at the corner, lying along the yard; stone beside it.
            yard.set(1, main.get(0), 1, Role.LUMBER, Facing.EAST);
            yard.set(1, main.get(0), 2, Role.LUMBER, Facing.EAST);
            yard.set(2, main.get(0), 1, Role.LUMBER, Facing.EAST);
            yard.spot(3, main.get(0), Facing.NORTH);
            if (main.size() > 1) {
                yard.set(1, main.get(1), 1, Role.MASONRY);
                yard.set(1, main.get(1), 2, Role.MASONRY_SLAB);
            }
            if (yard.grade() >= 2 && main.size() > 2) {
                crane(yard, 1, main.get(2), 5);
            }
            if (yard.grade() >= 3 && main.size() > 1) {
                yard.set(2, main.get(1), 1, Role.LUMBER, Facing.EAST);
            }
            // The tables: past the crane on the main stretch, then on the other.
            var tables = new ArrayList<Integer>(take(main, 3, 2));
            tables.addAll(s.side());
            stations(yard, stations, tables);
        }
    }

    /**
     * The forge: a hearth with its chimney at the yard's corner, the fire before it, the smith's
     * anvil beside it and a quenching tub, under a lean-to off the chimney; its workstations
     * along the yard. The fire, the anvil and the tub are the mod's own stations (decision
     * {@code forja-e-armas}): no job sites, but what a weapon is made at. From the second grade, the
     * weaponsmith's, a grinding wheel and an armourer's bench stand against the house, across the
     * standing room from the fire and the anvil, so the whole making of a weapon is within the yard.
     */
    static final class Forge implements WorkshopDesign {

        @Override
        public int rows(int grade) {
            return 5;
        }

        @Override
        public void draw(WorkYard yard, List<Role> stations) {
            var s = Stretches.of(yard);
            var main = s.main();
            if (main.size() < 2) {
                stations(yard, stations, s.side());
                return;
            }
            int hearth = main.get(0);
            // The chimney, through the lean-to's roof; the fire before it, its mouth to the smith.
            for (int y = 1; y <= 5; y++) {
                yard.set(1, hearth, y, Role.CHIMNEY);
            }
            yard.set(2, hearth, 1, Role.SMITHS_FORGE, Facing.SOUTH);
            yard.set(2, hearth, 2, Role.MASONRY_SLAB);
            // The anvil, and the trough behind it.
            int anvil = main.get(1);
            yard.set(2, anvil, 1, Role.SMITHS_ANVIL, s.mainIn());
            yard.set(1, anvil, 1, Role.QUENCH_TUB);
            yard.spot(3, anvil, Facing.NORTH);
            if (yard.grade() >= 2 && yard.rows() > 4) {
                yard.set(4, hearth, 1, Role.GRINDING_WHEEL, Facing.NORTH);
                yard.set(4, anvil, 1, Role.ARMOURERS_BENCH, Facing.NORTH);
            }
            var roofed = take(main, 0, 4);
            leanTo(yard, roofed, 2, 3);
            int last = roofed.getLast();
            if (last != anvil) {
                post(yard, 1, last, 3);
            }
            var benches = new ArrayList<Integer>();
            if (main.size() > 3) {
                benches.add(main.get(2));
            }
            benches.addAll(take(main, 4, 2));
            benches.addAll(s.side());
            stations(yard, stations, benches);
        }
    }

    /**
     * The fletcher's: a shooting range down the long side of the yard, targets on bales at its far
     * end and the mark at its near one, a target more at each grade; the fletching tables across
     * the way in, and a stack of the wood for shafts by the mark.
     */
    static final class Range implements WorkshopDesign {

        @Override
        public int rows(int grade) {
            return 5;
        }

        @Override
        public void draw(WorkYard yard, List<Role> stations) {
            var s = Stretches.of(yard);
            var main = s.main();
            if (main.size() >= 3) {
                int butt = main.get(0);
                yard.set(2, butt, 1, Role.HAY);
                yard.set(2, butt, 2, Role.TARGET);
                if (yard.grade() >= 2) {
                    yard.set(1, butt, 1, Role.HAY);
                    yard.set(1, butt, 2, Role.HAY);
                    yard.set(1, butt, 3, Role.TARGET);
                }
                if (yard.grade() >= 3) {
                    yard.set(3, butt, 1, Role.HAY);
                    yard.set(3, butt, 2, Role.TARGET);
                }
                // The mark: the near end of the range, looking down it to the butts.
                yard.spot(2, main.getLast(), s.mainIn().rotated(2));
                yard.set(1, main.getLast(), 1, Role.LUMBER, Facing.EAST);
                yard.set(1, main.getLast(), 2, Role.LANTERN);
            }
            var benches = new ArrayList<>(s.side());
            if (main.size() >= 5) {
                benches.addAll(take(main, 1, 2));
            } else if (main.size() < 3) {
                benches.addAll(main);
            }
            stations(yard, stations, benches);
        }
    }

    /**
     * The mason's yard: rough stone and cut stone stacked at the corner, the cutters along the yard;
     * from the second grade a crane over the stacks, at the third a second heap.
     */
    static final class StoneYard implements WorkshopDesign {

        @Override
        public int rows(int grade) {
            return 5;
        }

        @Override
        public void draw(WorkYard yard, List<Role> stations) {
            var s = Stretches.of(yard);
            var main = s.main();
            if (!main.isEmpty()) {
                int heap = main.get(0);
                yard.set(1, heap, 1, Role.MASONRY);
                yard.set(1, heap, 2, Role.MASONRY);
                yard.set(1, heap, 3, Role.MASONRY_SLAB);
                yard.set(2, heap, 1, Role.DRESSED);
                yard.set(2, heap, 2, Role.MASONRY_SLAB);
                yard.spot(3, heap, Facing.NORTH);
            }
            if (main.size() > 1) {
                if (yard.grade() >= 2) {
                    crane(yard, 1, main.get(1), 6);
                } else {
                    yard.set(1, main.get(1), 1, Role.DRESSED);
                }
            }
            if (yard.grade() >= 3 && main.size() > 1) {
                yard.set(2, main.get(1), 1, Role.WEATHERED);
                yard.set(2, main.get(1), 2, Role.MASONRY_SLAB);
            }
            var cutters = new ArrayList<Integer>(take(main, 2, 3));
            cutters.addAll(s.side());
            stations(yard, stations, cutters);
        }
    }

    /**
     * The farmstead: a pen at the yard's corner (its gate onto the floor before the house), hay in
     * it; the loom, the smoker and the tanner's cauldron under a cloth awning on the other side.
     */
    static final class Farmstead implements WorkshopDesign {

        @Override
        public int rows(int grade) {
            return 6;
        }

        @Override
        public void draw(WorkYard yard, List<Role> stations) {
            var s = Stretches.of(yard);
            var main = s.main();
            if (main.size() >= 2) {
                // The pen: the yard's own fence on two sides, a fence of its own on the others.
                int inner = main.getLast() + s.mainIn().dx();
                for (int row = 1; row <= 3; row++) {
                    yard.set(row, inner, 1, Role.RAIL);
                }
                for (int along : main) {
                    yard.set(3, along, 1, Role.RAIL);
                }
                yard.set(3, main.get(main.size() / 2), 1, Role.GATE, Facing.SOUTH);
                yard.set(1, main.get(0), 1, Role.HAY);
                if (yard.grade() >= 2) {
                    yard.set(1, main.get(0), 2, Role.HAY);
                    yard.set(2, main.get(0), 1, Role.HAY);
                }
                yard.spot(2, main.getLast(), s.mainIn().rotated(2));
            }
            var stalls = new ArrayList<>(s.side());
            if (stalls.size() >= 2) {
                // The awning: cloth over the stalls, on a post at the corner.
                for (int along : stalls) {
                    for (int row = 1; row <= 2; row++) {
                        yard.set(row, along, 3, (along & 1) == 0 ? Role.CANOPY : Role.STRIPE);
                    }
                }
                post(yard, 1, stalls.getFirst(), 3);
                stalls.removeFirst();
            }
            stations(yard, stations, stalls);
        }
    }

    /** The fisher's: racks of fish drying on a line between two posts, a rack more at each grade; barrels. */
    static final class FishingHut implements WorkshopDesign {

        @Override
        public int rows(int grade) {
            return 4;
        }

        @Override
        public void draw(WorkYard yard, List<Role> stations) {
            var s = Stretches.of(yard);
            var main = s.main();
            int racks = Math.min(yard.grade(), main.size() / 3);
            for (int rack = 0; rack < racks; rack++) {
                var at = main.subList(rack * 3, rack * 3 + 3);
                post(yard, 1, at.get(0), 3);
                post(yard, 1, at.get(2), 3);
                for (int along : at) {
                    yard.set(1, along, 3, Role.BEAM);
                }
                yard.set(1, at.get(1), 2, Role.CHAIN);
                yard.spot(2, at.get(1), Facing.NORTH);
            }
            var left = new ArrayList<>(take(main, racks * 3, main.size()));
            left.addAll(s.side());
            stations(yard, stations, left);
        }
    }
    /**
     * The inn: firewood for the baker's oven stacked at the yard's corner, a cloth awning over the
     * tables beside it; the oven, the innkeeper's cask and the bard's stand under the awning and on
     * the other side.
     */
    static final class Inn implements WorkshopDesign {

        @Override
        public int rows(int grade) {
            return 5;
        }

        @Override
        public void draw(WorkYard yard, List<Role> stations) {
            var s = Stretches.of(yard);
            var main = s.main();
            var benches = new ArrayList<Integer>();
            if (!main.isEmpty()) {
                int pile = main.get(0);
                yard.set(1, pile, 1, Role.LUMBER, Facing.EAST);
                yard.set(1, pile, 2, Role.LUMBER, Facing.EAST);
                yard.set(2, pile, 1, Role.LUMBER, Facing.EAST);
                yard.spot(3, pile, Facing.NORTH);
                var awned = new ArrayList<>(take(main, 1, 3));
                if (awned.size() >= 2) {
                    for (int along : awned) {
                        for (int row = 1; row <= 2; row++) {
                            yard.set(row, along, 3, (along & 1) == 0 ? Role.CANOPY : Role.STRIPE);
                        }
                    }
                    post(yard, 1, awned.getFirst(), 3);
                    awned.removeFirst();
                }
                benches.addAll(awned);
                benches.addAll(take(main, 4, 2));
            }
            benches.addAll(s.side());
            stations(yard, stations, benches);
        }
    }

    /**
     * The woodland lodge: hides drying on a line between two posts at the yard's corner, the wood
     * for the kiln stacked beside them; the hunter's rack, the skeps and the kiln along the yard.
     */
    static final class Lodge implements WorkshopDesign {

        @Override
        public int rows(int grade) {
            return 5;
        }

        @Override
        public void draw(WorkYard yard, List<Role> stations) {
            var s = Stretches.of(yard);
            var main = s.main();
            var left = new ArrayList<Integer>();
            if (main.size() >= 3) {
                var at = main.subList(0, 3);
                post(yard, 1, at.get(0), 3);
                post(yard, 1, at.get(2), 3);
                for (int along : at) {
                    yard.set(1, along, 3, Role.BEAM);
                }
                yard.set(1, at.get(1), 2, Role.CHAIN);
                yard.spot(2, at.get(1), Facing.NORTH);
                if (main.size() > 3) {
                    yard.set(1, main.get(3), 1, Role.LUMBER, Facing.EAST);
                    yard.set(1, main.get(3), 2, Role.LUMBER, Facing.EAST);
                }
                left.addAll(take(main, 4, main.size()));
            } else {
                left.addAll(main);
            }
            left.addAll(s.side());
            stations(yard, stations, left);
        }
    }

    /**
     * The stables: a paddock fenced along the yard's longer stretch, with hay at its corner and a
     * trough of water (a cauldron) by its gate; the saddle racks under a lean-to on the other side.
     */
    static final class Stables implements WorkshopDesign {

        @Override
        public int rows(int grade) {
            return 6;
        }

        @Override
        public void draw(WorkYard yard, List<Role> stations) {
            var s = Stretches.of(yard);
            var main = s.main();
            var racks = new ArrayList<Integer>();
            if (main.size() >= 3) {
                int inner = main.getLast() + s.mainIn().dx();
                for (int row = 1; row <= 3; row++) {
                    yard.set(row, inner, 1, Role.RAIL);
                }
                for (int along : main) {
                    yard.set(3, along, 1, Role.RAIL);
                }
                yard.set(3, main.get(main.size() / 2), 1, Role.GATE, Facing.SOUTH);
                yard.set(1, main.get(0), 1, Role.HAY);
                yard.set(1, main.get(0), 2, Role.HAY);
                yard.set(2, main.get(0), 1, Role.HAY);
                yard.set(1, main.getLast(), 1, Role.CAULDRON);
                yard.spot(4, main.get(main.size() / 2), Facing.NORTH);
            } else {
                racks.addAll(main);
            }
            var side = new ArrayList<>(s.side());
            if (side.size() >= 3) {
                // The lean-to over the racks, on a post at the corner where no rack stands.
                leanTo(yard, side, 2, 3);
                post(yard, 1, side.getFirst(), 3);
                side.removeFirst();
            }
            racks.addAll(side);
            stations(yard, stations, racks);
        }
    }
}
