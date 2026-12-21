package com.otectus.immersiveenchantment.client.render.table;

import com.otectus.immersiveenchantment.client.ClientRitual;
import com.otectus.immersiveenchantment.client.ClientRitualController;
import com.otectus.immersiveenchantment.client.RitualKeyMappings;
import com.otectus.immersiveenchantment.client.render.Palette;
import com.otectus.immersiveenchantment.client.render.RitualRenderer;
import com.otectus.immersiveenchantment.client.render.VanillaGui;
import com.otectus.immersiveenchantment.client.table.TableCamera;
import com.otectus.immersiveenchantment.client.table.TableFocus;
import com.otectus.immersiveenchantment.client.table.TableFocus.PickPart;
import com.otectus.immersiveenchantment.client.table.TableFocus.Stage;
import com.otectus.immersiveenchantment.client.table.TableInput;
import com.otectus.immersiveenchantment.client.table.TableProjector;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C;
import com.otectus.immersiveenchantment.table.TableFrame;
import com.otectus.immersiveenchantment.table.TableGeometry;
import com.otectus.immersiveenchantment.client.render.LaneLayout;
import com.otectus.immersiveenchantment.client.render.VectorBatch;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;


/** Local, post-world composition. No observer, inventory or scoring logic belongs in this pass. */
public final class TableHudOverlay {

    public static void render(GuiGraphics g, int width, int height, int mouseX, int mouseY) {
        TableInput.clearUiHitboxes();
        TableInput.updateHover(mouseX, mouseY);

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        TableFrame frame = TableFocus.frame();
        if (frame == null) return;
        if (TableFocus.emergencyLinearFallback() && TableFocus.isPracticeMode() && TableFocus.activeReceipt() != null) {
            RitualRenderer.renderResult(g, TableFocus.activeReceipt(), width, height);
            return;
        }

        if (TableFocus.isShowingPlayScene()) {
            renderPlayHud(g, font, frame, width, height);
        } else if (TableSceneRenderer.pagesReady()) {
            if (!TableFocus.drawerOpen()) GrimoirePages.render(g, font, width, height, mouseX, mouseY);
            if (TableFocus.stage() == Stage.WORKING) renderSetupHud(g, font, frame, width, height, mouseX, mouseY);
        }

        // 3. Shared toast notices (denials, transfer rejections, timeouts, fallback notices).
        Component message = ClientRitualController.message();
        if (message != null) {
            RitualRenderer.renderToast(g, message, width, ClientRitualController.messageAlpha());
        }

        // 4. Dev/verbose diagnostic corner readout (no private plans or seeds!).
        if (ServerConfig.verboseLogging()) {
            renderDiagnostics(g, font, width);
        }
    }

    private static final VectorBatch FIELD = new VectorBatch();
    private static LaneLayout layout;
    private static long generation;
    private static int lastWidth, lastHeight, lastHud;

    public static LaneLayout activeLayout() {
        return TableFocus.isShowingPlayScene() ? layout : null;
    }

    private static LaneLayout project(TableFrame frame, ClientRitual ritual, int w, int h, int hud) {
        if (!TableProjector.isValid()) return null;
        if (generation == ritual.generation && lastWidth == w && lastHeight == h && lastHud == hud) return layout;
        int n = ritual.pattern.anchors();
        double[] a = TableProjector.project(frame.worldPoint(TableGeometry.contact(0, n)));
        double[] b = TableProjector.project(frame.worldPoint(TableGeometry.contact(n - 1, n)));
        double[] start = TableProjector.project(frame.worldPoint(TableGeometry.inkExit(0, n)));
        if (a == null || b == null || start == null || !(a[0] < b[0] && start[1] < a[1])) return null;
        double center = (a[0] + b[0]) * 0.5;
        generation = ritual.generation;
        lastWidth = w;
        lastHeight = h;
        lastHud = hud;
        layout = new LaneLayout(w, h, n, hud, center, (b[0] - a[0]) / (n - 1),
                (center - start[0]) * 2 / (n - 1), Math.max(start[1], h * 0.34), a[1]);
        return layout;
    }

