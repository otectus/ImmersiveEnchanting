package com.otectus.immersiveenchantment.client;

import com.mojang.datafixers.util.Either;
import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchanting.api.EnchantingContextAdapter;
import com.otectus.immersiveenchantment.client.render.RitualRenderer;
import com.otectus.immersiveenchantment.client.render.table.TableHudOverlay;
import com.otectus.immersiveenchantment.client.render.table.CostRow;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C.ActionKind;
import com.otectus.immersiveenchantment.client.render.table.TableSceneRenderer;
import com.otectus.immersiveenchantment.client.table.FocusCoordinatorBridge;
import com.otectus.immersiveenchantment.client.table.TableCamera;
import com.otectus.immersiveenchantment.client.table.TableFocus;
import com.otectus.immersiveenchantment.client.table.TableInput;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.enchanting.AdapterRegistry;
import com.otectus.immersiveenchantment.enchanting.RitualPolicy;
import com.otectus.immersiveenchantment.ritual.DifficultyTier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import com.otectus.immersiveenchantment.client.render.table.GrimoirePages;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Optional;

/**
 * Client-side gate and event coordinator for both the world-space Living Grimoire view ({@link TableFocus}) and the
 * compatible screen-based fallback presentation.
 *
 * <p>The real enchanting menu and screen remain open on both sides. While {@link TableFocus} owns that exact screen,
 * its container draw is suppressed in {@code ScreenEvent.Render.Pre} and all input flows through {@link TableInput};
 * the legacy overlay never double-paints on top. In screen mode or for unknown adapters, offer clicks are intercepted
 * cleanly via Forge events and {@code MultiPlayerGameModeMixin}.
 */
@Mod.EventBusSubscriber(modid = ImmersiveEnchantment.MOD_ID, value = Dist.CLIENT)
public final class EnchantmentScreenHooks {
    private static final int ROW_X = 60, ROW_Y = 14, ROW_W = 108, ROW_H = 19;
    private static int switchBtnX = -1, switchBtnY = -1, switchBtnW = 0, switchBtnH = 0;

    /** Whether clicking offer {@code button} of {@code menu} should start a ritual instead of enchanting. */
    static boolean shouldIntercept(LocalPlayer player, AbstractContainerMenu menu, int button) {
        if (player == null || menu == null || !ServerConfig.get(ServerConfig.ENABLED)) return false;
        Optional<EnchantingContextAdapter> owner = AdapterRegistry.findForMenu(menu);
        if (owner.isEmpty() || !owner.get().isOfferButton(menu, button)) return false;
        return RitualPolicy.requiredForPlayer(player, owner.get().targetItem(menu));
    }

