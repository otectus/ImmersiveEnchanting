package com.otectus.immersiveenchantment.client.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The one look every Immersive Enchantment surface shares with the other Immersive workshops: Minecraft's own container
 * panel and buttons. Every surface is drawn from Minecraft's textures through the resource manager, so a resource pack
 * that restyles vanilla containers restyles the ritual too, and nothing here is a texture of this mod. Text follows
 * vanilla containers: dark grey labels on the light panel, light text inside the dark displays the runes play in.
 */
public final class VanillaGui {
    public static final ResourceLocation PANEL = ResourceLocation.withDefaultNamespace("textures/gui/demo_background.png");
    public static final ResourceLocation BUTTON = ResourceLocation.withDefaultNamespace("widget/button");
    public static final ResourceLocation BUTTON_HIGHLIGHTED = ResourceLocation.withDefaultNamespace("widget/button_highlighted");

    /** Container titles and labels (vanilla {@code 0x404040}). */
    public static final int LABEL = 0xFF404040;
    /** Secondary text on the light panel. */
    public static final int LABEL_DIM = 0xFF6B6B6B;
    /** Warnings on the light panel (vanilla dark red). */
    public static final int LABEL_WARNING = 0xFFAA0000;
    /** Light text inside dark displays. */
    public static final int DISPLAY_TEXT = 0xFFE0E0E0;
    public static final int DISPLAY_TEXT_DIM = 0xFFA8A8A8;
    /** The fill of a dark display, for ritual geometry that has to sit flush with it. */
    public static final int DISPLAY_FILL = 0x262626;
    /** The empty colour of a vanilla slot and bar track. */
    public static final int TRACK = 0xFF8B8B8B;
    /** Vanilla's gold text ({@code ChatFormatting.GOLD}), also used by the offer tooltip's ritual line. */
    public static final int GOLD = 0xFFFFAA00;

    /** A vanilla container panel of any size: the standard bevelled light grey frame (9-sliced from demo_background). */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        int b = 4;
        int sw = 248, sh = 166;
        int cw = Math.max(0, w - 2 * b);
        int ch = Math.max(0, h - 2 * b);
        int scw = sw - 2 * b;
        int sch = sh - 2 * b;
        // Corners
        g.blit(PANEL, x, y, 0, 0, b, b, 256, 256);
        g.blit(PANEL, x + w - b, y, sw - b, 0, b, b, 256, 256);
        g.blit(PANEL, x, y + h - b, 0, sh - b, b, b, 256, 256);
        g.blit(PANEL, x + w - b, y + h - b, sw - b, sh - b, b, b, 256, 256);
        // Top & bottom borders (tiled)
        for (int ox = 0; ox < cw; ox += scw) {
            int seg = Math.min(scw, cw - ox);
            g.blit(PANEL, x + b + ox, y, b, 0, seg, b, 256, 256);
            g.blit(PANEL, x + b + ox, y + h - b, b, sh - b, seg, b, 256, 256);
        }
        // Left & right borders (tiled)
        for (int oy = 0; oy < ch; oy += sch) {
            int seg = Math.min(sch, ch - oy);
            g.blit(PANEL, x, y + b + oy, 0, b, b, seg, 256, 256);
            g.blit(PANEL, x + w - b, y + b + oy, sw - b, b, b, seg, 256, 256);
        }
        // Center fill (tiled)
        for (int oy = 0; oy < ch; oy += sch) {
            int shSeg = Math.min(sch, ch - oy);
            for (int ox = 0; ox < cw; ox += scw) {
                int swSeg = Math.min(scw, cw - ox);
                g.blit(PANEL, x + b + ox, y + b + oy, b, b, swSeg, shSeg, 256, 256);
            }
        }
    }

    /** A recessed field in the colours of a vanilla slot (dark top-left edge, white bottom-right edge). */
    public static void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, TRACK);
        g.fill(x, y, x + w - 1, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + h - 1, 0xFF373737);
        g.fill(x + 1, y + h - 1, x + w, y + h, 0xFFFFFFFF);
        g.fill(x + w - 1, y + 1, x + w, y + h, 0xFFFFFFFF);
    }

    /** A recessed dark display for everything that needs contrast: the ritual's play field, the result's readout. */
    public static void display(GuiGraphics g, int x, int y, int w, int h) {
        inset(g, x, y, w, h);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000 | DISPLAY_FILL);
    }

    /** A vanilla button face without a widget: normal, or highlighted (as when hovered) for a held key. */
    public static void key(GuiGraphics g, int x, int y, int w, int h, boolean highlighted) {
        g.blitSprite(highlighted ? BUTTON_HIGHLIGHTED : BUTTON, x, y, w, h);
    }

    /** A vanilla-style bar: recessed track, flat fill and a one-pixel highlight on top. */
    public static void bar(GuiGraphics g, int x, int y, int w, int h, float fraction, int color) {
        inset(g, x - 1, y - 1, w + 2, h + 2);
        g.fill(x, y, x + w, y + h, 0xFF373737);
        int filled = Math.round(w * Math.max(0F, Math.min(1F, fraction)));
        if (filled > 0) {
            g.fill(x, y, x + filled, y + h, color);
            if (h > 2) g.fill(x, y, x + filled, y + 1, 0x60FFFFFF);
        }
    }

    /** The text cut to {@code width} with an ellipsis. */
    public static String clipped(Font font, Component text, int width) {
        if (font.width(text) <= width) return text.getString();
        return font.plainSubstrByWidth(text.getString(), Math.max(0, width - font.width("..."))) + "...";
    }

    private VanillaGui() {}
}
