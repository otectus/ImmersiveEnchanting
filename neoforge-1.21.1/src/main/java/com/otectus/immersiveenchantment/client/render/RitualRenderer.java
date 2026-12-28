package com.otectus.immersiveenchantment.client.render;

import com.mojang.math.Axis;
import com.otectus.immersiveenchantment.client.render.table.CostRow;
import com.otectus.immersiveenchantment.client.ClientRitual;
import com.otectus.immersiveenchantment.client.ResultView;
import com.otectus.immersiveenchantment.client.RitualKeyMappings;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.ritual.DifficultyTier;
import com.otectus.immersiveenchantment.ritual.Judgement;
import com.otectus.immersiveenchanting.ritual.OutcomeBand;
import com.otectus.immersiveenchantment.ritual.RitualEvent;
import com.otectus.immersiveenchantment.ritual.RitualPattern;
import org.jetbrains.annotations.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.ArrayList;
import net.minecraft.util.FormattedCharSequence;

/** Draws the ritual, its result and its messages over whatever screen is open. Render thread only. */
public final class RitualRenderer {
    private static final VectorBatch BATCH = new VectorBatch();
    private static final ResourceLocation ALT_FONT = ResourceLocation.withDefaultNamespace("alt");
    private static final String GLYPHS = "abcdefghijklmnopqrstuvwxyz";
    private static final float Z = 450;
    private static final int CONTROL_BORDER = 0xFFFFFFFF;

    public static RitualLayout layout(int width, int height, int anchors) {
        if (com.otectus.immersiveenchantment.client.table.TableFocus.emergencyLinearFallback()) {
            return new LaneLayout(width, height, anchors);
        }
        return ClientConfig.layout() == ClientConfig.RitualLayout.CLASSIC_LANES
                ? new LaneLayout(width, height, anchors) : new RadialLayout(width, height, anchors);
    }

    // ---- the ritual -----------------------------------------------------------------------------------------------

    public static void renderRitual(GuiGraphics g, ClientRitual r, int w, int h, boolean awaiting) {
        Font font = Minecraft.getInstance().font;
        long now = r.nowMs();
        RitualPattern pattern = r.pattern;
        Palette.Theme theme = Palette.theme(r.theme);
        boolean reduced = ClientConfig.get(ClientConfig.REDUCED_MOTION);
        int viewportWidth = w, viewportHeight = h;
        w = 440;
        h = 320;
        RitualLayout layout = layout(w, h, pattern.anchors());
        double beatPhase = frac(now / pattern.beatMs());
        boolean countIn = now < pattern.countInMs();
        float stability = (float) Math.min(1.0, r.engine.combo() / 16.0) * 0.6f + (float) r.resonance * 0.4f;

        g.pose().pushPose();
        g.pose().translate(0, 0, Z);
        dim(g, viewportWidth, viewportHeight);
        fit(g, viewportWidth, viewportHeight, w, h);
        // A vanilla container panel: title block above, the runes in a dark display, the status line below.
        VanillaGui.panel(g, 0, 0, w, h);
        VanillaGui.display(g, 8, 46, w - 16, h - 84);
        if (ClientConfig.get(ClientConfig.SCREEN_SHAKE) && !reduced && now - r.lastMissAtMs < 120) {
            float s = (float) (1.5 * (1 - (now - r.lastMissAtMs) / 120.0));
            g.pose().translate(((now / 16) % 2 == 0 ? s : -s), ((now / 24) % 2 == 0 ? -s * 0.6f : s * 0.6f), 0);
        }

        VectorBatch b = BATCH.begin(g);
        layout.backdrop(b, theme, stability, now, countIn, beatPhase, reduced);
        float cracked = now - r.lastMissAtMs < 450 ? ((now / 70) % 2 == 0 ? 1f : 0.35f) : 0f;
        layout.resonance(b, theme, r.resonance, cracked);
        if (!awaiting) playfield(b, r, layout, now);
        b.end();

        g.pose().translate(0, 0, 1);
        if (layout.radial()) glyphRing(g, font, layout, theme, now, stability, reduced);
        if (!awaiting) {
            keyLabels(g, font, r, layout);
            judgementLabels(g, font, r, layout, now, w);
        }
        hud(g, font, r, layout, theme, now, w, h, awaiting);
        g.pose().popPose();
    }

