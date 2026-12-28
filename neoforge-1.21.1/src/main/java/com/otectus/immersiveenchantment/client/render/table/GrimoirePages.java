package com.otectus.immersiveenchantment.client.render.table;

import com.otectus.immersiveenchantment.client.ClientRitual;
import com.otectus.immersiveenchantment.client.ResultView;
import com.otectus.immersiveenchantment.client.table.TableFocus;
import com.otectus.immersiveenchantment.client.table.TableFocus.PickPart;
import com.otectus.immersiveenchantment.client.table.TableFocus.Stage;
import com.otectus.immersiveenchantment.client.table.TableInput;
import com.otectus.immersiveenchantment.client.table.TableProjector;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C.ActionKind;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C.OfferEntry;
import com.otectus.immersiveenchantment.ritual.DifficultyTier;
import com.otectus.immersiveenchantment.table.TableFrame;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import com.otectus.immersiveenchantment.enchanting.EnchantmentSupport;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/** Diegetic content for the physical grimoire and its expanded reading view. */
public final class GrimoirePages {
    private static final int INK = 0xFF382719;
    private static final int MUTED_INK = 0xFF714614;
    private static final int PARCHMENT = 0xFFF0DDB2;
    private static final String KEY = "immersive_enchanting.grimoire.";
    private static final int GOLD = 0xFFB88624;
    private static final int RED = 0xFF883332;
    private static final int GREEN = 0xFF385C32;
    private static final int READ_Z = 210;
    private static final int TEXT_WIDTH = BookPageLayout.CANVAS.rightPage().width() - 8;

    @Nullable private static BookPageLayout.Transform lastLayout;

    public static void render(GuiGraphics g, Font font, int width, int height, int mouseX, int mouseY) {
        TablePageUpdateS2C page = TableFocus.page();
        ResultView receipt = TableFocus.stage() == Stage.READING ? TableFocus.activeReceipt() : null;
        boolean expanded = TableFocus.pageMagnified() && receipt == null;
        var physical = expanded ? BookPageLayout.expanded(width, height) : projectedLayout();
        lastLayout = null;
        if (physical == null) return;
        var transform = new BookPageLayout.Transform(physical.book());
        if (expanded) drawExpandedPaper(g, physical);
        g.pose().pushPose();
        try {
            g.pose().translate(physical.book().centerX(), physical.book().centerY(), expanded ? READ_Z + 1 : 0);
            g.pose().scale(transform.sx(), transform.sy(), 1);
            if (!expanded) {
                // Previously spawned shelf particles can survive the camera move. Shield the writing area only.
                g.fill(-100, -52, -10, 52, 0xCFF0DDB2);
                g.fill(10, -52, 100, 52, 0xCFF0DDB2);
            }
            if (receipt != null) drawReceipt(g, font, receipt);
            else drawOffers(g, font, page, transform.localX(mouseX), transform.localY(mouseY));
        } finally {
            g.pose().popPose();
        }
        if (receipt != null) {
            drawReceiptActions(g, font, physical, receipt, width, height);
            return;
        }
        if (page == null) return;
        lastLayout = transform;
        OfferEntry selected = TableFocus.selectedOfferEntry();
        if (selected != null) {
            Component risk = disclosure(page, selected);
            if (risk != null) strip(g, font, risk, width, physical.book().bottom() + 10);
        }
        PickPart hover = TableFocus.hoveredPart();
        int index = hover.offerIndex();
        Component detail = null;
        if (hover == PickPart.SOCKETS) {
            detail = Component.translatable(KEY + "fuel", page.fuelName(), page.fuelCount())
                    .append(" ").append(Component.translatable(KEY + "fuel_help"));
        } else if (hover == PickPart.EXTRA_ACTION && !page.extraActions().isEmpty()) {
            var action = page.extraActions().get(0);
            detail = action.label().copy().append(" ").append(action.costHint());
        } else if (index >= 0 && index < page.offers().size()) {
            detail = describe(page.offers().get(index));
        } else if (selected != null && (hover == PickPart.SEAL
                || BookPageLayout.CANVAS.rightPage().contains(transform.localX(mouseX), transform.localY(mouseY)))) {
            detail = CostRow.quote(selected).description();
        }
        if (detail == null && page.stats() != null) {
            var stats = page.stats();
            detail = Component.translatable("immersive_enchanting.table.stats.apotheosis",
                    String.format("%.1f", stats.eterna()), String.format("%.0f%%", stats.quanta()),
                    String.format("%.0f%%", stats.arcana()), stats.clues());
        }
        if (detail != null) strip(g, font, detail, width, expanded ? 7 : physical.book().bottom() + 28);
    }

