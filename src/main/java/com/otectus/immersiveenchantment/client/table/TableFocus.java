package com.otectus.immersiveenchantment.client.table;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.client.render.table.GrimoirePages;
import com.otectus.immersiveenchantment.client.render.table.TableSceneRenderer;
import com.otectus.immersiveenchantment.client.render.table.ItemReactionRenderer;
import com.otectus.immersiveenchanting.api.EnchantingContextAdapter;
import com.otectus.immersiveenchantment.client.ClientRitual;
import com.otectus.immersiveenchantment.client.ClientRitualController;
import com.otectus.immersiveenchantment.client.ResultView;
import com.otectus.immersiveenchantment.client.RitualSounds;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.enchanting.AdapterRegistry;
import com.otectus.immersiveenchantment.network.ModNetwork;
import com.otectus.immersiveenchantment.network.TableContextS2C;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C.ActionKind;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C.OfferEntry;
import com.otectus.immersiveenchantment.network.TableTransferC2S;
import com.otectus.immersiveenchantment.network.TableTransferResultS2C;
import com.otectus.immersiveenchantment.registry.ModSounds;
import com.otectus.immersiveenchantment.ritual.DifficultyTier;
import com.otectus.immersiveenchantment.ritual.InputRecord;
import com.otectus.immersiveenchantment.ritual.OutcomeRules;
import com.otectus.immersiveenchantment.ritual.ParamsResolver;
import com.otectus.immersiveenchantment.ritual.PatternGenerator;
import com.otectus.immersiveenchantment.ritual.PatternSetDef;
import com.otectus.immersiveenchantment.ritual.RitualParams;
import com.otectus.immersiveenchantment.ritual.ScoreResult;
import com.otectus.immersiveenchantment.table.TableFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnchantmentTableBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Single owner of the Living Grimoire world-space view while a supported enchanting menu (or local table rehearsal)
 * is open. Keeps the underlying {@link AbstractContainerScreen} and real {@code EnchantmentMenu} alive without
 * replacing or closing them, and delegates all timed ritual authority to {@link ClientRitualController}.
 */
public final class TableFocus {
    public static final String OWNER_ID = "immersive_enchanting";

    public enum Stage {
        ORDINARY,
        ATTACHING,
        WORKING,
        MOVING_TO_PLAY,
        PLAYING_OR_WAITING,
        READING
    }

    public enum PickPart {
        NONE,
        CRADLE,
        SOCKETS,
        BOOKMARK_0,
        BOOKMARK_1,
        BOOKMARK_2,
        SEAL,
        EXTRA_ACTION, ITEMS, READ, SCREEN;

        public int offerIndex() {
            return switch (this) {
                case BOOKMARK_0 -> 0;
                case BOOKMARK_1 -> 1;
                case BOOKMARK_2 -> 2;
                default -> -1;
            };
        }
    }

    public enum GestureKind { PLACE_TARGET, TAKE_TARGET, SEAT_FUEL, TAKE_FUEL }

    public record GestureAnim(ItemStack stack, GestureKind kind, long startMs, long durationMs) {
        public float progress(long nowMs) {
            if (durationMs <= 0L) return 1.0F;
            return Math.max(0.0F, Math.min(1.0F, (nowMs - startMs) / (float) durationMs));
        }
    }

    public record ApproachHighlight(BlockPos pos, boolean fuel, Component verb) {}

    private static final long ATTACH_TIMEOUT_MS = 350L;
    private static final long PENDING_CONTEXT_TTL_MS = 1500L;
    private static final long DIRECT_PLACE_WINDOW_MS = 650L;
    private static final long TRANSFER_TIMEOUT_MS = 3000L;

    private static Stage stage = Stage.ORDINARY;
    @Nullable private static Screen hostScreen;
    @Nullable private static AbstractContainerMenu hostMenu;
    @Nullable private static TableContextS2C context;
    @Nullable private static TableFrame frame;
    @Nullable private static TablePageUpdateS2C page;

    /** Short pending context cache in case TableContextS2C arrives a frame before ScreenEvent.Opening. */
    @Nullable private static TableContextS2C pendingContext;
    private static long pendingContextAtMs;
    private static long attachStartedAtMs;

    /** Session-scoped preference override toggled by the player without reopening the menu. */
    private static boolean preferScreenForOpen;
    /** True after an emergency mid-song handoff to screen mode; forces linear lanes for that session. */
    private static boolean emergencyLinearFallback;
    @Nullable private static String lastFallbackReason;

    /** Setup and inspection state. */
    private static int selectedPlayerSlot = -1;
    private static boolean drawerOpen;
    private static boolean drawerShowAll;
    private static int selectedOffer = -1;
    private static int hoveredOffer = -1;
    private static PickPart hoveredPart = PickPart.NONE;
    private static PickPart keyboardFocus = PickPart.NONE;
    private static boolean pageMagnified;
    private static int receiptScroll;
    private static boolean seenFourLaneHint;

    /** Frozen offer while camera arcs to play (no server ritual exists yet). */
    private static int frozenOfferIndex = -1;
    private static int frozenRevision = -1;
    private static boolean waitingForStartInputRelease;

    /** Transfer tracking (bounded to one in-flight gesture). */
    private static int nextOpId = 1;
    private static int pendingOpId = -1;
    private static long pendingOpSentMs;
    @Nullable private static TableTransferC2S.Verb pendingOpVerb;
    private static ItemStack pendingOpVisualStack = ItemStack.EMPTY;