    /** Opaque wells interrupt the timing line. Rims are always drawn after notes, even at exact contact. */
    public static void playfield(VectorBatch b, ClientRitual r, RitualLayout layout, long now) {
        float radius = layout.runeRadius();
        for (int lane = 0; lane < r.pattern.anchors(); lane++) {
            float[] a = layout.anchor(lane);
            RuneGlyphs.filled(b, lane, a[0], a[1], radius * 1.19f, 0xFF18101D);
        }
        runes(b, r, layout, now);
        for (int lane = 0; lane < r.pattern.anchors(); lane++) {
            float[] a = layout.anchor(lane);
            int color = Palette.lane(lane) | 0xFF000000;
            float stroke = Math.max(1.45f, radius * 0.16f);
            RuneGlyphs.outline(b, lane, a[0], a[1], radius, stroke + 1.25f, 0xFF18101D);
            RuneGlyphs.outline(b, lane, a[0], a[1], radius, stroke, color);
            if (r.isDown(lane)) b.rect(a[0] - 4, a[1] + radius + 3, a[0] + 4, a[1] + radius + 4, color);
        }
        effects(b, r, layout, now);
    }

    private static void runes(VectorBatch b, ClientRitual r, RitualLayout layout, long now) {
        double approach = r.approachMs();
        float rr = layout.runeRadius() * 0.64f;
        double late = r.params.grazeMs() / approach;
        for (RitualEvent e : r.pattern.events()) {
            double head = 1 - (e.timeMs() - now) / approach;
            if (head < 0) break;
            int i = e.index();
            if (r.engine.judgementOf(i) != null) continue;
            float fadeIn = (float) Math.min(1.0, head * 5.0);
            float fadeLate = head > 1 && !r.engine.isHolding(i) ? (float) Math.max(0.0, 1.0 - (head - 1) / late) : 1f;
            float alpha = Math.max(0f, fadeIn * fadeLate);
            // Keep late notes in their own well through the existing graze window.
            head = Math.min(1, head);
            switch (e.type()) {
                case TAP -> rune(b, layout, e.laneA(), head, rr, alpha, false);
                case CHORD -> {
                    int pressed = r.engine.chordPresses(i);
                    layout.chordLink(b, e.laneA(), e.laneB(), Math.min(head, 1.0), rr * 0.45f, Palette.withAlpha(0xFFFFFF, 0.5f * alpha));
                    rune(b, layout, e.laneA(), (pressed & 1) != 0 ? 1.0 : head, rr, alpha, (pressed & 1) != 0);
                    rune(b, layout, e.laneB(), (pressed & 2) != 0 ? 1.0 : head, rr, alpha, (pressed & 2) != 0);
                }
                case HOLD -> {
                    boolean holding = r.engine.isHolding(i);
                    double headP = holding ? 1.0 : head;
                    double tailP = Math.max(0.0, Math.min(headP, 1 - (e.endMs() - now) / approach));
                    float[] hp = layout.point(e.laneA(), headP), tp = layout.point(e.laneA(), tailP);
                    int color = Palette.lane(e.laneA());
                    float pulse = holding && !ClientConfig.get(ClientConfig.REDUCED_MOTION) ? 0.25f + 0.2f * (float) Math.sin(now / 70.0) : 0f;
                    b.line(tp[0], tp[1], hp[0], hp[1], rr * 1.15f, Palette.withAlpha(color, (0.32f + pulse) * alpha));
                    b.line(tp[0], tp[1], hp[0], hp[1], rr * 0.35f, Palette.withAlpha(0xFFFFFF, (0.35f + pulse) * alpha));
                    b.disc(tp[0], tp[1], rr * 0.55f, Palette.withAlpha(color, 0.85f * alpha));
                    rune(b, layout, e.laneA(), headP, rr, alpha, holding);
                }
            }
        }
    }

    private static void rune(VectorBatch b, RitualLayout layout, int lane, double p, float rr, float alpha, boolean locked) {
        if (alpha <= 0.01f) return;
        float[] pos = layout.point(lane, p);
        int color = Palette.lane(lane);
        boolean contrast = ClientConfig.get(ClientConfig.HIGH_CONTRAST_RUNES);
        RuneGlyphs.filled(b, lane, pos[0], pos[1], rr * 1.22f, Palette.withAlpha(0x180D1C, alpha));
        RuneGlyphs.rune(b, lane, pos[0], pos[1], rr, Palette.withAlpha(color, alpha),
                Palette.withAlpha(locked || contrast ? 0xFFFFFF : Palette.mix(color, 0xFFFFFF, 0.5f), alpha), 0.8f);
    }