    private static void renderPlayHud(GuiGraphics g, Font font, TableFrame frame, int w, int h) {
        ClientRitual r = TableFocus.activeRitual();
        if (r == null || r.isFinished()) {
            plaque(g, font, Component.translatable(r == null ? "immersive_enchanting.ritual.preparing"
                    : "immersive_enchanting.ritual.binding"), w / 2, h / 4, w - 16);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // Forge increments both cursors after drawing rows, including an empty armor row.
        int hud = mc.gui instanceof ForgeGui gui ? Math.max(47, Math.max(gui.rightHeight,
                gui.leftHeight - (mc.player != null && mc.player.getArmorValue() == 0 ? 10 : 0)) - 2) : 61;
        LaneLayout field = project(frame, r, w, h, hud);
        if (field == null || field.top() < 52 || TableFocus.emergencyLinearFallback()) {
            if (!TableFocus.emergencyLinearFallback()) TableFocus.fallbackMidSong("projection");
            RitualRenderer.renderRitual(g, r, w, h, false);
            return;
        }
        long now = r.nowMs();
        g.flush();
        VectorBatch batch = FIELD.begin(g);
        field.backdrop(batch, Palette.ARCANE, 0, now, false, 0, true);
        RitualRenderer.playfield(batch, r, field, now);
        batch.end();
        RitualRenderer.keyLabels(g, font, r, field);
        RitualRenderer.judgementLabels(g, font, r, field, now, w);

        boolean practice = TableFocus.isPracticeMode();
        boolean showHint = r.escArmedUntilMs > now || !practice && now < r.pattern.countInMs();
        int hintY = Math.round(field.top() - field.runeRadius() - 11);
        var pages = GrimoirePages.projectedLayout();
        int cx = pages == null ? w / 2 : pages.book().centerX();
        int y = pages == null ? h / 6 : GrimoirePages.drawRitual(g, font, pages, r, practice,
                showHint ? hintY - 9 : h, now < r.pattern.countInMs());
        if (now < r.pattern.countInMs()) {
            int count = Math.max(1, (int) Math.ceil((r.pattern.countInMs() - now) / r.pattern.beatMs()));
            g.fill(cx - 11, y - 13, cx + 11, y + 13, 0xFF211925);
            g.renderOutline(cx - 11, y - 13, 22, 26, 0xFFE4B95B);
            g.pose().pushPose();
            g.pose().translate(cx, y, 0);
            g.pose().scale(2, 2, 1);
            g.drawCenteredString(font, Integer.toString(count), 0, -4, 0xFFF7E9C5);
            g.pose().popPose();
        }
        if (showHint) {
            plaque(g, font, Component.translatable(r.escArmedUntilMs > now
                    ? (practice ? "immersive_enchanting.practice.exit" : "immersive_enchanting.ritual.abandon_confirm") : "immersive_enchanting.ritual.cancel_hint"),
                    cx, hintY, w - 16);
        }
    }

    private static void plaque(GuiGraphics g, Font f, Component text, int x, int y, int width) {
        int half = Math.min(width / 2, f.width(text) / 2 + 6);
        g.fill(x - half, y - 7, x + half, y + 7, 0xF9211925);
        g.drawCenteredString(f, VanillaGui.clipped(f, text, half * 2 - 8), x, y - 4, 0xFFF7E9C5);
    }

    private static void renderSetupHud(GuiGraphics g, Font font, TableFrame frame, int width, int height, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();

        // Keep the notification corner free. Stack utilities along the left edge of the book.
        if (TableFocus.pageMagnified()) {
            drawChipButton(g, font, "toggle_magnify", Component.translatable("gui.back"),
                    width / 2 + 20, 14, true);
            return;
        }
        int bx = Math.max(65, width / 2 - Math.round(height * 0.28f));
        int by = Math.max(35, height / 4);
        drawChipButton(g, font, "toggle_drawer", Component.translatable("immersive_enchanting.table.button.items"), bx, by, TableFocus.drawerOpen());
        drawChipButton(g, font, "toggle_magnify", Component.translatable("immersive_enchanting.table.button.read"), bx, by + 18, TableFocus.pageMagnified());
        drawChipButton(g, font, "toggle_screen", Component.translatable("immersive_enchanting.table.button.screen"), bx, by + 36, false);

        // Compact hotbar choice strip along the bottom edge so hotbar-only users never need to open the drawer.
        if (mc.player != null && !TableFocus.drawerOpen()) {
            int slotSize = 20;
            int stripW = 9 * slotSize + 8;
            int sx = (width - stripW) / 2;
            int sy = height - 28;
            g.fill(sx, sy, sx + stripW, sy + 24, 0xB8141219);
            g.renderOutline(sx, sy, stripW, 24, 0x998C7856);
            int sel = TableFocus.selectedPlayerSlot();
            for (int i = 0; i < 9; i++) {
                int x = sx + 4 + i * slotSize;
                int y = sy + 4;
                boolean isSel = i == sel;
                boolean isHand = i == mc.player.getInventory().selected;
                g.fill(x, y, x + 18, y + 18, isSel ? 0x99D9A438 : (isHand ? 0x555E5A52 : 0x55221E28));
                if (isSel) g.renderOutline(x, y, 18, 18, 0xFFFFE082);
                ItemStack st = mc.player.getInventory().getItem(i);
                if (!st.isEmpty()) {
                    g.renderItem(st, x + 1, y + 1);
                    g.renderItemDecorations(font, st, x + 1, y + 1);
                }
                TableInput.registerUiHitbox("hotbar_slot", x, y, 18, 18, i);
            }
        }

        // Pointer-following preview icon when a source stack is selected (visual reference only).
        if (mc.player != null && TableFocus.selectedPlayerSlot() >= 0 && !TableFocus.drawerOpen()) {
            ItemStack selStack = mc.player.getInventory().getItem(TableFocus.selectedPlayerSlot());
            if (!selStack.isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 250);
                g.renderItem(selStack, mouseX - 8, mouseY - 8);
                g.pose().popPose();
            }
        }

        // Optional compact materials drawer (main inventory + hotbar + All-items toggle).
        if (TableFocus.drawerOpen() && mc.player != null) {
            renderMaterialsDrawer(g, font, width, height, mouseX, mouseY);
            return;
        }

        // Binding conflict warning if any lane key is unbound or duplicated.
        Component bindWarn = checkBindingConflicts();
        if (bindWarn != null) {
            plaque(g, font, bindWarn, width / 2, 28, width - 16);
        }
    }