    /** Short weighted gesture animations & confirmed item snapshot. */
    @Nullable private static GestureAnim activeGesture;
    private static ItemStack lastConfirmedTarget = ItemStack.EMPTY;
    private static float inheritedBookYaw;
    private static float inheritedBookOpen;
    private static long finishAnimStartMs = -1L;
    @Nullable private static ResultView finishResult;
    private static int completedCountThisOpen;

    /** Recent right-click on an enchanting block for single-gesture direct placement. */
    @Nullable private static BlockPos lastUsePos;
    @Nullable private static InteractionHand lastUseHand;
    private static ItemStack lastUseStack = ItemStack.EMPTY;
    private static boolean lastUseSneaking;
    private static long lastUseMs;
    private static boolean directPlaceAttempted;

    /** Local world-table practice (/ritualpractice [tier] when near an enchanting table). */
    private static boolean practiceMode;
    private static int practiceTier = 2;
    @Nullable private static ClientRitual practiceRitual;
    @Nullable private static ResultView practiceResult;
    private static ItemStack practiceTarget = ItemStack.EMPTY;
    @Nullable private static Screen practiceHostScreen;

    /** Diagnostics: monotonic render frame counter and narration de-dup. */
    private static long renderFrameId;
    private static String lastNarrated = "";

    static {
        ClientRitualController.setListeners(TableFocus::onAuthoritativeResult, TableFocus::onControllerReset);
    }

    // ---- state queries -------------------------------------------------------------------------------------------

    public static Stage stage() {
        return stage;
    }

    public static boolean isOwned() {
        return stage != Stage.ORDINARY && stage != Stage.ATTACHING;
    }

    public static boolean ownsScreen(@Nullable Screen screen) {
        if (screen == null) return false;
        if (practiceMode) return screen == practiceHostScreen && isOwned();
        return screen == hostScreen && (stage == Stage.ATTACHING || isOwned());
    }

    public static boolean hidesContainerScreen(@Nullable Screen screen) {
        if (screen == null) return false;
        if (practiceMode) return screen == practiceHostScreen && isOwned();
        return screen == hostScreen && (stage == Stage.ATTACHING || isOwned());
    }

    public static boolean isPracticeMode() {
        return practiceMode;
    }

    public static boolean emergencyLinearFallback() {
        return emergencyLinearFallback;
    }

    @Nullable
    public static TableFrame frame() {
        return frame;
    }

    @Nullable
    public static TableContextS2C context() {
        return context;
    }

    @Nullable
    public static TablePageUpdateS2C page() {
        return page;
    }

    @Nullable
    public static AbstractContainerMenu menu() {
        return hostMenu;
    }

    @Nullable
    public static ClientRitual activeRitual() {
        if (stage == Stage.READING) return null;
        return practiceMode ? practiceRitual : ClientRitualController.ritual();
    }

    @Nullable
    public static ResultView activeReceipt() {
        if (practiceMode) return practiceResult;
        return ClientRitualController.receipt();
    }

    public static boolean isInTimedRitual() {
        if (practiceMode) return practiceRitual != null && practiceResult == null;
        ClientRitualController.Phase p = ClientRitualController.phase();
        return p == ClientRitualController.Phase.REQUESTED
                || p == ClientRitualController.Phase.PLAYING
                || p == ClientRitualController.Phase.AWAITING_RESULT;
    }

    public static boolean isShowingPlayScene() {
        return stage == Stage.MOVING_TO_PLAY || stage == Stage.PLAYING_OR_WAITING;
    }

    public static int selectedPlayerSlot() {
        return selectedPlayerSlot;
    }

    public static void setSelectedPlayerSlot(int slot) {
        selectedPlayerSlot = slot;
    }

    public static boolean drawerOpen() {
        return drawerOpen;
    }

    public static void setDrawerOpen(boolean open) {
        drawerOpen = open;
    }

    public static boolean drawerShowAll() {
        return drawerShowAll;
    }

    public static void toggleDrawerShowAll() {
        drawerShowAll = !drawerShowAll;
    }

    public static int selectedOffer() {
        return selectedOffer;
    }

    public static int hoveredOffer() {
        return hoveredOffer;
    }

    public static PickPart hoveredPart() {
        return hoveredPart;
    }

    public static void setHoveredPart(PickPart part) {
        hoveredPart = part;
        hoveredOffer = part.offerIndex();
    }

    public static PickPart keyboardFocus() {
        return keyboardFocus;
    }

    public static void setKeyboardFocus(PickPart part) {
        keyboardFocus = part;
        if (part.offerIndex() >= 0) hoveredOffer = part.offerIndex();
    }

    public static boolean pageMagnified() {
        return pageMagnified;
    }

    public static void togglePageMagnified() {
        pageMagnified = !pageMagnified;
    }

    public static int receiptScroll() {
        return receiptScroll;
    }

    public static void scrollReceipt(int delta) {
        ResultView view = activeReceipt();
        receiptScroll = view == null ? 0 : Math.max(0, Math.min(view.lines().size() - 3, receiptScroll + delta));
    }

    public static boolean showFourLaneHint() {
        return !seenFourLaneHint && isOwned() && page != null && focusedOfferEntry() != null && focusedOfferEntry().tier() >= 2;
    }

    @Nullable
    public static OfferEntry focusedOfferEntry() {
        if (page == null) return null;
        int idx = hoveredOffer >= 0 ? hoveredOffer : selectedOffer;
        if (idx < 0 || idx >= page.offers().size()) return null;
        return page.offers().get(idx);
    }