    /** From the button-packet mixin: true to swallow the packet because a ritual starts (or runs) instead. */
    public static boolean interceptButtonClick(int containerId, int buttonId) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.containerMenu.containerId != containerId) return false;
        if (TableFocus.isOwned() && TableFocus.menu() == player.containerMenu) return true;
        if (!shouldIntercept(player, player.containerMenu, buttonId)) return false;
        if (!ClientRitualController.isActive()) ClientRitualController.requestStart(containerId, buttonId);
        return true;
    }

    private static boolean ritualScreen(Screen screen) {
        if (!ClientRitualController.isActive() || screen instanceof RitualPracticeScreen) return false;
        if (screen instanceof AbstractContainerScreen<?> cs) {
            int cid = ClientRitualController.containerId();
            if (cid >= 0 && cs.getMenu().containerId != cid) return false;
        }
        return true;
    }

    // ---- per-frame clock, tick watchdog, level render, camera & HUD filters --------------------------------------

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            long frameId = TableFocus.nextRenderFrame();
            TableFocus.onRenderFrame(frameId);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            TableFocus.onClientTick();
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        TableSceneRenderer.onRenderLevelStage(event);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (FocusCoordinatorBridge.hasOtherOwner(TableFocus.OWNER_ID)) return;
        if (event.usedConfiguredFov() && TableCamera.isOverriding()) {
            event.setFOV(TableCamera.overrideFov(event.getFOV()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (FocusCoordinatorBridge.hasOtherOwner(TableFocus.OWNER_ID)) return;
        if (TableCamera.isOverriding()) {
            event.setRoll(0.0F);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderHand(RenderHandEvent event) {
        if (FocusCoordinatorBridge.hasOtherOwner(TableFocus.OWNER_ID)) return;
        if (TableCamera.ownsCamera()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBlockHighlight(RenderHighlightEvent.Block event) {
        if (FocusCoordinatorBridge.hasOtherOwner(TableFocus.OWNER_ID)) return;
        if (TableCamera.ownsCamera()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderOverlayPre(RenderGuiOverlayEvent.Pre event) {
        if (FocusCoordinatorBridge.hasOtherOwner(TableFocus.OWNER_ID)) return;
        if (!TableFocus.isOwned() || !TableCamera.ownsCamera()) return;
        var id = event.getOverlay().id();
        if (id.equals(VanillaGuiOverlay.CROSSHAIR.id())
                || (TableFocus.stage() == TableFocus.Stage.WORKING && id.equals(VanillaGuiOverlay.HOTBAR.id()))
                || id.equals(VanillaGuiOverlay.ITEM_NAME.id())) {
            event.setCanceled(true);
        }
    }

    /** Keep transient advancement messages above the reward. Forge scopes the offset to this chat draw. */
    @SubscribeEvent
    public static void onChat(CustomizeGuiOverlayEvent.Chat event) {
        if (TableFocus.isOwned() && TableFocus.stage() == TableFocus.Stage.READING && !TableFocus.emergencyLinearFallback()) {
            event.setPosY(Math.min(event.getPosY(), Math.round(event.getWindow().getGuiScaledHeight() * 0.18f)));
        }
    }

    @SubscribeEvent
    public static void onRenderOverlayPost(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) return;
        TableFocus.ApproachHighlight hi = TableFocus.approachHighlight();
        if (hi == null) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        GuiGraphics g = event.getGuiGraphics();
        int cx = event.getWindow().getGuiScaledWidth() / 2;
        int cy = event.getWindow().getGuiScaledHeight() / 2 + 12;
        int tw = font.width(hi.verb());
        g.fill(cx - tw / 2 - 4, cy - 2, cx + tw / 2 + 4, cy + 10, 0x88121018);
        g.drawCenteredString(font, hi.verb(), cx, cy, hi.fuel() ? 0xFF9AC8FF : 0xFFF2DEAE);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide()) return;
        if (event.getLevel().getBlockState(event.getPos()).is(Blocks.ENCHANTING_TABLE)) {
            TableFocus.recordBlockUse(event.getPos(), event.getHand(), event.getItemStack(), event.getEntity().isShiftKeyDown());
        }
    }

    // ---- screen lifecycle & input ownership ----------------------------------------------------------------------

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        TableFocus.onScreenOpening(event.getNewScreen());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onScreenRenderPre(ScreenEvent.Render.Pre event) {
        if (TableFocus.hidesContainerScreen(event.getScreen())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (TableFocus.ownsScreen(event.getScreen())) {
            if (TableFocus.isOwned()) {
                TableInput.mousePressed(event.getMouseX(), event.getMouseY(), event.getButton());
            }
            event.setCanceled(true);
            return;
        }
        if (ritualScreen(event.getScreen())) {
            ClientRitualController.mousePressed(event.getButton());
            event.setCanceled(true);
            return;
        }
        // Discoverable switch back to Living Grimoire from classic screen mode before play.
        if (switchBtnW > 0 && event.getButton() == 0
                && event.getMouseX() >= switchBtnX && event.getMouseY() >= switchBtnY
                && event.getMouseX() < switchBtnX + switchBtnW && event.getMouseY() < switchBtnY + switchBtnH
                && TableFocus.context() != null && !ClientRitualController.isActive()) {
            TableFocus.togglePresentation();
            event.setCanceled(true);
            return;
        }
        if (event.getScreen().getClass() != EnchantmentScreen.class) return;
        EnchantmentScreen screen = (EnchantmentScreen) event.getScreen();
        LocalPlayer player = Minecraft.getInstance().player;
        EnchantmentMenu menu = screen.getMenu();
        for (int offer = 0; offer < 3; offer++) {
            double dx = event.getMouseX() - (screen.getGuiLeft() + ROW_X);
            double dy = event.getMouseY() - (screen.getGuiTop() + ROW_Y + ROW_H * offer);
            if (dx < 0 || dy < 0 || dx >= ROW_W || dy >= ROW_H) continue;
            // The same client-side check the screen makes before sending its packet; the server re-validates.
            if (shouldIntercept(player, menu, offer) && menu.clickMenuButton(player, offer)) {
                event.setCanceled(true);
                ClientRitualController.requestStart(menu.containerId, offer);
            }
            return;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (TableFocus.ownsScreen(event.getScreen())) {
            if (TableFocus.isOwned()) TableInput.mouseReleased(event.getButton());
            event.setCanceled(true);
            return;
        }
        if (!ritualScreen(event.getScreen())) return;
        ClientRitualController.mouseReleased(event.getButton());
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouseDragged(ScreenEvent.MouseDragged.Pre event) {
        if (TableFocus.ownsScreen(event.getScreen()) || ritualScreen(event.getScreen())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouseScrolled(ScreenEvent.MouseScrolled.Pre event) {
        if (TableFocus.ownsScreen(event.getScreen())) {
            if (TableFocus.isOwned()) TableInput.mouseScrolled(event.getScrollDelta());
            event.setCanceled(true);
            return;
        }
        if (ritualScreen(event.getScreen())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (TableFocus.ownsScreen(event.getScreen())) {
            if (TableFocus.isOwned()) {
                TableInput.keyPressed(event.getKeyCode(), event.getScanCode(), event.getModifiers());
            }
            event.setCanceled(true);
            return;
        }
        if (!ritualScreen(event.getScreen())) return;
        ClientRitualController.keyPressed(event.getKeyCode(), event.getScanCode());
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onKeyReleased(ScreenEvent.KeyReleased.Pre event) {
        if (TableFocus.ownsScreen(event.getScreen())) {
            if (TableFocus.isOwned()) {
                TableInput.keyReleased(event.getKeyCode(), event.getScanCode());
            }
            event.setCanceled(true);
            return;
        }
        if (!ritualScreen(event.getScreen())) return;
        ClientRitualController.keyReleased(event.getKeyCode(), event.getScanCode());
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onCharTyped(ScreenEvent.CharacterTyped.Pre event) {
        if (TableFocus.ownsScreen(event.getScreen()) || ritualScreen(event.getScreen())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRender(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        if (screen instanceof RitualPracticeScreen) return;
        switchBtnW = 0;

        // World-space owner renders its own minimal diegetic HUD; never let legacy screen panels double-draw!
        if (TableFocus.ownsScreen(screen)) {
            if (TableFocus.isOwned()) {
                TableHudOverlay.render(event.getGuiGraphics(), screen.width, screen.height, event.getMouseX(), event.getMouseY());
            }
            return;
        }

        // Frame-id guarded so RenderTickEvent + Render.Post never double-advance the clock.
        ClientRitualController.frame(TableFocus.renderFrameId());
        int w = screen.width, h = screen.height;
        switch (ClientRitualController.phase()) {
            case REQUESTED -> RitualRenderer.renderPending(event.getGuiGraphics(), w, h);
            case PLAYING, AWAITING_RESULT -> {
                ClientRitual ritual = ClientRitualController.ritual();
                if (ritual != null) RitualRenderer.renderRitual(event.getGuiGraphics(), ritual, w, h,
                        ClientRitualController.phase() == ClientRitualController.Phase.AWAITING_RESULT);
            }
            case RESULT -> {
                ResultView result = ClientRitualController.result();
                if (result != null) RitualRenderer.renderResult(event.getGuiGraphics(), result, w, h);
            }
            case IDLE -> {
                if (screen.getClass() == EnchantmentScreen.class && ClientConfig.get(ClientConfig.SHOW_OFFER_COMPLEXITY)
                        && ServerConfig.get(ServerConfig.PREVIEW_RITUAL_DIFFICULTY)) {
                    EnchantmentScreen es = (EnchantmentScreen) screen;
                    byte[] tiers = OfferPreview.get(es.getMenu().containerId);
                    if (tiers != null) RitualRenderer.renderOfferGauge(event.getGuiGraphics(), es.getGuiLeft(), es.getGuiTop(), tiers,
                            OfferPreview.locked(es.getMenu().containerId));
                }
                if (screen.getClass() == EnchantmentScreen.class && TableFocus.page() != null) {
                    var es = (EnchantmentScreen) screen;
                    var page = TableFocus.page();
                    int x = event.getMouseX() - es.getGuiLeft() - ROW_X;
                    int y = event.getMouseY() - es.getGuiTop() - ROW_Y;
                    if (es.getMenu().containerId == page.containerId() && x >= 0 && x < ROW_W && y >= 0
                            && y / ROW_H < page.offers().size()) {
                        var entry = page.offers().get(y / ROW_H);
                        if (entry.action() != ActionKind.EMPTY) {
                            var g = event.getGuiGraphics();
                            int right = es.getGuiLeft() + 176;
                            Font font = Minecraft.getInstance().font;
                            int top = Math.max(0, es.getGuiTop() - 21);
                            g.fill(right - 88, top, right, top + 20, 0xFF211925);
                            CostRow.quote(entry).draw(g, font, right - 44, top + 2, 88, false);
                            Component terms = GrimoirePages.disclosure(page, entry);
                            if (terms != null) {
                                int y0 = Math.min(h - 15, es.getGuiTop() + 168);
                                int half = Math.min(w / 2 - 4, font.width(terms) / 2 + 6);
                                g.fill(w / 2 - half, y0, w / 2 + half, y0 + 14, 0xFF211925);
                                g.drawCenteredString(font, terms, w / 2, y0 + 3, 0xFFF7E9C5);
                            }
                        }
                    }
                }
                if (TableFocus.context() != null && screen instanceof AbstractContainerScreen<?> cs
                        && cs.getMenu().containerId == TableFocus.context().containerId()) {
                    Font font = Minecraft.getInstance().font;
                    Component lbl = Component.translatable("immersive_enchanting.table.button.grimoire");
                    switchBtnW = Math.min(86, font.width(lbl) + 10);
                    switchBtnH = 15;
                    switchBtnX = cs.getGuiLeft();
                    switchBtnY = Math.max(2, cs.getGuiTop() - 18);
                    event.getGuiGraphics().fill(switchBtnX, switchBtnY, switchBtnX + switchBtnW, switchBtnY + switchBtnH, 0xCC181520);
                    event.getGuiGraphics().renderOutline(switchBtnX, switchBtnY, switchBtnW, switchBtnH, 0xAA9E8254);
                    event.getGuiGraphics().drawString(font, com.otectus.immersiveenchantment.client.render.VanillaGui.clipped(font, lbl, switchBtnW - 8), switchBtnX + 5, switchBtnY + 4, 0xFFF2E2BC, false);
                }
            }
        }
        Component message = ClientRitualController.message();
        if (message != null) RitualRenderer.renderToast(event.getGuiGraphics(), message, w, ClientRitualController.messageAlpha());
    }

    @SubscribeEvent
    public static void onTooltip(RenderTooltipEvent.Pre event) {
        Screen screen = Minecraft.getInstance().screen;
        if (screen != null && (ritualScreen(screen) || (TableFocus.ownsScreen(screen) && !TableFocus.drawerOpen()))) {
            event.setCanceled(true);
        }
    }

    /** Adds the complexity line to the vanilla offer tooltip ("Ritual: Expert"), under the clue. */
    @SubscribeEvent
    public static void onGatherTooltip(RenderTooltipEvent.GatherComponents event) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof EnchantmentScreen screen) || screen.getClass() != EnchantmentScreen.class) return;
        if (TableFocus.ownsScreen(screen) || ClientRitualController.isActive() || !ServerConfig.get(ServerConfig.PREVIEW_RITUAL_DIFFICULTY)) return;
        List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();
        if (elements.isEmpty()) return;
        Optional<FormattedText> first = elements.get(0).left();
        if (first.isEmpty() || !(first.get() instanceof Component c) || !(c.getContents() instanceof TranslatableContents t)
                || !"container.enchant.clue".equals(t.getKey())) return;
        byte[] tiers = OfferPreview.get(screen.getMenu().containerId);
        if (tiers == null) return;
        double mouseY = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
        int offer = (int) Math.floor((mouseY - screen.getGuiTop() - ROW_Y) / ROW_H);
        if (offer < 0 || offer >= tiers.length || tiers[offer] < 0) return;
        DifficultyTier tier = DifficultyTier.byIndex(tiers[offer]);
        StringBuilder gauge = new StringBuilder();
        for (int i = 0; i < 6; i++) gauge.append(i <= tier.index() ? '◆' : '◇');
        elements.add(1, Either.left(Component.translatable("immersive_enchanting.preview.tooltip",
                Component.translatable("immersive_enchanting.tier." + tier.id()), gauge.toString()).withStyle(ChatFormatting.GOLD)));
        Component denial = OfferPreview.denial(screen.getMenu().containerId, offer);
        if (denial != null) {
            elements.add(2, Either.left(Component.translatable("immersive_enchanting.preview.locked", denial).withStyle(ChatFormatting.RED)));
        }
    }

    @SubscribeEvent
    public static void onClosing(ScreenEvent.Closing event) {
        if (event.getScreen() instanceof RitualPracticeScreen) return;
        if (TableFocus.ownsScreen(event.getScreen()) || (event.getScreen() instanceof AbstractContainerScreen<?> cs
                && cs.getMenu() == TableFocus.menu())) {
            TableFocus.release(true);
        }
        if (ClientRitualController.isActive()) ClientRitualController.onScreenClosed();
        OfferPreview.clear();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        TableFocus.onLogout();
        TableInput.reset();
        ClientRitualController.onLogout();
        OfferPreview.clear();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            TableFocus.onLogout();
            TableInput.reset();
            ClientRitualController.onLogout();
            OfferPreview.clear();
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(ClientPlayerNetworkEvent.Clone event) {
        TableFocus.release(false);
        TableInput.reset();
        ClientRitualController.onLogout();
        OfferPreview.clear();
    }

    private EnchantmentScreenHooks() {}
}
