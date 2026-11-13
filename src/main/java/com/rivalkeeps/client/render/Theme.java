package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

import com.rivalkeeps.shared.Side;

/**
 * The one look of the whole game: the pixel font, the colours, and the Tiny Swords panels, buttons, ribbons
 * and bars that every screen is built from. Keeping these in one place is what makes the lobby, the battle
 * and the menus read as one style. Everything falls back to plain shapes when the art pack or the font file
 * is missing, so the game still runs. EDT only.
 */
public final class Theme {

    private static final Logger LOG = Logger.getLogger(Theme.class.getName());
    private static final Path FONT_FILE = Path.of("assets", "fonts", "PixelifySans.ttf");
    private static final String UI = "UI Elements/UI Elements/";

    public static final Color INK = new Color(0x2B2233);
    public static final Color PAPER = new Color(0xEFE2C4);
    public static final Color TEXT = new Color(0xFFF6DF);
    public static final Color TEXT_DIM = new Color(0xC9B99A);
    public static final Color GOLD = new Color(0xFFD23F);
    public static final Color DANGER = new Color(0xF2545B);
    public static final Color GOOD = new Color(0x6FCF57);
    public static final Color BLUE = new Color(0x4A9BD9);
    public static final Color RED = new Color(0xE8584F);
    public static final Color WOOD = new Color(0x7A4E3B);
    public static final Color WOOD_DARK = new Color(0x4B2F2A);
    public static final Color SHADE = new Color(0, 0, 0, 150);

    /** The panel kinds. Each one is a 3 x 3 sheet in the pack, stretched to any size. */
    public enum Panel {
        WOOD("Wood Table/WoodTable.png"), PAPER("Papers/RegularPaper.png"), DARK("Papers/SpecialPaper.png"),
        BANNER("Banners/Banner.png"), BUTTON("Buttons/BigBlueButton_Regular.png"),
        BUTTON_DOWN("Buttons/BigBlueButton_Pressed.png"), BUTTON_RED("Buttons/BigRedButton_Regular.png"),
        BUTTON_RED_DOWN("Buttons/BigRedButton_Pressed.png"), BAR("Bars/BigBar_Base.png"),
        SMALL_BAR("Bars/SmallBar_Base.png");

        private final String file;

        Panel(String file) {
            this.file = file;
        }
    }

    /** The ribbon colours, in the order of the rows in the pack's ribbon sheet. */
    public enum Ribbon { BLUE, RED, YELLOW, PURPLE, BLACK }

    private static final int RIBBON_ROW_H = 128;
    private static final Map<Ribbon, Optional<NineSlice>> RIBBONS = new HashMap<>();
    private static final Sprites ART = new Sprites(ArtMap.ROOT, new AssetLoader());
    private static final Map<Panel, Optional<NineSlice>> PANELS = new HashMap<>();
    private static final Map<Integer, Font> FONTS = new HashMap<>();
    private static final Font BASE = loadFont();

    private Theme() {
    }

    /** The shared art cache, so screens that only need an icon do not load the pack a second time. */
    public static Sprites art() {
        return ART;
    }

    public static Color of(Side side) {
        return side == Side.A ? BLUE : RED;
    }

    public static Font font(int size) {
        return FONTS.computeIfAbsent(size, s -> BASE.deriveFont(Font.BOLD, (float) s));
    }

    private static Font loadFont() {
        if (Files.isRegularFile(FONT_FILE)) {
            try {
                return Font.createFont(Font.TRUETYPE_FONT, FONT_FILE.toFile());
            } catch (FontFormatException | IOException e) {
                LOG.warning("could not load " + FONT_FILE + ": " + e.getMessage());
            }
        }
        return new Font(Font.SANS_SERIF, Font.BOLD, 12);
    }

    /** Smooth scaling for sprites and smooth edges for text. Every screen calls this once per paint. */
    public static void quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }

    /** Draws a stretched panel. scale is how big the corner art is drawn; 0.5 suits most panels. */
    public static void panel(Graphics2D g, Panel kind, int x, int y, int w, int h, double scale) {
        Optional<NineSlice> slices = PANELS.computeIfAbsent(kind, k -> ART.image(UI + k.file).map(NineSlice::of));
        if (slices.isPresent()) {
            g.drawImage(slices.get().render(w, h, scale), x, y, null);
            return;
        }
        g.setColor(fallback(kind));
        g.fillRoundRect(x, y, w, h, 10, 10);
        g.setColor(INK);
        g.drawRoundRect(x, y, w - 1, h - 1, 10, 10);
    }

    /** A ribbon banner stretched to a width. Titles and the match clock sit on these. */
    public static void ribbon(Graphics2D g, Ribbon colour, int x, int y, int w, int h) {
        Optional<NineSlice> slices = RIBBONS.computeIfAbsent(colour, c -> ART.image(UI + "Ribbons/BigRibbons.png")
                .map(sheet -> NineSlice.of(sheet.getSubimage(0, c.ordinal() * RIBBON_ROW_H, sheet.getWidth(),
                        RIBBON_ROW_H))));
        if (slices.isPresent()) {
            g.drawImage(slices.get().render(w, h, h / 103.0), x, y, null);
        } else {
            g.setColor(colour == Ribbon.RED ? RED : colour == Ribbon.BLUE ? BLUE : GOLD);
            g.fillRect(x, y, w, h);
        }
    }

    private static Color fallback(Panel kind) {
        return switch (kind) {
            case PAPER, BANNER -> PAPER;
            case BUTTON, BUTTON_DOWN -> BLUE;
            case BUTTON_RED, BUTTON_RED_DOWN -> RED;
            case DARK, BAR, SMALL_BAR -> WOOD_DARK;
            default -> WOOD;
        };
    }

    /** An image from the UI folder of the pack (icons, avatars, ribbons), or empty. */
    public static Optional<BufferedImage> ui(String file) {
        return ART.image(UI + file);
    }

    /** Text with a dark drop shadow, so it reads on grass, wood and paper alike. x is the left edge. */
    public static void text(Graphics2D g, String text, int x, int baseline, Font font, Color color) {
        g.setFont(font);
        g.setColor(INK);
        int d = font.getSize() >= 20 ? 2 : 1;
        g.drawString(text, x + d, baseline + d);
        g.setColor(color);
        g.drawString(text, x, baseline);
    }

    public static void centered(Graphics2D g, String text, int centerX, int baseline, Font font, Color color) {
        FontMetrics fm = g.getFontMetrics(font);
        text(g, text, centerX - fm.stringWidth(text) / 2, baseline, font, color);
    }

    public static void rightAligned(Graphics2D g, String text, int rightX, int baseline, Font font, Color color) {
        FontMetrics fm = g.getFontMetrics(font);
        text(g, text, rightX - fm.stringWidth(text), baseline, font, color);
    }

    /** A value bar: dark track, coloured fill, light top edge. fraction is clamped to 0..1. */
    public static void bar(Graphics2D g, int x, int y, int w, int h, double fraction, Color fill) {
        double f = Math.max(0, Math.min(1, fraction));
        g.setColor(INK);
        g.fillRoundRect(x - 2, y - 2, w + 4, h + 4, 6, 6);
        g.setColor(new Color(0x4A3F55));
        g.fillRect(x, y, w, h);
        int filled = (int) Math.round(w * f);
        g.setColor(fill);
        g.fillRect(x, y, filled, h);
        g.setColor(new Color(255, 255, 255, 70));
        g.fillRect(x, y, filled, Math.max(1, h / 3));
    }
}
