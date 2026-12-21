package com.devscafe.citymustgrow.client.formation;

import com.devscafe.citymustgrow.protocol.FormationCommand;
import com.devscafe.citymustgrow.protocol.FormationCommand.Category;
import com.devscafe.citymustgrow.protocol.FormationCommand.Group;
import com.devscafe.citymustgrow.protocol.FormationCommand.Order;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * The orders' menu, Mount &amp; Blade's way (decision formacoes §4): the formations key opens it on the
 * groups; a number key picks the group, then the page (movement, formation, fire, riding), then the
 * order, which is given and closes the menu. The key again goes back a page (closes it from the
 * groups); left alone for {@link #IDLE_TICKS} it closes by itself.
 */
public final class OrderMenu {

    /** Left alone this long, in client ticks, it closes. */
    static final int IDLE_TICKS = 200;

    /** Where in the menu the player is. */
    public enum Page { CLOSED, GROUPS, CATEGORIES, ORDERS }

    /** One line of the menu: the number key and what it says. */
    public record Entry(int key, String words) {
    }

    private Page page = Page.CLOSED;
    private Group group = Group.ALL;
    private Category category = Category.MOVEMENT;
    private int idle;

    public Page page() {
        return page;
    }

    public boolean open() {
        return page != Page.CLOSED;
    }

    /** The group picked, while picking its order. */
    public Group group() {
        return group;
    }

    /** The formations key: opens the menu, or goes back a page. */
    public void key() {
        idle = 0;
        page = switch (page) {
            case CLOSED -> Page.GROUPS;
            case GROUPS -> Page.CLOSED;
            case CATEGORIES -> Page.GROUPS;
            case ORDERS -> Page.CATEGORIES;
        };
    }

    public void close() {
        page = Page.CLOSED;
    }

    /** A client tick: a menu left alone closes. */
    public void tick() {
        if (open() && ++idle >= IDLE_TICKS) {
            close();
        }
    }

    /** Number key {@code number} (1 to 9): the order given, if this picked one. Numbers with no line do nothing. */
    public Optional<FormationCommand> press(int number) {
        int index = number - 1;
        if (!open() || index < 0 || index >= entries().size()) {
            return Optional.empty();
        }
        idle = 0;
        switch (page) {
            case GROUPS -> {
                group = Group.values()[index];
                page = Page.CATEGORIES;
            }
            case CATEGORIES -> {
                category = Category.values()[index];
                page = Page.ORDERS;
            }
            case ORDERS -> {
                close();
                return Optional.of(new FormationCommand(group, Order.of(category).get(index)));
            }
            case CLOSED -> throw new IllegalStateException("a closed menu takes no key");
        }
        return Optional.empty();
    }

    /** The menu's title: who is being commanded, and the page. */
    public List<String> title() {
        return switch (page) {
            case CLOSED -> List.of();
            case GROUPS -> List.of(FormationWords.PREFIX + "menu");
            case CATEGORIES -> List.of(FormationWords.group(group));
            case ORDERS -> List.of(FormationWords.group(group), FormationWords.category(category));
        };
    }

    /** What the formations key does now: close the menu from the groups, else go back a page. */
    public String hint() {
        return FormationWords.PREFIX + (page == Page.GROUPS ? "hint_close" : "hint");
    }

    /** The lines of the page open, numbered from 1. */
    public List<Entry> entries() {
        List<String> words = switch (page) {
            case CLOSED -> List.of();
            case GROUPS -> java.util.Arrays.stream(Group.values()).map(FormationWords::group).toList();
            case CATEGORIES -> java.util.Arrays.stream(Category.values()).map(FormationWords::category).toList();
            case ORDERS -> Order.of(category).stream().map(FormationWords::order).toList();
        };
        return IntStream.range(0, words.size()).mapToObj(i -> new Entry(i + 1, words.get(i))).toList();
    }
}
