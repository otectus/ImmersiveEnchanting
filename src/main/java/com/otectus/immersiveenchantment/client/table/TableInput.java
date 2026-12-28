package com.otectus.immersiveenchantment.client.table;

import com.otectus.immersiveenchanting.api.TablePresentationCapability;
import com.otectus.immersiveenchantment.client.ClientRitual;
import com.otectus.immersiveenchantment.client.ClientRitualController;
import com.otectus.immersiveenchantment.client.ResultView;
import com.otectus.immersiveenchantment.client.RitualKeyMappings;
import com.otectus.immersiveenchantment.client.table.TableFocus.PickPart;
import com.otectus.immersiveenchantment.client.table.TableFocus.Stage;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C;
import com.otectus.immersiveenchantment.network.TableTransferC2S;
import com.otectus.immersiveenchantment.table.TableFrame;
import com.otectus.immersiveenchantment.table.TableGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import com.otectus.immersiveenchantment.client.render.table.GrimoirePages;
import com.otectus.immersiveenchantment.client.render.table.TableSceneRenderer;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Unified mouse and keyboard-only input router while {@link TableFocus} owns the screen.
 * Both pointer gestures and keyboard equivalents flow through the exact same validation and transfer paths, with
 * explicit fresh-edge gating across phase transitions so no held key or auto-repeat confirms a seal or skips a result.
 */
public final class TableInput {
    private static final Set<Integer> HELD_KEYS = new HashSet<>();
    private static final Set<Integer> HELD_MOUSE = new HashSet<>();
    private static final PickPart[] FOCUS_CYCLE = {
            PickPart.CRADLE, PickPart.SOCKETS, PickPart.BOOKMARK_0, PickPart.BOOKMARK_1, PickPart.BOOKMARK_2,
            PickPart.SEAL, PickPart.EXTRA_ACTION, PickPart.ITEMS, PickPart.READ, PickPart.SCREEN
    };
    private static int drawerSelectedIdx = 0;