    private static void effects(VectorBatch b, ClientRitual r, RitualLayout layout, long now) {
        float rr = layout.runeRadius();
        for (ClientRitual.Flash f : r.flashes) {
            long age = now - f.atMs();
            int duration = switch (f.judgement()) {
                case PERFECT -> 130;
                case GOOD -> 115;
                case GRAZE -> 145;
                case MISS -> 165;
            };
            if (age < 0 || age >= duration) continue;
            float[] a = layout.anchor(f.lane());
            float x = a[0], y = a[1];
            int color = gradeColor(f.judgement());
            switch (f.judgement()) {
                case PERFECT -> {
                    RuneGlyphs.outline(b, f.lane(), x, y, rr * 0.80f, 1, 0xFFFFF8DF);
                    for (int d : new int[]{-1, 1}) {
                        b.line(x + d * rr * 1.14f, y, x + d * rr * 1.44f, y, 1.25f, color);
                        b.line(x, y + d * rr * 1.14f, x, y + d * rr * 1.44f, 1.25f, color);
                    }
                }
                case GOOD -> RuneGlyphs.outline(b, f.lane(), x, y, rr, 2.1f, color);
                case GRAZE -> {
                    for (int k = 0; k < 4; k++) b.ring(x, y, rr, rr + 1.5f, k * 1.57f, k * 1.57f + 1, color, 6);
                }
                case MISS -> {
                    y += rr + 3;
                    b.line(x - 2, y - 2, x + 2, y + 2, 1.5f, color);
                    b.line(x - 2, y + 2, x + 2, y - 2, 1.5f, color);
                }
            }
        }
    }

    private static void glyphRing(GuiGraphics g, Font font, RitualLayout layout, Palette.Theme theme, long now, float stability, boolean reduced) {
        float[] c = layout.center(), a = layout.anchor(0);
        float radius = (float) Math.hypot(a[0] - c[0], a[1] - c[1]) * 1.3f;
        int count = 28;
        float spin = reduced ? 0 : now / 14000f * (float) (Math.PI * 2);
        int color = Palette.text(theme.glyph(), 0.12f + 0.3f * stability);
        for (int i = 0; i < count; i++) {
            float angle = spin + (float) (Math.PI * 2 * i / count);
            Component glyph = Component.literal(String.valueOf(GLYPHS.charAt((i * 7) % GLYPHS.length()))).withStyle(Style.EMPTY.withFont(ALT_FONT));
            g.pose().pushPose();
            g.pose().translate(c[0] + Math.cos(angle) * radius, c[1] + Math.sin(angle) * radius, 0);
            g.pose().mulPose(Axis.ZP.rotation(angle + (float) (Math.PI / 2)));
            g.drawString(font, glyph, -font.width(glyph) / 2, -4, color, false);
            g.pose().popPose();
        }
    }

    public static void keyLabels(GuiGraphics g, Font font, ClientRitual r, RitualLayout layout) {
        for (int lane = 0; lane < r.pattern.anchors(); lane++) {
            float[] p = layout.keyLabel(lane);
            Component key = RitualKeyMappings.label(lane, r.pattern.anchors());
            int cap = layout instanceof LaneLayout l ? l.keyWidth(font.width(key)) : Math.min(36, Math.max(18, font.width(key) + 8));
            int x = Math.round(p[0]), y = Math.round(p[1]);
            boolean down = r.isDown(lane);
            String shortKey = key.getString();
            if (font.width(shortKey) > cap - 5) {
                var input = RitualKeyMappings.bindings(r.pattern.anchors())[lane].getKey();
                String alias = "immersive_enchanting.short." + input.getName();
                if (net.minecraft.client.resources.language.I18n.exists(alias)) {
                    shortKey = net.minecraft.client.resources.language.I18n.get(alias);
                } else if (input.getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE) {
                    shortKey = Component.translatable("immersive_enchanting.short.mouse", input.getValue() + 1).getString();
                } else {
                    // Keep distinguishing word initials and keypad numbers. Never display a cropped word tail.
                    StringBuilder initials = new StringBuilder();
                    for (String word : shortKey.split(" +")) {
                        if (!word.isEmpty()) initials.appendCodePoint(word.codePointAt(0));
                    }
                    if (initials.length() > 1) shortKey = initials.toString();
                }
                shortKey = font.plainSubstrByWidth(shortKey, cap - 4);
            }
            g.fill(x - cap / 2, y - 8, x + cap / 2, y + 8, down ? 0xFF483446 : 0xFF211925);
            g.renderOutline(x - cap / 2, y - 8, cap, 16, CONTROL_BORDER);
            g.drawString(font, shortKey, x - font.width(shortKey) / 2, y - 4 + (down ? 1 : 0), 0xFFF7E9C5, false);
        }
    }