    private static void strip(GuiGraphics g, Font font, Component text, int width, int y) {
        int w = Math.min(width - 16, font.width(text) + 14);
        g.fill((width - w) / 2, y - 7, (width + w) / 2, y + 7, 0xFA211925);
        fit(g, font, text, width / 2, y - 4, w - 8, 0xFFF7E9C5);
    }

    private static void fit(GuiGraphics g, Font font, Component text, int cx, int y, int width, int color) {
        centered(g, font, text, cx, y + 4, width, 1, color);
    }

    private static void centered(GuiGraphics g, Font font, Component text, int cx, int cy, int width,
                                 float maxScale, int color) {
        String label = text.getString();
        int size = font.width(label);
        float scale = Math.min(maxScale, width / (float) Math.max(1, size));
        g.pose().pushPose();
        g.pose().translate(cx - size * scale / 2, cy - 4 * scale, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, label, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Keep each block on its own leaf, including while the book tilts into the playing pose. */
    static int drawRitual(GuiGraphics g, Font font, BookPageLayout.Layout pages, ClientRitual ritual,
                          boolean practice, int bottom, boolean countIn) {
        var left = pages.leftPage();
        var right = pages.rightPage();
        int height = Math.max(1, Math.min(left.bottom(), bottom) - left.y());
        int cy = left.y() + height / 2;
        int half = Math.min(left.width(), right.width()) / 2 - 3;
        if (countIn) half = Math.min(half, right.centerX() - pages.book().centerX() - 13);
        int width = Math.max(1, half * 2);
        float scale = Math.min(1, height / 52f);
        int gap = Math.round(8 * scale);
        int x = left.centerX();
        if (practice) {
            centered(g, font, Component.translatable(KEY + "practice"), x, cy - 2 * gap, width, scale, INK);
            rule(g, x, cy - gap, width / 4);
            centered(g, font, Component.translatable(KEY + "no_cost"), x, cy + 1, width, scale * 0.9f, MUTED_INK);
            centered(g, font, Component.translatable(KEY + "no_binding"), x, cy + 2 * gap, width, scale * 0.9f, MUTED_INK);
        } else {
            Component title = ritual.clue != null ? ritual.clue
                    : Component.translatable("immersive_enchanting.tier." + DifficultyTier.byIndex(ritual.params.tier()).id());
            centered(g, font, title, x, cy, width, scale, INK);
        }
        x = right.centerX();
        boolean accuracy = ClientConfig.get(ClientConfig.SHOW_NUMERIC_SCORE);
        if (accuracy) {
            metric(g, font, "accuracy", Math.round(ritual.engine.runningAccuracy()) + "%", x, cy - gap - gap / 2, width, scale);
            rule(g, x, cy, width / 4);
        }
        metric(g, font, "combo", Integer.toString(ritual.engine.combo()), x, accuracy ? cy + gap + gap / 2 : cy, width, scale);
        return cy;
    }

    private static void metric(GuiGraphics g, Font font, String key, String value, int x, int y, int width, float scale) {
        int offset = Math.round(5 * scale);
        centered(g, font, Component.translatable(KEY + key), x, y - offset, width, scale * 0.85f, MUTED_INK);
        centered(g, font, Component.literal(value), x, y + offset, width, scale, INK);
    }

    private static void rule(GuiGraphics g, int cx, int y, int halfWidth) {
        g.fill(cx - halfWidth, y, cx + halfWidth, y + 1, 0x88714614);
    }

    public static PickPart pick(double x, double y) {
        if (lastLayout == null) return PickPart.NONE;
        double guiX = lastLayout.localX(x), guiY = lastLayout.localY(y);
        var layout = BookPageLayout.CANVAS;
        for (int i = 0; i < layout.bookmarks().length; i++) {
            if (layout.bookmarks()[i].contains(guiX, guiY)) {
                return switch (i) {
                    case 0 -> PickPart.BOOKMARK_0;
                    case 1 -> PickPart.BOOKMARK_1;
                    default -> PickPart.BOOKMARK_2;
                };
            }
        }
        if (TableFocus.selectedOffer() >= 0 && layout.seal().contains(guiX, guiY)) return PickPart.SEAL;
        return PickPart.NONE;
    }

    /** Localized mouse-focus and narrator summary; never reveals hidden enchantments. */
    public static Component describe(OfferEntry entry) {
        if (entry == null || entry.action() == ActionKind.EMPTY) {
            return Component.translatable("immersive_enchanting.grimoire.offer.empty");
        }
        Component result = Component.translatable("immersive_enchanting.grimoire.offer.description",
                entry.index() + 1, clue(entry), entry.displayedRequirement(), CostRow.quote(entry).description());
        if (entry.tier() >= 0) result = result.copy().append(" ").append(tier(entry));
        var page = TableFocus.page();
        if (page != null) {
            var terms = disclosure(page, entry);
            return terms == null ? result : result.copy().append(" ").append(terms);
        }
        if (entry.action() == ActionKind.LOCKED && entry.denial() != null) {
            return result.copy().append(Component.literal(" ")).append(entry.denial().copy().withStyle(ChatFormatting.RED));
        }
        if (entry.action() == ActionKind.UNFUNDED && entry.missingReason() != null) {
            return result.copy().append(Component.literal(" ")).append(entry.missingReason().copy().withStyle(ChatFormatting.RED));
        }
        return result;
    }

    @Nullable
    static BookPageLayout.Layout projectedLayout() {
        TableFrame frame = TableFocus.frame();
        if (frame == null || !TableProjector.isValid()) return null;
        Vec3 centerWorld = frame.worldPoint(TableSceneRenderer.bookCenter());
        double tilt = Math.toRadians(TableSceneRenderer.bookTiltDegrees());
        Vec3 rightWorld = centerWorld.add(frame.worldVector(1.0, 0.0, 0.0));
        Vec3 upWorld = centerWorld.add(frame.worldVector(0.0, Math.sin(tilt), -Math.cos(tilt)));
        double[] c = TableProjector.project(centerWorld);
        double[] r = TableProjector.project(rightWorld);
        double[] u = TableProjector.project(upWorld);
        if (c == null || r == null || u == null) return null;
        return BookPageLayout.projected(c[0], c[1], r[0] - c[0], r[1] - c[1], u[0] - c[0], u[1] - c[1]);
    }

    private static void drawExpandedPaper(GuiGraphics g, BookPageLayout.Layout layout) {
        BookPageLayout.Rect b = layout.book();
        g.pose().pushPose();
        g.pose().translate(0, 0, READ_Z);
        g.fill(b.x() - 5, b.y() - 5, b.right() + 5, b.bottom() + 5, 0xD0181410);
        g.fill(b.x(), b.y(), b.right(), b.bottom(), PARCHMENT);
        g.fill(b.centerX() - 2, b.y(), b.centerX() + 2, b.bottom(), 0x887B562E);
        g.renderOutline(b.x(), b.y(), b.width(), b.height(), 0xFF8E6A36);
        g.pose().popPose();
    }

    private static Component tier(OfferEntry e) {
        return Component.translatable("immersive_enchanting.tier." + DifficultyTier.byIndex(e.tier()).id());
    }

    @Nullable public static Component disclosure(TablePageUpdateS2C page, OfferEntry e) {
        return switch (e.action()) {
            case BIND_RITUAL -> failureDisclosure(page.failureCostMode(), page.advanceSeedOnFailure());
            case DIRECT_BYPASS -> Component.translatable("immersive_enchanting.table.inspect.direct_notice");
            case LOCKED -> e.denial();
            case UNFUNDED -> {
                int deficit = e.fuelCost() - page.fuelCount();
                if (deficit <= 0) yield e.missingReason();
                var reason = Component.translatable("immersive_enchanting.cost.short", deficit, page.fuelName());
                var player = Minecraft.getInstance().player;
                if (player != null && player.experienceLevel < e.displayedRequirement())
                    reason.append(" · ").append(Component.translatable(KEY + "requires", e.displayedRequirement()));
                yield reason;
            }
            default -> null;
        };
    }

    private static void drawOffers(GuiGraphics g, Font f, TablePageUpdateS2C page, double mx, double my) {
        var layout = BookPageLayout.CANVAS;
        int left = layout.leftPage().centerX(), right = layout.rightPage().centerX();
        if (page == null) {
            fit(g, f, CostRow.pending().description(), right, -4, TEXT_WIDTH, INK);
            return;
        }
        if (!page.targetPresent()) {
            fit(g, f, Component.translatable(KEY + "place"), left, -13, TEXT_WIDTH, INK);
            rule(g, left, 0, 20);
            fit(g, f, Minecraft.getInstance().options.keyUse.getTranslatedKeyMessage(), left, 5, TEXT_WIDTH, MUTED_INK);
            fit(g, f, page.fuelName(), right, -13, TEXT_WIDTH, INK);
            rule(g, right, 0, 20);
            fit(g, f, Component.translatable(KEY + "seated", page.fuelCount()), right, 5, TEXT_WIDTH, MUTED_INK);
            return;
        }
        boolean available = false;
        for (int i = 0; i < 3; i++) {
            var row = layout.bookmarks()[i];
            OfferEntry e = i < page.offers().size() ? page.offers().get(i) : null;
            boolean selected = TableFocus.selectedOffer() == i;
            int x = row.x() + 15, end = row.right() - 4;
            int middle = (x + end) / 2, y = row.centerY();
            if (selected) {
                g.fill(row.x(), row.y(), row.right(), row.bottom(), 0x66FFD374);
                g.fill(row.x(), row.y(), row.x() + 3, row.bottom(), GOLD);
            }
            if (TableFocus.keyboardFocus().offerIndex() == i)
                g.renderOutline(row.x(), row.y(), row.width(), row.height(), 0xFF255E78);
            if (row.contains(mx, my)) g.fill(x, row.bottom() - 2, row.right() - 3, row.bottom() - 1, MUTED_INK);
            fit(g, f, Component.literal(Integer.toString(i + 1)), row.x() + 9, y - 4, 8, MUTED_INK);
            if (e == null || e.action() == ActionKind.EMPTY) {
                fit(g, f, Component.translatable(KEY + "offer.empty"), middle, y - 4, end - x, MUTED_INK);
                continue;
            }
            available = true;
            fit(g, f, clue(e), middle, y - 10, end - x, INK);
            fit(g, f, Component.translatable(KEY + "level", e.displayedRequirement()), e.tier() < 0 ? middle : x + 20, y + 1, 40, MUTED_INK);
            if (e.tier() >= 0) drawPips(g, end, y + 3, e.tier());
        }
        OfferEntry e = TableFocus.selectedOfferEntry();
        if (e == null) {
            if (available) {
                var hint = f.split(Component.translatable(KEY + "choose_hint"), TEXT_WIDTH);
                int heading = -8 - hint.size() * 6;
                fit(g, f, Component.translatable(KEY + "choose_offer"), right, heading, TEXT_WIDTH, INK);
                rule(g, right, heading + 12, 20);
                drawLines(g, f, hint, right, heading + 18, MUTED_INK);
            } else drawWrappedCentered(g, f, page.targetExplanation() != null ? page.targetExplanation()
                    : Component.translatable(KEY + "offer.empty"), right, 0, TEXT_WIDTH, RED);
            return;
        }

        CostRow cost = CostRow.quote(e);
        var amounts = cost.layout(f, layout.rightPage().width());
        boolean stacked = amounts.measure().stacked();
        fit(g, f, clue(e), right, stacked ? -46 : -40, TEXT_WIDTH, INK);
        boolean low = Minecraft.getInstance().player != null && Minecraft.getInstance().player.experienceLevel < e.displayedRequirement()
                && e.action() == ActionKind.UNFUNDED;
        fit(g, f, Component.translatable(KEY + "requires", e.displayedRequirement()), right, stacked ? -35 : -27, TEXT_WIDTH, low ? RED : GREEN);
        int costBottom = cost.draw(g, f, right, stacked ? -25 : -16, amounts, true);
        if (e.tier() >= 0) fit(g, f, tier(e), right, costBottom + (stacked ? 1 : 4), TEXT_WIDTH, MUTED_INK);
        var seal = layout.seal();
        boolean enabled = e.action() == ActionKind.BIND_RITUAL || e.action() == ActionKind.DIRECT_BYPASS;
        String key = switch (e.action()) {
            case BIND_RITUAL -> "seal";
            case DIRECT_BYPASS -> "direct";
            case LOCKED -> "locked";
            default -> "unfunded";
        };
        g.fill(seal.x(), seal.y(), seal.right(), seal.bottom(), enabled ? (seal.contains(mx,my) ? 0xFFFFDC84 : 0xFFE4B95B) : 0xFFE9C2A2);
        g.renderOutline(seal.x(), seal.y(), seal.width(), seal.height(),
                TableFocus.keyboardFocus() == PickPart.SEAL ? 0xFF255E78 : enabled ? MUTED_INK : RED);
        fit(g, f, Component.translatable(KEY + key), seal.centerX(), seal.centerY() - 4, seal.width() - 10, enabled ? INK : RED);
    }

    private static void drawReceipt(GuiGraphics g, Font font, ResultView view) {
        var layout = BookPageLayout.CANVAS;
        int left = layout.leftPage().centerX();
        var right = layout.rightPage();
        Component title = Component.translatable(view.practice() ? "immersive_enchanting.practice.title"
                : "immersive_enchanting.result." + view.band().id());
        CostRow cost = CostRow.spent(view);
        var amounts = cost.layout(font, layout.leftPage().width());
        boolean stacked = !view.practice() && amounts.measure().stacked();
        boolean overflow = view.lines().size() > 3;
        int step = stacked ? 9 : 10;
        int titleY = view.practice() ? -26 : stacked ? -48 : -43;
        fit(g, font, title, left, titleY, TEXT_WIDTH, view.band().isFailure() ? RED : INK);
        int first = titleY + (stacked ? 10 : 12);
        int scroll = Math.min(TableFocus.receiptScroll(), Math.max(0, view.lines().size() - 3));
        for (int i = scroll; i < Math.min(view.lines().size(), scroll + 3); i++) {
            var line = view.lines().get(i);
            Component text = switch (line.fate()) {
                case KEPT -> Component.literal("✓ ").append(line.name());
                case WEAKENED -> Component.translatable(KEY + "partial", line.name(), Component.translatable("enchantment.level." + line.toLevel()));
                case LOST -> Component.translatable(KEY + "lost", line.name());
            };
            fit(g, font, text, left, first + (i - scroll) * step, TEXT_WIDTH, line.fate() == ResultView.Fate.LOST ? RED : GREEN);
        }
        if (overflow) fit(g, font, Component.translatable(KEY + "scroll", scroll + 1, view.lines().size()),
                left, first + 3 * step, TEXT_WIDTH, MUTED_INK);
        if (view.practice()) {
            rule(g, left, -6, 20);
            fit(g, font, Component.translatable(KEY + "no_cost"), left, 3, TEXT_WIDTH, MUTED_INK);
            fit(g, font, Component.translatable(KEY + "no_binding"), left, 16, TEXT_WIDTH, MUTED_INK);
        } else {
            int spent = stacked ? -2 : overflow ? 10 : 5;
            if (!overflow && !stacked) rule(g, left, 0, 22);
            fit(g, font, Component.translatable(KEY + "spent"), left, spent, TEXT_WIDTH, INK);
            int costBottom = cost.draw(g, font, left, spent + (stacked ? 8 : 10), amounts, true);
            fit(g, font, Component.translatable(view.seedAdvanced() ? "immersive_enchanting.result.seed_advanced"
                    : "immersive_enchanting.result.seed_kept"), left, Math.max(35, costBottom + 2), TEXT_WIDTH, MUTED_INK);
        }
        if (!ClientConfig.get(ClientConfig.SHOW_NUMERIC_SCORE) || view.abandoned()) return;
        String[] labels = {"score", "accuracy", "best_combo", "perfect", "good", "graze", "miss"};
        String[] values = {"" + (int) Math.floor(view.score()), Math.round(view.accuracy()) + "%", "" + view.longestCombo(),
                "" + view.perfect(), "" + view.good(), "" + view.graze(), "" + view.miss()};
        int start = right.centerX() - TEXT_WIDTH / 2, end = start + TEXT_WIDTH;
        rule(g, right.centerX(), -6, TEXT_WIDTH / 2);
        for (int i = 0; i < labels.length; i++) {
            int y = -43 + i * 12 + (i > 2 ? 6 : 0);
            int room = Math.max(1, end - font.width(values[i]) - start - 4);
            Component label = Component.translatable(KEY + labels[i]);
            fit(g, font, label, start + Math.min(room, font.width(label)) / 2, y, room, MUTED_INK);
            g.drawString(font, values[i], end - font.width(values[i]), y, INK, false);
        }
    }

    private static void drawReceiptActions(GuiGraphics g, Font font, BookPageLayout.Layout physical,
                                           ResultView view, int screenWidth, int screenHeight) {
        int by = Math.min(screenHeight - 24, physical.book().bottom() + 5);
        if (!view.practice() && !TableFocus.targetStack().isEmpty()) {
            int primaryW = Math.max(78, font.width(Component.translatable("immersive_enchanting.table.button.take_item")) + 16);
            int secondaryW = Math.max(68, font.width(Component.translatable("immersive_enchanting.table.button.continue")) + 16);
            int total = primaryW + secondaryW + 8;
            int bx = Math.max(4, Math.min(screenWidth - total - 4, physical.book().centerX() - total / 2));
            button(g, font, "take_result", Component.translatable("immersive_enchanting.table.button.take_item"), bx, by, primaryW, true);
            button(g, font, "dismiss_result", Component.translatable("immersive_enchanting.table.button.continue"), bx + primaryW + 8, by, secondaryW, false);
        } else {
            Component label = Component.translatable(view.practice()
                    ? "immersive_enchanting.result.practice_continue" : "immersive_enchanting.table.button.continue");
            int bw = Math.min(screenWidth - 8, font.width(label) + 16);
            button(g, font, "dismiss_result", label, Math.max(4, physical.book().centerX() - bw / 2), by, bw, true);
        }
    }

    private static void button(GuiGraphics g, Font font, String id, Component label, int x, int y, int width, boolean primary) {
        g.fill(x, y, x + width, y + 18, primary ? 0xFFE4B95B : 0xFF211925);
        g.renderOutline(x, y, width, 18, primary ? GOLD : MUTED_INK);
        fit(g, font, label, x + width / 2, y + 5, width - 8, primary ? INK : 0xFFF7E9C5);
        TableInput.registerUiHitbox(id, x, y, width, 18, 0);
    }

    private static void drawPips(GuiGraphics g, int right, int y, int tier) {
        int filled = Math.max(1, Math.min(6, tier + 1));
        for (int i = 0; i < 6; i++) {
            int x = right - (6 - i) * 4;
            g.fill(x, y, x + 3, y + 3, i < filled ? GOLD : 0x5575654E);
        }
    }

    private static void drawWrappedCentered(GuiGraphics g, Font font, Component text, int cx, int cy, int width, int color) {
        List<FormattedCharSequence> lines = font.split(text, width);
        drawLines(g, font, lines, cx, cy - lines.size() * 6 + 2, color);
    }

    private static void drawLines(GuiGraphics g, Font font, List<FormattedCharSequence> lines, int cx, int y, int color) {
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, cx - font.width(line) / 2, y, color, false);
            y += 12;
        }
    }