    /** Registered 2D hit boxes laid out by TableHudOverlay for setup hotbar, drawer and toggle buttons. */
    public record HitBox(String id, int x, int y, int w, int h, int payload) {
        public boolean contains(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    private static final List<HitBox> UI_HITBOXES = new ArrayList<>();

    public static void clearUiHitboxes() {
        UI_HITBOXES.clear();
    }

    public static void registerUiHitbox(String id, int x, int y, int w, int h, int payload) {
        UI_HITBOXES.add(new HitBox(id, x, y, w, h, payload));
    }

    public static int drawerSelectedIdx() {
        return drawerSelectedIdx;
    }

    public static void reset() {
        HELD_KEYS.clear();
        HELD_MOUSE.clear();
        UI_HITBOXES.clear();
        drawerSelectedIdx = 0;
    }

    // ---- 3D surface picking (matches exact animated transforms of TableSceneRenderer) ----------------------------

    public static PickPart pickWorld(double guiX, double guiY) {
        TableFrame frame = TableFocus.frame();
        if (frame == null || !TableProjector.isValid() || TableFocus.isInTimedRitual() || TableFocus.stage() == Stage.MOVING_TO_PLAY) {
            return PickPart.NONE;
        }
        TableProjector.Ray ray = TableProjector.ray(guiX, guiY);
        if (ray == null) return PickPart.NONE;

        double bestDist = Double.POSITIVE_INFINITY;
        PickPart best = PickPart.NONE;

        // 1. Near cradle (horizontal surface around TARGET_WORK_CENTER)
        double tCradle = TableProjector.intersectRect(ray,
                frame.worldPoint(TableGeometry.TARGET_WORK_CENTER),
                frame.worldVector(4.4, 0, 0),
                frame.worldVector(0, 0, 2.5),
                false);
        if (tCradle > 0 && tCradle < bestDist) {
            bestDist = tCradle;
            best = PickPart.CRADLE;
        }

        // 2. Fuel socket group on right shoulder
        double tSockets = TableProjector.intersectRect(ray,
                frame.worldPoint(TableGeometry.SOCKET_GROUP_CENTER),
                frame.worldVector(1.8, 0, 0),
                frame.worldVector(0, 0, 2.8),
                false);
        if (tSockets > 0 && tSockets < bestDist) {
            bestDist = tSockets;
            best = PickPart.SOCKETS;
        }

        // 3. Optional extra adapter action (e.g. Easy Magic reroll on left shoulder)
        TablePageUpdateS2C page = TableFocus.page();
        if (page != null && !page.extraActions().isEmpty()) {
            double tExtra = TableProjector.intersectRect(ray,
                    frame.worldPoint(TableGeometry.EXTRA_ACTION_CENTER),
                    frame.worldVector(1.6, 0, 0),
                    frame.worldVector(0, 0, 1.8),
                    false);
            if (tExtra > 0 && tExtra < bestDist) {
                bestDist = tExtra;
                best = PickPart.EXTRA_ACTION;
            }
        }

        if (TableFocus.stage() == Stage.WORKING && TableSceneRenderer.pagesReady()) {
            PickPart book = GrimoirePages.pick(guiX, guiY);
            if (book != PickPart.NONE || TableFocus.pageMagnified()) return book;
        }
        return best;
    }

    public static void updateHover(double guiX, double guiY) {
        if (!TableFocus.isOwned() || TableFocus.drawerOpen() || TableFocus.isInTimedRitual() || TableFocus.stage() == Stage.MOVING_TO_PLAY) {
            return;
        }
        // Check 2D overlay hitboxes first; if over a 2D button/hotbar, do not alter 3D hover.
        for (HitBox hb : UI_HITBOXES) {
            if (hb.contains(guiX, guiY)) return;
        }
        PickPart hit = pickWorld(guiX, guiY);
        TableFocus.setHoveredPart(hit);
    }

    // ---- mouse events --------------------------------------------------------------------------------------------

    public static boolean mousePressed(double guiX, double guiY, int button) {
        boolean fresh = HELD_MOUSE.add(button);
        Minecraft mc = Minecraft.getInstance();

        // Active practice or real timed ritual: route directly to rhythm inputs.
        if (TableFocus.isPracticeMode()) {
            return handlePracticeMousePressed(button, fresh);
        }
        if (ClientRitualController.isActive()) {
            if (ClientRitualController.phase() == ClientRitualController.Phase.RESULT) {
                if (fresh) handleResultPointer(guiX, guiY, button);
                return true;
            }
            ClientRitualController.mousePressed(button);
            return true;
        }
        if (TableFocus.stage() == Stage.MOVING_TO_PLAY) {
            if (fresh && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) TableCamera.skipTransition();
            return true;
        }
        if (!fresh || !TableSceneRenderer.pagesReady()) return true;

        // 2D overlay hitboxes (mode toggle, hotbar strip, materials drawer, magnifier).
        for (HitBox hb : UI_HITBOXES) {
            if (hb.contains(guiX, guiY)) {
                handleUiHitbox(hb, button, Screen.hasShiftDown());
                return true;
            }
        }

        if (TableFocus.drawerOpen()) {
            // Click outside drawer closes it cleanly.
            TableFocus.setDrawerOpen(false);
            return true;
        }

        PickPart hit = pickWorld(guiX, guiY);
        TableFocus.setHoveredPart(hit);
        if (hit == PickPart.NONE) {
            if (TableFocus.selectedPlayerSlot() >= 0) {
                TableFocus.setSelectedPlayerSlot(-1);
            }
            return true;
        }
        actOnPart(hit, button == GLFW.GLFW_MOUSE_BUTTON_RIGHT, Screen.hasShiftDown());
        return true;
    }

    public static boolean mouseReleased(int button) {
        HELD_MOUSE.remove(button);
        TableFocus.notifyStartInputReleased();
        if (TableFocus.isPracticeMode()) {
            ClientRitual r = TableFocus.activeRitual();
            if (r != null && TableFocus.activeReceipt() == null) {
                r.release(RitualKeyMappings.laneForMouse(button, r.pattern.anchors()));
            }
            return true;
        }
        if (ClientRitualController.isActive()) {
            ClientRitualController.mouseReleased(button);
        }
        return true;
    }

    public static boolean mouseScrolled(double delta) {
        if (TableFocus.isInTimedRitual() || TableFocus.stage() == Stage.MOVING_TO_PLAY) return true;
        if (TableFocus.stage() == Stage.READING && TableFocus.activeReceipt() != null) {
            TableFocus.scrollReceipt(delta > 0 ? -1 : 1);
            return true;
        }
        if (TableFocus.stage() == Stage.WORKING && !TableFocus.drawerOpen()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                int cur = TableFocus.selectedPlayerSlot();
                int base = (cur >= 0 && cur < 9) ? cur : mc.player.getInventory().selected;
                for (int step = 1; step <= 9; step++) {
                    int next = Math.floorMod(base + (delta > 0 ? -step : step), 9);
                    if (mc.player.getInventory().getItem(next).isEmpty()) continue;
                    TableFocus.setSelectedPlayerSlot(next);
                    break;
                }
            }
        }
        return true;
    }