    private static int gradeColor(Judgement j) {
        return switch (j) {
            case PERFECT -> 0xFFFFD676;
            case GOOD -> 0xFFF7E9C5;
            case GRAZE -> 0xFFFFAD48;
            case MISS -> 0xFFFF9387;
        };
    }

    public static void judgementLabels(GuiGraphics g, Font font, ClientRitual r, RitualLayout layout, long now, int w) {
        if (!ClientConfig.get(ClientConfig.SHOW_TIMING_LABELS) || r.labels.isEmpty()) return;
        var last = r.labels.get(r.labels.size() - 1);
        if (now - last.atMs() > 320 || now < last.atMs()) return;
        float[] edge = layout.anchor(r.pattern.anchors() - 1);
        int x = layout.radial() ? w - 99 : Math.round(edge[0] + layout.runeRadius() * 2 + 6);
        int y = layout.radial() ? Math.round(layout.center()[1] + 32) : Math.round(edge[1]) - 7;
        // A partial chord scores one event but each side has its own visual judgement.
        int rows = 0;
        for (int lane = 0; lane < r.pattern.anchors(); lane++) {
            for (ClientRitual.Label label : r.labels) {
                if (label.atMs() != last.atMs() || label.lane() != lane) continue;
                Component text = Component.translatable("immersive_enchanting.judgement." + label.judgement().id());
                int width = Math.min(w - x - 3, font.width(text) + 21);
                if (width < 38) { x = 4; y = 44; width = font.width(text) + 21; }
                int top = y + 16 * rows++;
                g.fill(x, top, x + width, top + 15, 0xFF211925);
                g.renderOutline(x, top, width, 15, CONTROL_BORDER);
                VectorBatch b = BATCH.begin(g);
                RuneGlyphs.filled(b, lane, x + 8, top + 7.5f, 4, Palette.lane(lane) | 0xFF000000);
                b.end();
                g.drawString(font, VanillaGui.clipped(font, text, width - 18), x + 15, top + 4, gradeColor(label.judgement()), false);
            }
        }
    }