    @Nullable
    public static OfferEntry selectedOfferEntry() {
        if (page == null || selectedOffer < 0 || selectedOffer >= page.offers().size()) return null;
        return page.offers().get(selectedOffer);
    }

    @Nullable
    public static GestureAnim activeGesture() {
        if (activeGesture == null) return null;
        if (activeGesture.progress(System.currentTimeMillis()) >= 1.0F) {
            activeGesture = null;
            return null;
        }
        return activeGesture;
    }

    public static float inheritedBookYaw() {
        return inheritedBookYaw;
    }

    public static float inheritedBookOpen() {
        return inheritedBookOpen;
    }

    public static long finishAnimStartMs() {
        return finishAnimStartMs;
    }

    @Nullable
    public static ResultView finishResult() {
        return finishResult;
    }

    @Nullable
    public static String lastFallbackReason() {
        return lastFallbackReason;
    }

    public static long renderFrameId() {
        return renderFrameId;
    }

    public static long nextRenderFrame() {
        return ++renderFrameId;
    }

    /** Current synchronized target stack (retaining last confirmed visual during result/slot reconciliation). */
    public static ItemStack targetStack() {
        if (practiceMode) return practiceTarget;
        if (hostMenu != null && context != null && context.targetSlot() < hostMenu.slots.size()) {
            ItemStack live = hostMenu.getSlot(context.targetSlot()).getItem();
            if (!live.isEmpty()) {
                if (!ItemStack.matches(live, lastConfirmedTarget)) lastConfirmedTarget = live.copy();
                return live;
            }
            // If we just received a result on this frame, keep last confirmed target briefly only while awaiting slot sync.
            if (stage == Stage.PLAYING_OR_WAITING && !lastConfirmedTarget.isEmpty()) {
                return lastConfirmedTarget;
            }
            lastConfirmedTarget = ItemStack.EMPTY;
            return ItemStack.EMPTY;
        }
        return ItemStack.EMPTY;
    }

    private static final class PracticeFuel {
        static final ItemStack STACK = new ItemStack(Items.LAPIS_LAZULI, 3);
    }

    public static ItemStack fuelStack() {
        if (practiceMode) return PracticeFuel.STACK;
        if (hostMenu != null && context != null && context.fuelSlot() < hostMenu.slots.size()) {
            return hostMenu.getSlot(context.fuelSlot()).getItem();
        }
        return ItemStack.EMPTY;
    }

    public static boolean isPendingTransfer() {
        if (pendingOpId < 0) return false;
        if (System.currentTimeMillis() - pendingOpSentMs > TRANSFER_TIMEOUT_MS) {
            pendingOpId = -1;
            pendingOpVerb = null;
            pendingOpVisualStack = ItemStack.EMPTY;
            return false;
        }
        return true;
    }

    // ---- screen lifecycle & packet hooks -------------------------------------------------------------------------

    public static void recordBlockUse(BlockPos pos, InteractionHand hand, ItemStack held, boolean sneaking) {
        lastUsePos = pos.immutable();
        lastUseHand = hand;
        lastUseStack = held.copy();
        lastUseSneaking = sneaking;
        lastUseMs = System.currentTimeMillis();
        directPlaceAttempted = false;
    }

    /** Called on {@code ScreenEvent.Opening}. Starts a short transparent attach window for known table screens. */
    public static void onScreenOpening(Screen newScreen) {
        if (practiceMode && newScreen != practiceHostScreen) {
            release(false);
        }
        if (!(newScreen instanceof AbstractContainerScreen<?> containerScreen)) {
            if (stage != Stage.ORDINARY && !practiceMode) release(false);
            return;
        }
        AbstractContainerMenu menu = containerScreen.getMenu();
        if (!ServerConfig.get(ServerConfig.ENABLED)) {
            preferScreenForOpen = true;
            return;
        }
        Optional<EnchantingContextAdapter> owner = AdapterRegistry.findForMenu(menu);
        if (owner.isEmpty() || !owner.get().supportsPhysicalTableClient(menu)) {
            return;
        }
        preferScreenForOpen = ClientConfig.presentation() == ClientConfig.TablePresentation.SCREEN;
        emergencyLinearFallback = false;
        hostScreen = containerScreen;
        hostMenu = menu;
        stage = preferScreenForOpen ? Stage.ORDINARY : Stage.ATTACHING;
        attachStartedAtMs = System.currentTimeMillis();
        completedCountThisOpen = 0;

        if (pendingContext != null
                && System.currentTimeMillis() - pendingContextAtMs <= PENDING_CONTEXT_TTL_MS
                && pendingContext.active()
                && pendingContext.containerId() == menu.containerId) {
            TableContextS2C ready = pendingContext;
            pendingContext = null;
            onTableContext(ready);
        }
    }

    public static void onTableContext(TableContextS2C msg) {
        if (!msg.active()) {
            if (context != null && context.openToken().equals(msg.openToken())) {
                release(true);
            }
            if (pendingContext != null && pendingContext.openToken().equals(msg.openToken())) {
                pendingContext = null;
            }
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(msg.dimension())) return;

        if (hostMenu != null && hostScreen != null && hostMenu.containerId == msg.containerId()) {
            if (preferScreenForOpen) {
                context = msg;
                frame = new TableFrame(msg.pos(), msg.approachSide(), msg.surfaceHeight());
                return;
            }
            attach(msg);
        } else {
            // Arrived before ScreenEvent.Opening; hold briefly.
            pendingContext = msg;
            pendingContextAtMs = System.currentTimeMillis();
        }
    }