    private static void renderMaterialsDrawer(GuiGraphics g, Font font, int width, int height, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        AbstractContainerMenu menu = TableFocus.menu();
        int cols = 9, slotSize = 20;
        int panelW = cols * slotSize + 16;
        int panelH = 4 * slotSize + 38;
        int px = (width - panelW) / 2;
        int py = height - panelH - 12;

        g.fill(px, py, px + panelW, py + panelH, 0xE617141F);
        g.renderOutline(px, py, panelW, panelH, 0xCCA88A56);
        g.drawString(font, Component.translatable("immersive_enchanting.table.drawer.title"), px + 8, py + 7, 0xFFF0E4CA, false);
        drawChipButton(g, font, "drawer_all",
                Component.translatable(TableFocus.drawerShowAll() ? "immersive_enchanting.table.drawer.all" : "immersive_enchanting.table.drawer.eligible"),
                px + panelW - 6, py + 4, TableFocus.drawerShowAll());

        ItemStack hoveredStack = ItemStack.EMPTY;
        int keyIdx = TableInput.drawerSelectedIdx();
        for (int idx = 0; idx < 36; idx++) {
            int row = idx < 9 ? 3 : (idx - 9) / 9;
            int col = idx < 9 ? idx : (idx - 9) % 9;
            int x = px + 8 + col * slotSize;
            int y = py + 24 + row * slotSize + (row == 3 ? 4 : 0);
            ItemStack st = mc.player.getInventory().getItem(idx);
            boolean eligible = isValidForTable(menu, st);
            boolean visible = TableFocus.drawerShowAll() || st.isEmpty() || eligible;
            boolean hov = mouseX >= x && mouseY >= y && mouseX < x + 18 && mouseY < y + 18;
            boolean isSel = idx == TableFocus.selectedPlayerSlot() || idx == keyIdx;

            g.fill(x, y, x + 18, y + 18, isSel ? 0x88D9A438 : (hov ? 0x66585060 : 0x55221E2A));
            if (isSel) g.renderOutline(x, y, 18, 18, 0xFFFFE082);
            if (!st.isEmpty() && visible) {
                g.renderItem(st, x + 1, y + 1);
                g.renderItemDecorations(font, st, x + 1, y + 1);
                if (hov) hoveredStack = st;
            }
            TableInput.registerUiHitbox("drawer_slot", x, y, 18, 18, idx);
        }
        if (!hoveredStack.isEmpty()) {
            g.renderTooltip(font, hoveredStack, mouseX, mouseY);
        }
    }