    // ---- keyboard events -----------------------------------------------------------------------------------------

    public static boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean fresh = HELD_KEYS.add(keyCode);
        Minecraft mc = Minecraft.getInstance();

        if (TableFocus.isPracticeMode()) {
            return handlePracticeKeyPressed(keyCode, scanCode, fresh);
        }

        if (ClientRitualController.isActive()) {
            if (ClientRitualController.phase() == ClientRitualController.Phase.RESULT) {
                if (!fresh) return true;
                if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                    if (ClientRitualController.tryDismissResult()) {
                        TableFocus.setKeyboardFocus(PickPart.CRADLE);
                    }
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN) {
                    TableFocus.scrollReceipt(keyCode == GLFW.GLFW_KEY_UP ? -1 : 1);
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                    if (TableFocus.activeReceipt() != null && TableFocus.activeReceipt().ageMs() >= ClientRitualController.RESULT_MIN_MS) {
                        actOnPart(PickPart.CRADLE, false, false);
                    }
                    return true;
                }
                if (ClientRitualController.tryDismissResult()) {
                    return true;
                }
                return true;
            }
            ClientRitualController.keyPressed(keyCode, scanCode);
            return true;
        }

        if (TableFocus.stage() == Stage.MOVING_TO_PLAY) {
            if (fresh && keyCode == GLFW.GLFW_KEY_ESCAPE) {
                TableFocus.cancelMoveToPlay();
            } else if (fresh && RitualKeyMappings.matches(RitualKeyMappings.CONFIRM, keyCode, scanCode)) {
                TableCamera.skipTransition();
            }
            return true;
        }

        if (!fresh) return true;