    private static void attach(TableContextS2C msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || hostMenu == null || hostScreen == null) {
            release(false);
            return;
        }
        context = msg;
        frame = new TableFrame(msg.pos(), msg.approachSide(), msg.surfaceHeight());
        TableSceneRenderer.resetBook();
        captureIdleBookPose(mc, msg.pos());
        FocusCoordinatorBridge.acquire(OWNER_ID, TableFocus::forceAbortFocus);
        if (!TableCamera.begin(frame, 4)) {
            String reason = TableCamera.lastFallbackReason();
            fallbackBeforePlay(reason != null ? reason : "camera_unreadable");
            return;
        }
        stage = Stage.WORKING;
        selectedPlayerSlot = -1;
        drawerOpen = false;
        selectedOffer = -1;
        hoveredOffer = -1;
        hoveredPart = PickPart.NONE;
        keyboardFocus = PickPart.NONE;
        pageMagnified = false;
        receiptScroll = 0;
        lastConfirmedTarget = ItemStack.EMPTY;
        finishAnimStartMs = -1L;
        finishResult = null;
        tryDirectPlacementOnOpen(mc);
    }

    private static void captureIdleBookPose(Minecraft mc, BlockPos pos) {
        inheritedBookYaw = frame != null ? frame.frameYawDegrees() : 0.0F;
        inheritedBookOpen = 0.0F;
        if (mc.level == null) return;
        BlockEntity be = mc.level.getBlockEntity(pos);
        if (be instanceof EnchantmentTableBlockEntity table) {
            inheritedBookYaw = (float) Math.toDegrees(table.rot);
            inheritedBookOpen = table.open;
        }
    }

    /** Optional single-gesture direct placement when the player right-clicked the table with a clear valid item. */
    private static void tryDirectPlacementOnOpen(Minecraft mc) {
        if (directPlaceAttempted || context == null || hostMenu == null || mc.player == null) return;
        directPlaceAttempted = true;
        if (lastUsePos == null || !lastUsePos.equals(context.pos())) return;
        if (System.currentTimeMillis() - lastUseMs > DIRECT_PLACE_WINDOW_MS || lastUseSneaking) return;
        if (lastUseStack.isEmpty() || lastUseHand == null) return;
        int sourceSlot = lastUseHand == InteractionHand.MAIN_HAND ? mc.player.getInventory().selected : Inventory.SLOT_OFFHAND;
        ItemStack live = mc.player.getInventory().getItem(sourceSlot);
        if (live.isEmpty() || !ItemStack.isSameItemSameTags(live, lastUseStack)) return;

        var targetSlot = hostMenu.getSlot(context.targetSlot());
        var fuelSlot = hostMenu.getSlot(context.fuelSlot());
        boolean fitsFuel = fuelSlot.mayPlace(live);
        boolean fitsTarget = targetSlot.mayPlace(live.copyWithCount(1)) && (live.isEnchantable() || live.is(Items.BOOK));
        if (fitsFuel && fitsTarget) return; // ambiguous: open ready with highlight instead of guessing

        if (fitsFuel && fuelSlot.getItem().getCount() < 3) {
            sendTransfer(TableTransferC2S.Verb.SEAT_FUEL_TO_THREE, sourceSlot, live);
        } else if (fitsTarget && !targetSlot.hasItem()) {
            sendTransfer(TableTransferC2S.Verb.PLACE_TARGET, sourceSlot, live);
        }
    }

    public static void onTablePageUpdate(TablePageUpdateS2C msg) {
        if (context == null || !context.openToken().equals(msg.openToken())) return;
        if (msg.containerId() != context.containerId() || msg.revision() < context.revision()) return;
        TablePageUpdateS2C prev = page;
        page = msg;
        context = new TableContextS2C(context.openToken(), context.containerId(), context.active(),
                context.dimension(), context.pos(), context.approachSide(), context.surfaceHeight(),
                context.targetSlot(), context.fuelSlot(), context.persistentInventory(),
                context.adapterId(), msg.revision());

        // The revision covers target fingerprint, quote, fuel, rules, player level and data generation.
        if (prev == null || !prev.equals(msg)) {
            if (stage == Stage.MOVING_TO_PLAY) {
                cancelMoveToPlay();
                Component changed = Component.translatable("immersive_enchanting.table.offer_changed");
                ClientRitualController.showMessage(changed);
                narrate(changed);
            }
            selectedOffer = -1;
            setHoveredPart(PickPart.NONE);
            if (keyboardFocus.offerIndex() >= 0 || keyboardFocus == PickPart.SEAL) keyboardFocus = PickPart.NONE;
        }
        // Clear uncommitted pointer selection if the player's selected slot emptied on server sync.
        Minecraft mc = Minecraft.getInstance();
        if (selectedPlayerSlot >= 0 && mc.player != null) {
            if (mc.player.getInventory().getItem(selectedPlayerSlot).isEmpty()) {
                selectedPlayerSlot = -1;
            }
        }
    }

    public static void onTableTransferResult(TableTransferResultS2C msg) {
        if (context == null || !context.openToken().equals(msg.openToken())) return;
        if (msg.operationId() != pendingOpId) return;
        if (msg.revision() > context.revision()) {
            context = new TableContextS2C(context.openToken(), context.containerId(), context.active(),
                    context.dimension(), context.pos(), context.approachSide(), context.surfaceHeight(),
                    context.targetSlot(), context.fuelSlot(), context.persistentInventory(),
                    context.adapterId(), msg.revision());
        }
        TableTransferC2S.Verb verb = pendingOpVerb;
        ItemStack stack = pendingOpVisualStack;
        pendingOpId = -1;
        pendingOpVerb = null;
        pendingOpVisualStack = ItemStack.EMPTY;

        if (!msg.accepted()) {
            if (msg.reason() != null) {
                ClientRitualController.showMessage(msg.reason());
                narrate(msg.reason());
            }
            return;
        }
        selectedPlayerSlot = -1;
        if (verb != null) {
            long now = System.currentTimeMillis();
            if (verb == TableTransferC2S.Verb.TAKE_TARGET || verb == TableTransferC2S.Verb.PLACE_TARGET
                    || verb == TableTransferC2S.Verb.SWAP_TARGET) {
                finishResult = null;
                finishAnimStartMs = -1;
                ItemReactionRenderer.reset();
                selectedOffer = -1;
                receiptScroll = 0;
            }
            switch (verb) {
                case PLACE_TARGET, SWAP_TARGET -> {
                    activeGesture = new GestureAnim(stack.copyWithCount(1), GestureKind.PLACE_TARGET, now, 220L);
                    RitualSounds.tablePlace(stack.is(Items.BOOK) || stack.is(Items.ENCHANTED_BOOK));
                    ClientRitualController.clearReceipt();
                }
                case TAKE_TARGET -> {
                    activeGesture = new GestureAnim(stack.copyWithCount(1), GestureKind.TAKE_TARGET, now, 200L);
                    RitualSounds.tableTake();
                    selectedOffer = -1;
                    if (stage == Stage.READING) {
                        ClientRitualController.tryDismissResult();
                        ClientRitualController.clearReceipt();
                        stage = Stage.WORKING;
                    }
                }
                case SEAT_FUEL_TO_THREE, SEAT_FUEL_ONE, SEAT_FUEL_STACK -> {
                    activeGesture = new GestureAnim(stack.copyWithCount(1), GestureKind.SEAT_FUEL, now, 180L);
                    int count = fuelStack().getCount();
                    RitualSounds.tableSeatFuel(Math.min(3, count + 1));
                }
                case TAKE_FUEL_ONE, TAKE_FUEL_ALL -> {
                    activeGesture = new GestureAnim(stack.copyWithCount(1), GestureKind.TAKE_FUEL, now, 180L);
                    RitualSounds.tableTake();
                }
                case TABLE_ACTION -> {
                    RitualSounds.tablePage();
                    selectedOffer = -1;
                }
            }
        }
    }

    // ---- setup & start actions -----------------------------------------------------------------------------------

    public static void sendTransfer(TableTransferC2S.Verb verb, int playerSlot, ItemStack visualStack) {
        if (practiceMode || context == null || isInTimedRitual() || stage == Stage.MOVING_TO_PLAY || isPendingTransfer()) return;
        int opId = nextOpId++;
        pendingOpId = opId;
        pendingOpSentMs = System.currentTimeMillis();
        pendingOpVerb = verb;
        pendingOpVisualStack = visualStack.copy();
        ModNetwork.sendToServer(TableTransferC2S.slotOp(context.openToken(), context.revision(), opId, verb, playerSlot));
    }

    public static void sendExtraAction(int buttonId) {
        if (practiceMode || context == null || isInTimedRitual() || stage == Stage.MOVING_TO_PLAY || isPendingTransfer()) return;
        int opId = nextOpId++;
        pendingOpId = opId;
        pendingOpSentMs = System.currentTimeMillis();
        pendingOpVerb = TableTransferC2S.Verb.TABLE_ACTION;
        pendingOpVisualStack = ItemStack.EMPTY;
        ModNetwork.sendToServer(TableTransferC2S.action(context.openToken(), context.revision(), opId, buttonId));
    }

    public static void selectBookmark(int offerIndex) {
        if (stage != Stage.WORKING || isPendingTransfer() || ClientRitualController.isActive()
                || page == null || offerIndex < 0 || offerIndex >= page.offers().size()
                || page.offers().get(offerIndex).action() == ActionKind.EMPTY) return;
        selectedOffer = offerIndex;
        RitualSounds.tableBookmark(offerIndex);
        if (page != null && offerIndex < page.offers().size()) {
            OfferEntry e = page.offers().get(offerIndex);
            if (e.tier() >= 2) seenFourLaneHint = true;
            narrate(GrimoirePages.describe(e));
        }
    }

    /** Second distinct press on the embossed seal. */
    public static void pressSeal() {
        if (stage != Stage.WORKING || context == null || hostMenu == null || page == null) return;
        if (ClientRitualController.isActive() || isPendingTransfer() || page.revision() != context.revision()) return;
        OfferEntry entry = selectedOfferEntry();
        if (entry == null) return;
        if (entry.action() == ActionKind.LOCKED) {
            Component msg = entry.denial() != null ? entry.denial() : Component.translatable("immersive_enchanting.abort.denied_by_mod");
            ClientRitualController.showMessage(msg);
            narrate(msg);
            return;
        }
        if (entry.action() == ActionKind.UNFUNDED) {
            Component msg = entry.missingReason() != null ? entry.missingReason() : Component.translatable("immersive_enchanting.abort.cannot_afford");
            ClientRitualController.showMessage(msg);
            narrate(msg);
            return;
        }
        if (entry.action() == ActionKind.EMPTY) return;

        RitualSounds.tableSeal();
        drawerOpen = false;
        selectedPlayerSlot = -1;
        pageMagnified = false;
        ClientRitualController.clearReceipt();

        if (entry.action() == ActionKind.DIRECT_BYPASS) {
            // Honest direct bypass: skip overhead rhythm camera and request direct execution.
            ClientRitualController.requestStart(hostMenu.containerId, entry.index(), context.openToken(), context.revision());
            return;
        }

        // Freeze selected offer & revision, move camera to overhead play shot BEFORE sending StartRitualC2S!
        int expectedAnchors = entry.tier() >= 2 || entry.tier() < 0 ? 4 : 3;
        if (!TableCamera.moveToPlay(expectedAnchors)) {
            fallbackBeforePlay(TableCamera.lastFallbackReason() != null ? TableCamera.lastFallbackReason() : "play_camera_obstructed");
            return;
        }
        frozenOfferIndex = entry.index();
        frozenRevision = context.revision();
        waitingForStartInputRelease = true;
        stage = Stage.MOVING_TO_PLAY;
    }

    public static void notifyStartInputReleased() {
        waitingForStartInputRelease = false;
    }

    public static void cancelMoveToPlay() {
        if (stage != Stage.MOVING_TO_PLAY) return;
        frozenOfferIndex = -1;
        frozenRevision = -1;
        waitingForStartInputRelease = false;
        stage = Stage.WORKING;
        TableCamera.moveToReadback(true);
    }

    public static void togglePresentation() {
        if (isInTimedRitual() || stage == Stage.MOVING_TO_PLAY || practiceMode) return;
        if (isOwned()) {
            preferScreenForOpen = true;
            TableInput.reset();
            TableCamera.release(false);
            stage = Stage.ORDINARY;
            ClientRitualController.showMessage(Component.translatable("immersive_enchanting.table.switched_screen"));
        } else if (context != null && hostScreen != null && hostMenu != null) {
            preferScreenForOpen = false;
            int previous = selectedOffer;
            attach(context);
            selectedOffer = previous;
        }
    }

    // ---- local world-table rehearsal (/ritualpractice [tier]) ----------------------------------------------------

    /**
     * Attempts to launch a local world-table rehearsal at a nearby enchanting table.
     * Returns true if launched in world space; false if caller should fall back to {@code RitualPracticeScreen}.
     */
    public static boolean tryStartWorldPractice(int tier, BlockPos tablePos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || ClientRitualController.isActive()) return false;
        if (ClientConfig.presentation() == ClientConfig.TablePresentation.SCREEN) return false;
        if (!mc.level.getBlockState(tablePos).is(Blocks.ENCHANTING_TABLE)) return false;

        var approach = TableFrame.resolveApproach(tablePos, mc.player.position(), mc.player.getLookAngle());
        TableFrame practiceFrame = TableFrame.standard(tablePos, approach);
        FocusCoordinatorBridge.acquire(OWNER_ID, TableFocus::forceAbortFocus);
        if (!TableCamera.begin(practiceFrame, tier >= 2 ? 4 : 3)) {
            FocusCoordinatorBridge.release(OWNER_ID);
            return false;
        }
        if (!TableCamera.moveToPlay(tier >= 2 ? 4 : 3)) {
            TableCamera.hardReset();
            return false;
        }

        practiceMode = true;
        practiceTier = Math.max(0, Math.min(5, tier));
        frame = practiceFrame;
        context = null;
        page = null;
        ItemStack held = mc.player.getMainHandItem();
        practiceTarget = (!held.isEmpty() && (held.isEnchantable() || held.is(Items.BOOK)))
                ? held.copyWithCount(1) : new ItemStack(Items.DIAMOND_SWORD);
        practiceRitual = null;
        practiceResult = null;
        finishAnimStartMs = -1L;
        finishResult = null;
        stage = Stage.MOVING_TO_PLAY;
        practiceHostScreen = new PracticeHostScreen();
        mc.setScreen(practiceHostScreen);
        return true;
    }

    public static void restartWorldPractice() {
        if (!practiceMode || frame == null) return;
        practiceResult = null;
        practiceRitual = null;
        finishAnimStartMs = -1L;
        finishResult = null;
        emergencyLinearFallback = false;
        if (!TableCamera.moveToPlay(practiceTier >= 2 ? 4 : 3)) {
            release(false);
            return;
        }
        stage = Stage.MOVING_TO_PLAY;
    }

    private static void launchPracticeRitual() {
        DifficultyTier t = DifficultyTier.byIndex(practiceTier);
        double score = (t.lowScore() + t.highScore()) / 2.0;
        ParamsResolver.Tuning tuning = new ParamsResolver.Tuning(1.0, 1.0, 1.0,
                Math.min(1.25, ClientConfig.get(ClientConfig.TIMING_ASSIST)), 96, 25.0);
        RitualParams params = ParamsResolver.resolve(PatternSetDef.DEFAULT, score, tuning, ParamsResolver.Shaping.NONE);
        long seed = System.nanoTime();
        practiceResult = null;
        practiceRitual = new ClientRitual(params, PatternGenerator.generate(params, seed),
                ImmersiveEnchantment.id("arcane"), null, -1, new ClientRitual.Host() {
            @Override
            public void sendInputs(int sequence, List<InputRecord> inputs, boolean complete) {}

            @Override
            public void cancel() {
                release(true);
                Minecraft mc = Minecraft.getInstance();
                if (mc.screen == practiceHostScreen) mc.setScreen(null);
            }

            @Override
            public void finished(ClientRitual finished, ScoreResult local) {
                practiceResult = ResultView.practice(OutcomeRules.DEFAULT.band(local.finalScore()), local);
                onAuthoritativeResult(practiceResult);
                RitualSounds.result(practiceResult.band());
            }
        });
        stage = Stage.PLAYING_OR_WAITING;
        RitualSounds.play(ModSounds.RITUAL_BEGIN.get(), 1.0F);
    }

    /** Lightweight non-pausing transparent host screen for world-table rehearsal. */
    public static final class PracticeHostScreen extends Screen {
        PracticeHostScreen() {
            super(Component.translatable("immersive_enchanting.practice.title"));
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public boolean shouldCloseOnEsc() {
            return false;
        }
    }

    // ---- per-frame and per-tick lifecycle ------------------------------------------------------------------------

    /** Called once per rendered client frame before scene rendering. */
    public static void onRenderFrame(long frameId) {
        if (practiceMode) {
            if (practiceRitual != null && practiceResult == null) {
                practiceRitual.update();
            }
        } else {
            ClientRitualController.frame(frameId);
        }

        if (stage == Stage.ATTACHING) {
            if (System.currentTimeMillis() - attachStartedAtMs > ATTACH_TIMEOUT_MS) {
                // Server did not confirm a physical table in time: reveal the untouched original screen.
                stage = Stage.ORDINARY;
            }
            return;
        }

        if (stage == Stage.MOVING_TO_PLAY) {
            Minecraft mc = Minecraft.getInstance();
            if (TableCamera.isPlayShotArrived() && TableProjector.isValid()
                    && (mc.isWindowActive() || practiceMode || !isRealInputWaiting())
                    && !waitingForStartInputRelease) {
                if (practiceMode) {
                    launchPracticeRitual();
                } else if (context != null && hostMenu != null && frozenOfferIndex >= 0) {
                    int offer = frozenOfferIndex;
                    int rev = frozenRevision;
                    frozenOfferIndex = -1;
                    frozenRevision = -1;
                    stage = Stage.PLAYING_OR_WAITING;
                    ClientRitualController.requestStart(hostMenu.containerId, offer, context.openToken(), rev);
                }
            }
        } else if (stage == Stage.PLAYING_OR_WAITING && !practiceMode) {
            if (ClientRitualController.phase() == ClientRitualController.Phase.IDLE) {
                stage = Stage.WORKING;
                TableCamera.moveToReadback(true);
            }
        }
    }

    private static boolean isRealInputWaiting() {
        return waitingForStartInputRelease;
    }

    /** Client-tick watchdog for lost ownership, distance, death, dimension change and cleanup. */
    public static void onClientTick() {
        ObservedTables.tick();
        if (stage == Stage.ORDINARY) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || mc.getCameraEntity() != mc.player) {
            release(false);
            return;
        }
        if (mc.player.hurtTime > 0) {
            boolean wasPractice = practiceMode;
            Screen oldPractice = practiceHostScreen;
            release(false);
            if (wasPractice) {
                if (mc.screen == oldPractice) mc.setScreen(null);
            } else {
                mc.player.closeContainer();
            }
            return;
        }
        if (practiceMode) {
            if (mc.screen != practiceHostScreen || frame == null
                    || !mc.level.getBlockState(frame.pos()).is(Blocks.ENCHANTING_TABLE)
                    || mc.player.distanceToSqr(frame.origin()) > 49.0) {
                boolean close = mc.screen == practiceHostScreen;
                release(false);
                if (close) mc.setScreen(null);
            }
            return;
        }
        if (mc.screen != hostScreen || mc.player.containerMenu != hostMenu) {
            release(false);
            return;
        }
        if (frame != null && (mc.level.getBlockState(frame.pos()).isAir() || mc.player.distanceToSqr(frame.origin()) > 64.0)) {
            release(false);
        }
    }

    /** Called by renderer if camera hook was lost/overridden or an unrecoverable render error occurred. */
    public static void fallbackMidSong(String reason) {
        lastFallbackReason = reason;
        ImmersiveEnchantment.LOGGER.warn("Immersive Enchantment falling back to screen mode ({})", reason);
        if (practiceMode) {
            if (practiceRitual != null) {
                emergencyLinearFallback = true;
                TableCamera.hardReset();
                return;
            }
            int t = practiceTier;
            release(false);
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new com.otectus.immersiveenchantment.client.RitualPracticeScreen(t));
            return;
        }
        TableCamera.hardReset();
        stage = Stage.ORDINARY;
        preferScreenForOpen = true;
        if (ClientRitualController.isActive()) {
            emergencyLinearFallback = true;
        }
        ClientRitualController.showMessage(Component.translatable("immersive_enchanting.table.fallback"));
    }

    private static void fallbackBeforePlay(String reason) {
        lastFallbackReason = reason;
        TableCamera.hardReset();
        stage = Stage.ORDINARY;
        preferScreenForOpen = true;
        if (ClientConfig.presentation() == ClientConfig.TablePresentation.CINEMATIC) {
            ClientRitualController.showMessage(Component.translatable("immersive_enchanting.table.camera_blocked"));
        }
    }

    private static void onAuthoritativeResult(ResultView view) {
        if (!isOwned()) return;
        finishResult = view;
        finishAnimStartMs = System.currentTimeMillis();
        receiptScroll = 0;
        stage = Stage.READING;
        boolean shorten = completedCountThisOpen++ > 0;
        if (!emergencyLinearFallback) TableCamera.moveToReadback(shorten);
        var receipt = Component.translatable("immersive_enchanting.result." + view.band().id());
        for (var line : view.lines()) receipt.append(" ").append(switch (line.fate()) {
            case KEPT -> Component.translatable("immersive_enchanting.result.kept", line.name());
            case WEAKENED -> ResultView.name(line.id(), line.toLevel());
            case LOST -> Component.translatable("immersive_enchanting.result.lost", line.name());
        });
        if (!view.practice()) receipt.append(" ").append(com.otectus.immersiveenchantment.client.render.table.CostRow.spent(view).description());
        narrate(receipt);
    }

    private static void onControllerReset() {
        emergencyLinearFallback = false;
        if (practiceMode) return;
        if (stage == Stage.PLAYING_OR_WAITING || stage == Stage.READING) {
            boolean returningFromPlay = stage == Stage.PLAYING_OR_WAITING;
            stage = Stage.WORKING;
            if (returningFromPlay) TableCamera.moveToReadback(true);
        }
    }

    /** Immediately aborts active table focus or camera exit glide when preempted by another focus owner. */
    public static void forceAbortFocus() {
        Minecraft mc = Minecraft.getInstance();
        boolean wasPractice = practiceMode;
        Screen oldPractice = practiceHostScreen;
        Screen oldHost = hostScreen;
        release(false);
        if (wasPractice) {
            if (mc != null && mc.screen == oldPractice) mc.setScreen(null);
        } else if (oldHost != null && mc != null && mc.screen == oldHost && mc.player != null) {
            mc.player.closeContainer();
        }
        if (ClientRitualController.isActive()) ClientRitualController.onScreenClosed();
    }

    /** Single idempotent cleanup path releasing camera, input, buffers and state. */
    public static void release(boolean smooth) {
        TableInput.reset();
        TableSceneRenderer.resetBook();
        ItemReactionRenderer.reset();
        TableCamera.release(smooth);
        if (!TableCamera.isOverriding()) FocusCoordinatorBridge.release(OWNER_ID);
        TableProjector.clear();
        stage = Stage.ORDINARY;
        hostScreen = null;
        hostMenu = null;
        context = null;
        frame = null;
        page = null;
        selectedPlayerSlot = -1;
        drawerOpen = false;
        selectedOffer = -1;
        hoveredOffer = -1;
        hoveredPart = PickPart.NONE;
        keyboardFocus = PickPart.NONE;
        frozenOfferIndex = -1;
        frozenRevision = -1;
        waitingForStartInputRelease = false;
        pendingOpId = -1;
        pendingOpVerb = null;
        pendingOpVisualStack = ItemStack.EMPTY;
        activeGesture = null;
        lastConfirmedTarget = ItemStack.EMPTY;
        finishAnimStartMs = -1L;
        finishResult = null;
        practiceMode = false;
        practiceRitual = null;
        practiceResult = null;
        practiceTarget = ItemStack.EMPTY;
        practiceHostScreen = null;
        emergencyLinearFallback = false;
    }

    public static void onLogout() {
        release(false);
        pendingContext = null;
        ObservedTables.clear();
        RitualSounds.stopAll();
    }

    /** Approach highlight when targeting an eligible enchanting table in ordinary gameplay (no camera pull). */
    @Nullable
    public static ApproachHighlight approachHighlight() {
        if (stage != Stage.ORDINARY || !ServerConfig.get(ServerConfig.ENABLED)
                || ClientConfig.presentation() == ClientConfig.TablePresentation.SCREEN) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.screen != null) return null;
        HitResult hit = mc.hitResult;
        if (!(hit instanceof BlockHitResult bhr) || hit.getType() != HitResult.Type.BLOCK) return null;
        BlockPos pos = bhr.getBlockPos();
        if (!mc.level.getBlockState(pos).is(Blocks.ENCHANTING_TABLE)) return null;
        if (mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 25.0) return null;
        ItemStack held = mc.player.getMainHandItem();
        if (held.isEmpty()) held = mc.player.getOffhandItem();
        if (held.isEmpty()) {
            return new ApproachHighlight(pos, false, Component.translatable("immersive_enchanting.approach.open"));
        }
        boolean isFuel = held.is(net.minecraftforge.common.Tags.Items.ENCHANTING_FUELS) || held.is(Items.LAPIS_LAZULI);
        if (isFuel) {
            return new ApproachHighlight(pos, true, Component.translatable("immersive_enchanting.approach.seat_fuel"));
        }
        if (held.isEnchantable() || held.is(Items.BOOK)) {
            return new ApproachHighlight(pos, false, Component.translatable("immersive_enchanting.approach.place_item"));
        }
        return new ApproachHighlight(pos, false, Component.translatable("immersive_enchanting.approach.open"));
    }

    public static void narrate(Component text) {
        if (text == null) return;
        String s = text.getString();
        if (s.isEmpty() || s.equals(lastNarrated)) return;
        lastNarrated = s;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getNarrator() != null && mc.getNarrator().isActive()) {
            mc.getNarrator().sayNow(text);
        }
    }

    private TableFocus() {}
}