    private static int drawChipButton(GuiGraphics g, Font font, String id, Component label, int rightX, int y, boolean active) {
        int w = font.width(label) + 10;
        active |= switch (id) {
            case "toggle_drawer" -> TableFocus.keyboardFocus() == PickPart.ITEMS;
            case "toggle_screen" -> TableFocus.keyboardFocus() == PickPart.SCREEN;
            case "toggle_magnify" -> TableFocus.keyboardFocus() == PickPart.READ;
            default -> false;
        };
        int x = Math.max(2, rightX - w);
        g.fill(x, y, x + w, y + 15, active ? 0xCC705728 : 0xB8181520);
        g.renderOutline(x, y, w, 15, active ? 0xFFFFE082 : 0x998C7856);
        g.drawString(font, label, x + 5, y + 4, active ? 0xFFFFF4CC : 0xFFE6DEC8, false);
        TableInput.registerUiHitbox(id, x, y, w, 15, 0);
        return x;
    }

    private static boolean isValidForTable(AbstractContainerMenu menu, ItemStack stack) {
        if (menu == null || stack.isEmpty() || TableFocus.context() == null) return false;
        int t = TableFocus.context().targetSlot(), f = TableFocus.context().fuelSlot();
        if (f >= 0 && f < menu.slots.size() && menu.getSlot(f).mayPlace(stack)) return true;
        return t >= 0 && t < menu.slots.size() && menu.getSlot(t).mayPlace(stack.copyWithCount(1))
                && (stack.isEnchantable() || stack.is(net.minecraft.world.item.Items.BOOK));
    }

    private static Component checkBindingConflicts() {
        var keys = RitualKeyMappings.bindings(4);
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].isUnbound()) {
                return Component.translatable("immersive_enchanting.table.warning.unbound_key", i + 1);
            }
            for (int j = i + 1; j < keys.length; j++) {
                if (keys[i].getKey().equals(keys[j].getKey())) {
                    return Component.translatable("immersive_enchanting.table.warning.duplicate_key",
                            keys[i].getTranslatedKeyMessage());
                }
            }
        }
        return null;
    }

    private static void renderDiagnostics(GuiGraphics g, Font font, int width) {
        String adapter = TableFocus.context() != null ? TableFocus.context().adapterId().toString() : "practice";
        String line = "IE[" + adapter + " | " + TableFocus.stage() + " | " + ClientRitualController.phase()
                + " | cam=" + TableCamera.activeRigId() + " | proj=" + TableProjector.isValid() + "]";
        g.drawString(font, line, 6, 4, 0xAAFFFFFF, false);
    }

    private TableHudOverlay() {}
}
