package com.devscafe.citymustgrow.ui.theme;

import com.devscafe.citymustgrow.ui.layout.Insets;
import java.util.Map;
import java.util.Set;

/** The kit's themes. */
public final class Themes {

    /**
     * Parchment in a wooden frame, to sit with the world: dark ink on paper, cream on wood, red
     * ink for what is wrong, green for what is well, gold for what is to be looked at.
     */
    public static final Theme PARCHMENT = new Theme("parchment", "citymustgrow",
            Map.of(Tone.TITLE, 0xFF4A2A10, Tone.INK, 0xFF3A2C1E, Tone.MUTED, 0xFF7D6A52, Tone.ALARM, 0xFF9A2318,
                    Tone.GOOD, 0xFF2E6B2A, Tone.ACCENT, 0xFF8A5A00, Tone.ON_WOOD, 0xFFF4E7C8),
            Set.of(Tone.ON_WOOD),
            Map.ofEntries(Map.entry(Frame.WINDOW, Insets.all(10)), Map.entry(Frame.PAPER, Insets.all(6)),
                    Map.entry(Frame.INSET, Insets.all(4)), Map.entry(Frame.PLANK, Insets.of(4, 7)),
                    Map.entry(Frame.BUTTON, Insets.of(4, 6)), Map.entry(Frame.BUTTON_HOVER, Insets.of(4, 6)),
                    Map.entry(Frame.BUTTON_PRESSED, new Insets(5, 6, 3, 6)), Map.entry(Frame.BUTTON_DISABLED, Insets.of(4, 6)),
                    Map.entry(Frame.GAUGE, Insets.all(1)), Map.entry(Frame.BADGE, Insets.of(2, 4)),
                    Map.entry(Frame.STAGE, Insets.all(3))),
            new Theme.Spacing(2, 4, 6, 10), 0x30604020, 0x50A07020, 0x40604020, 0xA0100804);

    private Themes() {
    }
}