    private static void hud(GuiGraphics g, Font font, ClientRitual r, RitualLayout layout, Palette.Theme theme, long now, int w, int h,
                            boolean awaiting) {
        RitualPattern pattern = r.pattern;
        // Container title and clue at vanilla's label inset, with the ritual's progress as a bar beneath them.
        Component title = r.containerId < 0 ? Component.translatable("immersive_enchanting.practice.world_banner") : Component.translatable("immersive_enchanting.ritual.title",
                Component.translatable("immersive_enchanting.tier." + DifficultyTier.byIndex(r.params.tier()).id()));
        g.drawString(font, VanillaGui.clipped(font, title, w - 16), 8, 7, VanillaGui.LABEL, false);
        if (r.clue != null) {
            g.drawString(font, VanillaGui.clipped(font, Component.translatable("immersive_enchanting.ritual.clue", r.clue), w - 16), 8, 19,
                    VanillaGui.LABEL_DIM, false);
        }
        float progress = (float) Math.max(0, Math.min(1, (now - pattern.countInMs()) / (double) Math.max(1, pattern.endMs() - pattern.countInMs())));
        VanillaGui.bar(g, 9, 33, w - 18, 3, progress, 0xFF000000 | theme.primary());

        float[] c = layout.center();
        if (now < pattern.countInMs()) {
            if (!layout.radial()) c[1] = layout.top() - 11;
            int beatsLeft = (int) Math.ceil((pattern.countInMs() - now) / pattern.beatMs());
            Component n = Component.literal(String.valueOf(Math.max(1, beatsLeft)));
            g.pose().pushPose();
            g.pose().translate(c[0], c[1] - 9, 0);
            g.pose().scale(2.5f, 2.5f, 1f);
            g.drawString(font, n, -font.width(n) / 2, -3, 0xFFFFFFFF, true);
            g.pose().popPose();
        } else if (awaiting) {
            g.drawCenteredString(font, Component.translatable("immersive_enchanting.ritual.binding"), Math.round(c[0]), Math.round(c[1] - 4), 0xFFFFFFFF);
        }

        int bottom = h - 31;
        MutableComponent status = Component.empty();
        if (r.engine.combo() >= 2) status.append(Component.translatable("immersive_enchanting.ritual.combo", r.engine.combo()));
        if (ClientConfig.get(ClientConfig.SHOW_NUMERIC_SCORE) && r.engine.judgedCount() > 0) {
            if (r.engine.combo() >= 2) status.append("   ");
            status.append(Component.translatable("immersive_enchanting.ritual.accuracy", Math.round(r.engine.runningAccuracy())));
        }
        centered(g, font, status, w / 2, bottom, VanillaGui.LABEL);
        if (r.escArmedUntilMs > now) {
            centered(g, font, Component.translatable(r.containerId < 0 ? "immersive_enchanting.practice.exit" : "immersive_enchanting.ritual.abandon_confirm"), w / 2, bottom + 11, VanillaGui.LABEL_WARNING);
        } else if (r.containerId >= 0 && now < pattern.countInMs()) {
            centered(g, font, Component.translatable("immersive_enchanting.ritual.cancel_hint"), w / 2, bottom + 11, VanillaGui.LABEL_DIM);
        }
    }

    // ---- result ---------------------------------------------------------------------------------------------------

    public static void renderResult(GuiGraphics g, ResultView view, int w, int h) {
        Font font = Minecraft.getInstance().font;
        boolean scores = ClientConfig.get(ClientConfig.SHOW_NUMERIC_SCORE) && !view.abandoned();
        int panelW = 320;
        Component subtitle = view.practice() ? Component.translatable("immersive_enchanting.result.practice")
                : view.abandoned() ? Component.translatable("immersive_enchanting.result.abandoned")
                : Component.translatable("immersive_enchanting.result." + view.band().id() + ".description");
        List<FormattedCharSequence> subtitleLines = font.split(subtitle, panelW - 58);
        List<Component> details = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        if (scores) {
            details.add(Component.translatable("immersive_enchanting.result.score", (int) Math.floor(view.score()),
                    Math.round(view.accuracy()), view.longestCombo()));
            colors.add(VanillaGui.DISPLAY_TEXT);
            details.add(Component.translatable("immersive_enchanting.result.counts", view.perfect(), view.good(), view.graze(), view.miss()));
            colors.add(VanillaGui.DISPLAY_TEXT_DIM);
        }
        for (ResultView.Line line : view.lines()) {
            details.add(switch (line.fate()) {
                case KEPT -> Component.translatable("immersive_enchanting.result.kept", line.name());
                case WEAKENED -> Component.translatable("immersive_enchanting.result.weakened", line.name(),
                        Component.translatable("enchantment.level." + line.toLevel()));
                case LOST -> Component.translatable("immersive_enchanting.result.lost", line.name());
            });
            colors.add(switch (line.fate()) {
                case KEPT -> 0xFFB6F2C0;
                case WEAKENED -> 0xFFF2DDA0;
                case LOST -> 0xFFF2A8A8;
            });
        }
        if (view.seedAdvanced()) {
            details.add(Component.translatable("immersive_enchanting.result.seed_advanced"));
            colors.add(VanillaGui.DISPLAY_TEXT);
        }
        List<List<FormattedCharSequence>> rows = details.stream().map(c -> font.split(c, panelW - 32)).toList();
        int bodyY = 34 + subtitleLines.size() * 11;
        // The readout keeps the same 5 px margin below its last line as above its first.
        int footerY = bodyY + rows.stream().mapToInt(row -> row.size() * 11 + 4).sum() + (view.practice() ? 4 : 28);
        Component footer = Component.translatable(view.practice() ? "immersive_enchanting.result.practice_continue" : "immersive_enchanting.result.continue");
        List<FormattedCharSequence> footerLines = font.split(footer, panelW - 32);
        int panelH = footerY + footerLines.size() * 11 + 12;
        int accent = bandColor(view.band());
        g.pose().pushPose();
        g.pose().translate(0, 0, Z);
        dim(g, w, h);
        fit(g, w, h, panelW, panelH);
        // The band's sigil and the readout keep their colours in dark displays; the headings are vanilla labels.
        VanillaGui.panel(g, 0, 0, panelW, panelH);
        VanillaGui.display(g, 10, 9, 28, 28);
        VanillaGui.display(g, 10, bodyY - 2, panelW - 20, footerY - bodyY + 1);
        VectorBatch b = BATCH.begin(g);
        emblem(b, view.band(), 24, 23, 11, accent, view.ageMs());
        b.end();
        g.pose().translate(0, 0, 1);
        Component title = Component.translatable("immersive_enchanting.result." + view.band().id());
        g.drawString(font, VanillaGui.clipped(font, title, panelW - 58), 44, 12, VanillaGui.LABEL, false);
        for (int i = 0; i < subtitleLines.size(); i++) g.drawString(font, subtitleLines.get(i), 44, 25 + i * 11, VanillaGui.LABEL_DIM, false);
        int y = bodyY + 4;
        for (int i = 0; i < rows.size(); i++) {
            for (FormattedCharSequence line : rows.get(i)) {
                g.drawString(font, line, 16, y, colors.get(i), false);
                y += 11;
            }
            y += 4;
        }
        if (!view.practice()) {
            g.drawString(font, Component.translatable("immersive_enchanting.grimoire.spent"), 16, y + 4, VanillaGui.DISPLAY_TEXT, false);
            CostRow.spent(view).draw(g, font, panelW / 2, y, panelW - 100, false);
        }
        for (int i = 0; i < footerLines.size(); i++) centered(g, font, footerLines.get(i), panelW / 2, footerY + 5 + i * 11, VanillaGui.LABEL_DIM);
        g.pose().popPose();
    }