    private static Component clue(OfferEntry entry) {
        if (!entry.clueKnown() || entry.clueId() == null) {
            return Component.translatable("immersive_enchanting.table.clue.unknown");
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            return Component.translatable("immersive_enchanting.table.clue.unknown");
        }
        var reg = mc.level.registryAccess().registry(Registries.ENCHANTMENT);
        if (reg.isEmpty() || reg.get().getHolder(entry.clueId()).isEmpty()) {
            return Component.translatable("immersive_enchanting.table.clue.unknown");
        }
        return EnchantmentSupport.fullName(mc.level.registryAccess(), entry.clueId(), entry.clueLevel());
    }

    private static Component failureDisclosure(ServerConfig.FailureCostMode mode, boolean advanceSeed) {
        String key = switch (mode) {
            case FULL -> advanceSeed ? "immersive_enchanting.table.policy.full_reroll" : "immersive_enchanting.table.policy.full_keep";
            case LAPIS_ONLY -> advanceSeed ? "immersive_enchanting.table.policy.fuel_reroll" : "immersive_enchanting.table.policy.fuel_keep";
            case NONE -> advanceSeed ? "immersive_enchanting.table.policy.free_reroll" : "immersive_enchanting.table.policy.free_keep";
        };
        return Component.translatable(key);
    }

    private GrimoirePages() {}
}