        // Escape backs out one layer at a time (uncommitted selection -> drawer -> magnifier -> close menu).
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (TableFocus.selectedPlayerSlot() >= 0) {
                TableFocus.setSelectedPlayerSlot(-1);
                return true;
            }
            if (TableFocus.drawerOpen()) {
                TableFocus.setDrawerOpen(false);
                return true;
            }
            if (TableFocus.pageMagnified()) {
                TableFocus.togglePageMagnified();
                return true;
            }
            if (TableFocus.selectedOffer() >= 0 && TableFocus.stage() == Stage.WORKING) {
                // Close table normally via real player container close.
                if (mc.player != null) mc.player.closeContainer();
                return true;
            }
            if (mc.player != null) mc.player.closeContainer();
            return true;
        }

        if (!TableSceneRenderer.pagesReady()) return true;

        // Inventory key toggles the optional materials drawer inside the same host.
        if (mc.options.keyInventory.matches(keyCode, scanCode)) {
            TableFocus.setDrawerOpen(!TableFocus.drawerOpen());
            return true;
        }

        // Toggle between Living Grimoire and classic screen before play.
        if (RitualKeyMappings.matches(RitualKeyMappings.TOGGLE_VIEW, keyCode, scanCode) && !TableFocus.drawerOpen()) {
            TableFocus.togglePresentation();
            return true;
        }

        // Magnifier reading aid toggle.
        if (RitualKeyMappings.matches(RitualKeyMappings.MAGNIFY, keyCode, scanCode) && !TableFocus.drawerOpen()) {
            TableFocus.togglePageMagnified();
            return true;
        }

        // Chat / command keys exit table focus and open ChatScreen on the next tick.
        boolean command = mc.options.keyCommand.matches(keyCode, scanCode);
        if ((command || mc.options.keyChat.matches(keyCode, scanCode))
                && !RitualKeyMappings.matches(RitualKeyMappings.CONFIRM, keyCode, scanCode)) {
            TableFocus.release(true);
            if (mc.player != null) mc.player.closeContainer();
            mc.tell(() -> {
                if (mc.screen == null && mc.player != null) mc.setScreen(new ChatScreen(command ? "/" : ""));
            });
            return true;
        }

        // Hotbar number keys 1-9 select a source item cleanly without using it in the world.
        if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_9 && mc.player != null) {
            int slot = keyCode - GLFW.GLFW_KEY_1;
            ItemStack st = mc.player.getInventory().getItem(slot);
            TableFocus.setSelectedPlayerSlot(st.isEmpty() ? -1 : slot);
            if (!st.isEmpty()) TableFocus.narrate(st.getHoverName());
            return true;
        }

        // Materials drawer keyboard navigation.
        if (TableFocus.drawerOpen()) {
            return handleDrawerKeys(keyCode, mc);
        }

        // Tab / Shift+Tab cycles interactive table landmarks; Arrows move among bookmarks; Enter acts.
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            cycleFocus(Screen.hasShiftDown() ? -1 : 1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN) {
            int cur = TableFocus.keyboardFocus().offerIndex();
            int next = cur < 0 ? 0 : Math.floorMod(cur + (keyCode == GLFW.GLFW_KEY_UP ? -1 : 1), 3);
            PickPart target = switch (next) {
                case 0 -> PickPart.BOOKMARK_0;
                case 1 -> PickPart.BOOKMARK_1;
                default -> PickPart.BOOKMARK_2;
            };
            TableFocus.setKeyboardFocus(target);
            narrateFocus(target);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER
                || RitualKeyMappings.matches(RitualKeyMappings.CONFIRM, keyCode, scanCode)) {
            PickPart focus = TableFocus.keyboardFocus();
            if (focus == PickPart.NONE) focus = TableFocus.hoveredPart();
            if (focus != PickPart.NONE) {
                actOnPart(focus, Screen.hasControlDown(), Screen.hasShiftDown());
            }
            return true;
        }
        return true;
    }

    public static boolean keyReleased(int keyCode, int scanCode) {
        HELD_KEYS.remove(keyCode);
        TableFocus.notifyStartInputReleased();
        if (TableFocus.isPracticeMode()) {
            ClientRitual r = TableFocus.activeRitual();
            if (r != null && TableFocus.activeReceipt() == null) {
                r.release(RitualKeyMappings.laneForKey(keyCode, scanCode, r.pattern.anchors()));
            }
            return true;
        }
        if (ClientRitualController.isActive()) {
            ClientRitualController.keyReleased(keyCode, scanCode);
        }
        return true;
    }

    // ---- shared action logic (pointer & keyboard-only use identical rules) ---------------------------------------

    private static void actOnPart(PickPart part, boolean secondary, boolean quickTransfer) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int sel = TableFocus.selectedPlayerSlot();
        ItemStack selStack = sel >= 0 ? mc.player.getInventory().getItem(sel) : ItemStack.EMPTY;

        switch (part) {
            case CRADLE -> {
                ItemStack curTarget = TableFocus.targetStack();
                if (sel >= 0 && !selStack.isEmpty()) {
                    if (curTarget.isEmpty()) {
                        TableFocus.sendTransfer(TableTransferC2S.Verb.PLACE_TARGET, sel, selStack);
                    } else {
                        TableFocus.sendTransfer(TableTransferC2S.Verb.SWAP_TARGET, sel, selStack);
                    }
                } else if (!curTarget.isEmpty()) {
                    TableFocus.sendTransfer(TableTransferC2S.Verb.TAKE_TARGET, -1, curTarget);
                } else {
                    // Convenience: if player has a valid enchantable item in selected hotbar hand, pick it as source and place.
                    int handSlot = mc.player.getInventory().selected;
                    ItemStack hand = mc.player.getInventory().getItem(handSlot);
                    AbstractContainerMenu menu = TableFocus.menu();
                    if (!hand.isEmpty() && menu != null && TableFocus.context() != null
                            && menu.getSlot(TableFocus.context().targetSlot()).mayPlace(hand.copyWithCount(1))) {
                        TableFocus.sendTransfer(TableTransferC2S.Verb.PLACE_TARGET, handSlot, hand);
                    } else {
                        TableFocus.setDrawerOpen(true);
                    }
                }
            }
            case SOCKETS -> {
                ItemStack curFuel = TableFocus.fuelStack();
                if (sel >= 0 && !selStack.isEmpty()) {
                    TableTransferC2S.Verb verb = quickTransfer ? TableTransferC2S.Verb.SEAT_FUEL_STACK
                            : secondary ? TableTransferC2S.Verb.SEAT_FUEL_ONE : TableTransferC2S.Verb.SEAT_FUEL_TO_THREE;
                    TableFocus.sendTransfer(verb, sel, selStack);
                } else if (!curFuel.isEmpty()) {
                    TableTransferC2S.Verb verb = secondary ? TableTransferC2S.Verb.TAKE_FUEL_ONE : TableTransferC2S.Verb.TAKE_FUEL_ALL;
                    TableFocus.sendTransfer(verb, -1, curFuel);
                } else {
                    // Check currently selected hotbar slot for fuel before opening drawer.
                    int handSlot = mc.player.getInventory().selected;
                    ItemStack hand = mc.player.getInventory().getItem(handSlot);
                    AbstractContainerMenu menu = TableFocus.menu();
                    if (!hand.isEmpty() && menu != null && TableFocus.context() != null
                            && menu.getSlot(TableFocus.context().fuelSlot()).mayPlace(hand)) {
                        TableTransferC2S.Verb verb = quickTransfer ? TableTransferC2S.Verb.SEAT_FUEL_STACK
                                : secondary ? TableTransferC2S.Verb.SEAT_FUEL_ONE : TableTransferC2S.Verb.SEAT_FUEL_TO_THREE;
                        TableFocus.sendTransfer(verb, handSlot, hand);
                    } else {
                        TableFocus.setDrawerOpen(true);
                    }
                }
            }
            case BOOKMARK_0, BOOKMARK_1, BOOKMARK_2 -> TableFocus.selectBookmark(part.offerIndex());
            case SEAL -> TableFocus.pressSeal();
            case ITEMS -> TableFocus.setDrawerOpen(true);
            case READ -> TableFocus.togglePageMagnified();
            case SCREEN -> TableFocus.togglePresentation();
            case EXTRA_ACTION -> {
                TablePageUpdateS2C page = TableFocus.page();
                if (page != null && !page.extraActions().isEmpty()) {
                    TablePresentationCapability.TableAction a = page.extraActions().get(0);
                    TableFocus.sendExtraAction(a.buttonId());
                }
            }
            default -> {
            }
        }
    }

    private static void handleResultPointer(double guiX, double guiY, int button) {
        ResultView r = TableFocus.activeReceipt();
        if (r == null || r.ageMs() < ClientRitualController.RESULT_MIN_MS) return;
        for (HitBox hb : UI_HITBOXES) {
            if (hb.contains(guiX, guiY)) {
                handleUiHitbox(hb, button, Screen.hasShiftDown());
                return;
            }
        }
        PickPart hit = pickWorld(guiX, guiY);
        if (hit == PickPart.CRADLE && !TableFocus.targetStack().isEmpty()) {
            // Take the enchanted item directly after the 600 ms guard.
            TableFocus.sendTransfer(TableTransferC2S.Verb.TAKE_TARGET, -1, TableFocus.targetStack());
            return;
        }
        ClientRitualController.tryDismissResult();
    }

    private static void handleUiHitbox(HitBox hb, int button, boolean shift) {
        Minecraft mc = Minecraft.getInstance();
        switch (hb.id()) {
            case "toggle_screen" -> TableFocus.togglePresentation();
            case "toggle_drawer" -> TableFocus.setDrawerOpen(!TableFocus.drawerOpen());
            case "drawer_all" -> TableFocus.toggleDrawerShowAll();
            case "toggle_magnify" -> TableFocus.togglePageMagnified();
            case "dismiss_result" -> ClientRitualController.tryDismissResult();
            case "take_result" -> {
                if (!TableFocus.targetStack().isEmpty()) {
                    TableFocus.sendTransfer(TableTransferC2S.Verb.TAKE_TARGET, -1, TableFocus.targetStack());
                }
            }
            case "hotbar_slot", "drawer_slot" -> {
                int slot = hb.payload();
                if (mc.player == null) return;
                ItemStack stack = mc.player.getInventory().getItem(slot);
                if (stack.isEmpty()) {
                    TableFocus.setSelectedPlayerSlot(-1);
                    return;
                }
                if (shift) {
                    // Quick-place directly to the legal destination (fuel or target).
                    AbstractContainerMenu menu = TableFocus.menu();
                    if (menu != null && TableFocus.context() != null) {
                        if (menu.getSlot(TableFocus.context().fuelSlot()).mayPlace(stack)) {
                            TableFocus.sendTransfer(button == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                                    ? TableTransferC2S.Verb.SEAT_FUEL_STACK : TableTransferC2S.Verb.SEAT_FUEL_TO_THREE, slot, stack);
                            TableFocus.setDrawerOpen(false);
                            return;
                        }
                        if (menu.getSlot(TableFocus.context().targetSlot()).mayPlace(stack.copyWithCount(1))) {
                            TableFocus.sendTransfer(TableFocus.targetStack().isEmpty()
                                    ? TableTransferC2S.Verb.PLACE_TARGET : TableTransferC2S.Verb.SWAP_TARGET, slot, stack);
                            TableFocus.setDrawerOpen(false);
                            return;
                        }
                    }
                }
                TableFocus.setSelectedPlayerSlot(TableFocus.selectedPlayerSlot() == slot ? -1 : slot);
                if (hb.id().equals("drawer_slot")) TableFocus.setDrawerOpen(false);
            }
            default -> {
            }
        }
    }

    private static boolean handleDrawerKeys(int keyCode, Minecraft mc) {
        if (keyCode == GLFW.GLFW_KEY_LEFT) drawerSelectedIdx = Math.floorMod(drawerSelectedIdx - 1, 36);
        else if (keyCode == GLFW.GLFW_KEY_RIGHT) drawerSelectedIdx = Math.floorMod(drawerSelectedIdx + 1, 36);
        else if (keyCode == GLFW.GLFW_KEY_UP) drawerSelectedIdx = Math.floorMod(drawerSelectedIdx - 9, 36);
        else if (keyCode == GLFW.GLFW_KEY_DOWN) drawerSelectedIdx = Math.floorMod(drawerSelectedIdx + 9, 36);
        else if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (mc.player != null) {
                ItemStack st = mc.player.getInventory().getItem(drawerSelectedIdx);
                if (!st.isEmpty()) {
                    TableFocus.setSelectedPlayerSlot(drawerSelectedIdx);
                    TableFocus.setDrawerOpen(false);
                    TableFocus.narrate(st.getHoverName());
                }
            }
        }
        return true;
    }

    private static void cycleFocus(int dir) {
        PickPart cur = TableFocus.keyboardFocus();
        int idx = -1;
        for (int i = 0; i < FOCUS_CYCLE.length; i++) {
            if (FOCUS_CYCLE[i] == cur) {
                idx = i;
                break;
            }
        }
        TablePageUpdateS2C page = TableFocus.page();
        for (int step = 0; step < FOCUS_CYCLE.length; step++) {
            idx = Math.floorMod(idx + dir, FOCUS_CYCLE.length);
            PickPart cand = FOCUS_CYCLE[idx];
            if (cand == PickPart.SEAL && TableFocus.selectedOffer() < 0) continue;
            if (cand == PickPart.EXTRA_ACTION && (page == null || page.extraActions().isEmpty())) continue;
            if (cand.offerIndex() >= 0 && (page == null || !page.targetPresent())) continue;
            TableFocus.setKeyboardFocus(cand);
            narrateFocus(cand);
            return;
        }
    }

    private static void narrateFocus(PickPart part) {
        int index = part == PickPart.SEAL ? TableFocus.selectedOffer() : part.offerIndex();
        var page = TableFocus.page();
        if (index >= 0 && page != null && index < page.offers().size()) {
            TableFocus.narrate(GrimoirePages.describe(page.offers().get(index)));
            return;
        }
        Component label = switch (part) {
            case ITEMS -> Component.translatable("immersive_enchanting.table.button.items");
            case READ -> Component.translatable("immersive_enchanting.table.button.read");
            case SCREEN -> Component.translatable("immersive_enchanting.table.button.screen");
            case CRADLE -> Component.translatable("immersive_enchanting.table.part.cradle");
            case SOCKETS -> Component.translatable("immersive_enchanting.table.part.sockets");
            case BOOKMARK_0 -> Component.translatable("immersive_enchanting.table.part.bookmark", "I");
            case BOOKMARK_1 -> Component.translatable("immersive_enchanting.table.part.bookmark", "II");
            case BOOKMARK_2 -> Component.translatable("immersive_enchanting.table.part.bookmark", "III");
            case SEAL -> Component.translatable("immersive_enchanting.table.part.seal");
            case EXTRA_ACTION -> Component.translatable("immersive_enchanting.table.action.reroll");
            default -> Component.empty();
        };
        if (!label.getString().isEmpty()) TableFocus.narrate(label);
    }

    private static boolean handlePracticeKeyPressed(int keyCode, int scanCode, boolean fresh) {
        ResultView res = TableFocus.activeReceipt();
        ClientRitual r = TableFocus.activeRitual();
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (!fresh) return true;
            if (res != null || r == null || r.inCountIn() || r.escArmedUntilMs > r.nowMs()) {
                TableFocus.release(true);
                Minecraft mc = Minecraft.getInstance();
                if (mc.screen instanceof TableFocus.PracticeHostScreen) mc.setScreen(null);
            } else {
                r.escArmedUntilMs = r.nowMs() + 3000L;
            }
            return true;
        }
        if (res != null) {
            if (fresh && res.ageMs() >= ClientRitualController.RESULT_MIN_MS) {
                TableFocus.restartWorldPractice();
            }
            return true;
        }
        if (r != null) {
            r.press(RitualKeyMappings.laneForKey(keyCode, scanCode, r.pattern.anchors()));
        }
        return true;
    }

    private static boolean handlePracticeMousePressed(int button, boolean fresh) {
        ResultView res = TableFocus.activeReceipt();
        if (res != null) {
            if (fresh && res.ageMs() >= ClientRitualController.RESULT_MIN_MS) {
                TableFocus.restartWorldPractice();
            }
            return true;
        }
        ClientRitual r = TableFocus.activeRitual();
        if (r != null) {
            r.press(RitualKeyMappings.laneForMouse(button, r.pattern.anchors()));
        }
        return true;
    }

    private TableInput() {}
}