    /** A small sigil whose completeness mirrors the band, so the result reads without its color. */
    private static void emblem(VectorBatch b, OutcomeBand band, float cx, float cy, float r, int color, long ageMs) {
        float grow = ClientConfig.get(ClientConfig.REDUCED_MOTION) ? 1 : Math.min(1f, ageMs / 400f);
        int c = Palette.withAlpha(color, 0.95f);
        float full = (float) (Math.PI * 2);
        switch (band) {
            case PERFECT -> {
                b.circle(cx, cy, r, 2f, c);
                b.circle(cx, cy, r * 0.62f, 1.2f, c);
                RuneGlyphs.filled(b, 3, cx, cy, r * 0.5f * grow, c);
            }
            case STABLE -> {
                b.circle(cx, cy, r, 2f, c);
                b.disc(cx, cy, r * 0.28f * grow, c);
            }
            case FRAYED -> {
                for (int i = 0; i < 6; i++) b.ring(cx, cy, r - 1, r + 1, full * i / 6f, full * i / 6f + full / 6f * 0.72f, c, 6);
                b.disc(cx, cy, r * 0.22f, c);
            }
            case WEAK -> {
                for (int i = 0; i < 4; i++) b.ring(cx, cy, r - 1, r + 1, full * i / 4f, full * i / 4f + full / 4f * 0.4f, c, 4);
            }
            case FAILED -> {
                b.ring(cx, cy, r - 1, r + 1, 0.3f, full * 0.42f, c, 10);
                b.ring(cx, cy, r - 1, r + 1, full * 0.55f, full * 0.9f, c, 10);
            }
            case SHATTERED -> {
                for (int i = 0; i < 5; i++) {
                    double a = i * 1.26 + 0.3;
                    float d = r * (0.5f + 0.5f * grow);
                    RuneGlyphs.filled(b, 1, cx + (float) Math.cos(a) * d, cy + (float) Math.sin(a) * d, r * 0.22f, c);
                }
            }
        }
    }

    private static int bandColor(OutcomeBand band) {
        return switch (band) {
            case PERFECT -> 0xFFD76E;
            case STABLE -> 0x8FE3A6;
            case FRAYED -> 0xE8C07A;
            case WEAK -> 0xD9A06A;
            case FAILED -> 0xC98A8A;
            case SHATTERED -> 0xB07A9A;
        };
    }

