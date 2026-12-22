package com.devscafe.citymustgrow.client.guide;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * Paints a guide book's spreads as PNGs without the game (decision livros-guia): the pages come
 * from the very {@link GuideLayout} and {@link GuideScreen#metrics} the screen uses, so what wraps
 * and what falls on which page is what the game shows; the paint is this class's own (plain
 * parchment, a system font squeezed to the game font's widths, item textures read from the repo
 * and from the game's jar where Gradle keeps it), which is NOT what the game draws.
 */
final class GuidePreview {

    private static final int SCALE = 3;
    private static final int WIDTH = 404;
    private static final int HEIGHT = 236;
    private static final Path VANILLA = Path.of(System.getProperty("user.home"),
            ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.11_client.jar");

    /** The game's default font, by its advances: every glyph six wide but the narrow ones. */
    static final GuideLayout.Measure FONT = text -> {
        int wide = 0;
        for (int index = 0; index < text.length(); index++) {
            wide += advance(text.charAt(index));
        }
        return wide;
    };

    private GuidePreview() {
    }

    private static int advance(char letter) {
        return switch (letter) {
            case 'i', '!', '.', ',', ':', ';', '\'', '|', '\u00ED', '\u00EC' -> 2;
            case 'l', '`', '\u00B0' -> 3;
            case 't', 'I', ' ', '(', ')', '[', ']', '{', '}', '"', '*', '\u00CD' -> 4;
            case 'f', 'k', '<', '>' -> 5;
            case '@', '~', '\u2014', '\u2013', '\u2261', '\u21B6' -> 7;
            default -> 6;
        };
    }

    /** Paints every spread of {@code book} into {@code folder}; the files written. */
    static List<Path> paint(GuideBook book, UnaryOperator<String> words, Path folder) throws IOException {
        Files.createDirectories(folder);
        var metrics = GuideScreen.metrics(WIDTH, HEIGHT);
        var laid = GuideLayout.lay(book, words, FONT, metrics);
        var written = new ArrayList<Path>();
        int page = (WIDTH - 20 - 6) / 2;
        try (var vanilla = Files.isRegularFile(VANILLA) ? new ZipFile(VANILLA.toFile()) : null) {
            for (int spread = 0; spread < laid.spreads(); spread++) {
                var image = new BufferedImage(WIDTH * SCALE, HEIGHT * SCALE, BufferedImage.TYPE_INT_ARGB);
                var g = image.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.scale(SCALE, SCALE);
                g.setColor(new Color(0x5A3A1E));
                g.fillRect(0, 0, WIDTH, HEIGHT);
                g.setColor(new Color(0x3A2412));
                g.drawRect(0, 0, WIDTH - 1, HEIGHT - 1);
                for (int side = 0; side < 2; side++) {
                    int x = 10 + side * (page + 6);
                    g.setColor(new Color(0xE9D9B0));
                    g.fillRect(x, 10, page, HEIGHT - 20);
                    g.setColor(new Color(0xB89C66));
                    g.drawRect(x, 10, page - 1, HEIGHT - 21);
                    int index = spread * 2 + side;
                    if (index < laid.pages().size()) {
                        paint(g, laid.pages().get(index), x + 9, 19, vanilla);
                        String number = String.valueOf(index + 1);
                        text(g, number, x + (page - FONT.width(number)) / 2, HEIGHT - 10 - 9 - 6, new Color(0x7D6A52), false);
                    }
                }
                g.dispose();
                var file = folder.resolve(String.format("spread-%02d.png", spread + 1));
                ImageIO.write(image, "png", file.toFile());
                written.add(file);
            }
        }
        return written;
    }

    private static void paint(Graphics2D g, GuideLayout.Page page, int x0, int y0, ZipFile vanilla) {
        for (var mark : page.marks()) {
            switch (mark) {
                case GuideLayout.Bar bar -> {
                    switch (bar.shade()) {
                        case RULE -> fill(g, bar, x0, y0, new Color(0x60, 0x40, 0x20, 0x70));
                        case HEADER -> fill(g, bar, x0, y0, new Color(0x60, 0x40, 0x20, 0x30));
                        case SLOT -> {
                            fill(g, bar, x0, y0, new Color(0xC9B07C));
                            g.setColor(new Color(0x8A6E42));
                            g.drawRect(x0 + bar.x(), y0 + bar.y(), bar.width() - 1, bar.height() - 1);
                        }
                        case TIP, WARNING, NOTE -> {
                            fill(g, bar, x0, y0, new Color(0xDCC896));
                            g.setColor(new Color(0xA88F5C));
                            g.drawRect(x0 + bar.x(), y0 + bar.y(), bar.width() - 1, bar.height() - 1);
                            g.setColor(new Color(bar.shade() == GuideLayout.Shade.TIP ? 0x2E6B2A
                                    : bar.shade() == GuideLayout.Shade.WARNING ? 0x9A2318 : 0x8A5A00));
                            g.fillRect(x0 + bar.x() + 2, y0 + bar.y() + 2, 2, bar.height() - 4);
                        }
                    }
                }
                case GuideLayout.Words words -> text(g, words.text(), x0 + words.x(), y0 + words.y(), new Color(switch (words.ink()) {
                    case TITLE -> 0x4A2A10;
                    case INK -> 0x3A2C1E;
                    case MUTED -> 0x7D6A52;
                    case LINK -> 0x8A5A00;
                    case GOOD -> 0x2E6B2A;
                    case ALARM -> 0x9A2318;
                }), words.ink() == GuideLayout.Ink.LINK);
                case GuideLayout.Stack stack -> icon(g, stack.icon(), x0 + stack.x(), y0 + stack.y(), vanilla);
                case GuideLayout.Picture picture -> {
                    g.setColor(new Color(0x9A8A6A));
                    g.fillRect(x0 + picture.x(), y0 + picture.y(), picture.width(), picture.height());
                }
            }
        }
    }

    private static void fill(Graphics2D g, GuideLayout.Bar bar, int x0, int y0, Color colour) {
        g.setColor(colour);
        g.fillRect(x0 + bar.x(), y0 + bar.y(), bar.width(), bar.height());
    }

    /** A run of text squeezed (or stretched) to the width the game's font gives it. */
    private static void text(Graphics2D g, String text, int x, int y, Color colour, boolean underlined) {
        if (text.isEmpty()) {
            return;
        }
        var font = new Font(Font.SANS_SERIF, Font.BOLD, 8);
        g.setFont(font);
        g.setColor(colour);
        double natural = g.getFontMetrics().stringWidth(text);
        int wanted = FONT.width(text) - 1;
        var before = g.getTransform();
        g.translate(x, y + 7);
        g.scale(natural <= 0 ? 1 : wanted / natural, 1);
        g.drawString(text, 0, 0);
        g.setTransform(before);
        if (underlined) {
            g.fillRect(x, y + 8, wanted, 1);
        }
    }

    private static void icon(Graphics2D g, GuideBook.Icon icon, int x, int y, ZipFile vanilla) {
        var layers = new ArrayList<BufferedImage>();
        String path = icon.item().substring(icon.item().indexOf(':') + 1);
        boolean ours = icon.item().startsWith("citymustgrow:");
        int tint = icon.tint();
        if (ours && !icon.model().isEmpty()) {
            for (var layer : icon.model()) {
                layers.add(tinted(ours("textures/item/weapon/" + layer + ".png"), tint));
            }
        } else if (ours && path.equals("guide_book")) {
            layers.add(tinted(ours("textures/item/guide_book_cover.png"), tint));
            layers.add(ours("textures/item/guide_book_trim.png"));
        } else if (ours) {
            layers.add(tinted(ours("textures/item/" + path + ".png"), tint));
        } else {
            var found = vanilla(vanilla, "item/" + path);
            for (var other : List.of("block/" + path, "block/" + path + "_side", "block/" + path + "_front")) {
                found = found == null ? vanilla(vanilla, other) : found;
            }
            layers.add(found);
        }
        layers.removeIf(java.util.Objects::isNull);
        if (layers.isEmpty()) {
            // A block of ours (its model is built of vanilla textures) or the jar is not there: its initials.
            g.setColor(new Color(0x6E5A3C));
            g.fillRect(x + 1, y + 1, 14, 14);
            String initials = path.length() < 2 ? path : path.substring(0, 2).toUpperCase(java.util.Locale.ROOT);
            text(g, initials, x + 2, y + 4, new Color(0xF4E7C8), false);
            return;
        }
        for (var layer : layers) {
            g.drawImage(layer.getSubimage(0, 0, layer.getWidth(), Math.min(layer.getHeight(), layer.getWidth())), x, y, 16, 16, null);
        }
    }

    private static BufferedImage ours(String path) {
        try {
            var file = ShippedGuidesTest.ASSETS.resolve(path);
            return Files.isRegularFile(file) ? ImageIO.read(file.toFile()) : null;
        } catch (IOException unreadable) {
            return null;
        }
    }

    private static BufferedImage vanilla(ZipFile jar, String texture) {
        try {
            var entry = jar == null ? null : jar.getEntry("assets/minecraft/textures/" + texture + ".png");
            if (entry == null) {
                return null;
            }
            try (var in = jar.getInputStream(entry)) {
                return ImageIO.read(in);
            }
        } catch (IOException unreadable) {
            return null;
        }
    }

    private static BufferedImage tinted(BufferedImage image, int tint) {
        if (image == null || tint < 0) {
            return image;
        }
        var out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                int r = ((argb >> 16) & 0xFF) * ((tint >> 16) & 0xFF) / 255;
                int gr = ((argb >> 8) & 0xFF) * ((tint >> 8) & 0xFF) / 255;
                int b = (argb & 0xFF) * (tint & 0xFF) / 255;
                out.setRGB(x, y, (argb & 0xFF000000) | (r << 16) | (gr << 8) | b);
            }
        }
        return out;
    }
}