    // ---- small overlays -------------------------------------------------------------------------------------------

    /** "Preparing the ritual..." while waiting for the server. */
    public static void renderPending(GuiGraphics g, int w, int h) {
        g.pose().pushPose();
        g.pose().translate(0, 0, Z);
        dim(g, w, h);
        fit(g, w, h, 280, 58);
        VanillaGui.panel(g, 0, 0, 280, 58);
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> lines = font.split(Component.translatable("immersive_enchanting.ritual.preparing"), 252);
        for (int i = 0; i < lines.size(); i++) centered(g, font, lines.get(i), 140, 20 + i * 11, VanillaGui.LABEL);
        g.pose().popPose();
    }

    /** A message on the player's text background (as chat and the other Immersive workshops' notices use), white text. */
    public static void renderToast(GuiGraphics g, Component message, int w, float alpha) {
        if (alpha <= 0F) return;
        Font font = Minecraft.getInstance().font;
        int tw = Math.min(w - 40, font.width(message));
        List<FormattedCharSequence> lines = font.split(message, tw);
        int x = (w - tw) / 2 - 8, bottom = 20 + lines.size() * 11;
        int background = Minecraft.getInstance().options.getBackgroundColor(0.5F);
        int backgroundAlpha = Math.round(((background >>> 24) & 0xFF) * Math.min(1F, alpha));
        g.pose().pushPose();
        g.pose().translate(0, 0, Z + 10);
        g.fill(x, 8, x + tw + 16, bottom, (backgroundAlpha << 24) | (background & 0xFFFFFF));
        for (int i = 0; i < lines.size(); i++) g.drawCenteredString(font, lines.get(i), w / 2, 14 + i * 11, Palette.text(0xFFFFFF, alpha));
        g.pose().popPose();
    }

    /** Six-step complexity gauge in the margin right of each enchanting offer (tier 0 = one step). */
    public static void renderOfferGauge(GuiGraphics g, int left, int top, byte[] tiers) {
        renderOfferGauge(g, left, top, tiers, null);
    }

    /**
     * As above; a locked offer (refused by a mod for this player) draws its gauge dimmed instead of in gold. Lit steps
     * take the gold of the tooltip's ritual line, unlit ones the grey of an empty slot on the table's panel.
     */
    public static void renderOfferGauge(GuiGraphics g, int left, int top, byte[] tiers, boolean @Nullable [] locked) {
        for (int offer = 0; offer < 3 && offer < tiers.length; offer++) {
            int tier = tiers[offer];
            if (tier < 0) continue;
            boolean isLocked = locked != null && offer < locked.length && locked[offer];
            int lit = isLocked ? VanillaGui.LABEL_DIM : VanillaGui.GOLD;
            int x = left + 169, y = top + 14 + 19 * offer + 1;
            for (int s = 0; s < 6; s++) {
                int sy = y + 15 - s * 3;
                g.fill(x, sy, x + 3, sy + 2, s <= tier ? lit : VanillaGui.TRACK);
            }
        }
    }

    private static void fit(GuiGraphics g, int w, int h, int panelW, int panelH) {
        float scale = Math.min(1F, Math.min((w - 16F) / panelW, (h - 16F) / panelH));
        scale = Math.max(0.1F, scale);
        g.pose().translate((w - panelW * scale) / 2F, (h - panelH * scale) / 2F, 0);
        g.pose().scale(scale, scale, 1F);
    }

    private static void dim(GuiGraphics g, int w, int h) {
        float dim = (float) ClientConfig.get(ClientConfig.BACKGROUND_DIM);
        if (dim > 0.001f) g.fill(0, 0, w, h, Palette.withAlpha(0x101010, dim)); // vanilla's screen background tone
        g.flush();
    }

    /** Centred text without a shadow, as vanilla draws labels on its light panels. */
    private static void centered(GuiGraphics g, Font font, Component text, int centerX, int y, int color) {
        g.drawString(font, text, centerX - font.width(text) / 2, y, color, false);
    }

    private static void centered(GuiGraphics g, Font font, FormattedCharSequence text, int centerX, int y, int color) {
        g.drawString(font, text, centerX - font.width(text) / 2, y, color, false);
    }

    private static double frac(double v) {
        return v - Math.floor(v);
    }

    private RitualRenderer() {}
}
