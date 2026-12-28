package com.otectus.immersiveenchantment.session;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchanting.api.AbortReason;
import com.otectus.immersiveenchanting.api.EnchantingContextAdapter;
import com.otectus.immersiveenchanting.api.ItemFingerprint;
import com.otectus.immersiveenchanting.api.OfferSnapshot;
import com.otectus.immersiveenchanting.api.TablePresentationCapability;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.enchanting.AdapterRegistry;
import com.otectus.immersiveenchantment.enchanting.OfferPlanner;
import com.otectus.immersiveenchantment.enchanting.RitualPolicy;
import com.otectus.immersiveenchantment.network.ModNetwork;
import com.otectus.immersiveenchantment.network.OfferDifficultyS2C;
import com.otectus.immersiveenchantment.network.TableContextS2C;
import com.otectus.immersiveenchantment.network.TableDisplaySyncS2C.PublicPhase;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C.ActionKind;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C.OfferEntry;
import com.otectus.immersiveenchantment.network.TableTransferC2S;
import com.otectus.immersiveenchantment.network.TableTransferResultS2C;
import com.otectus.immersiveenchantment.table.TableFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Authoritative per-player physical table context, revisioned slot transfers, and decoupled offer-page summaries.
 *
 * <p>Every table open receives a fresh {@code openToken}, verified adapter capability, immutable block position,
 * frozen approach side and monotonic revision. Transfers validate every precondition before mutating anything and
 * operate solely on the owning menu's real target and fuel slots plus legal player inventory slots.
 */
public final class TableContextService {
    private static final double MAX_REACH_SQ = 64.0;
    private static final int RECENT_OP_CAPACITY = 64;
    private static final int MAX_OPS_PER_SECOND = 16;

    public static final class Context {
        final UUID openToken = UUID.randomUUID();
        final UUID playerId;
        final AbstractContainerMenu menu;
        final int containerId;
        final ResourceLocation dimension;
        final BlockPos pos;
        final EnchantingContextAdapter adapter;
        final TablePresentationCapability capability;
        final Direction approachSide;
        final int targetSlotIndex;
        final int fuelSlotIndex;
        int revision = 1;
        long lastPageKey = Long.MIN_VALUE;
        long lastLegacyPreviewKey = Long.MIN_VALUE;
        final ArrayDeque<Integer> recentOpsOrder = new ArrayDeque<>();
        final Set<Integer> recentOps = new HashSet<>();
        long rateWindowStartMs;
        int rateCount;

        Context(ServerPlayer player, AbstractContainerMenu menu, ResourceLocation dimension, BlockPos pos,
                EnchantingContextAdapter adapter, TablePresentationCapability capability, Direction approachSide) {
            this.playerId = player.getUUID();
            this.menu = menu;
            this.containerId = menu.containerId;
            this.dimension = dimension;
            this.pos = pos.immutable();
            this.adapter = adapter;
            this.capability = capability;
            this.approachSide = TableFrame.normalizeHorizontal(approachSide);
            this.targetSlotIndex = capability.targetSlotIndex(menu);
            this.fuelSlotIndex = capability.fuelSlotIndex(menu);
        }

        public UUID openToken() {
            return openToken;
        }

        public int revision() {
            return revision;
        }

        public BlockPos pos() {
            return pos;
        }

        public ResourceLocation dimension() {
            return dimension;
        }

        public Direction approachSide() {
            return approachSide;
        }

        public float surfaceHeight() {
            return (float) capability.surfaceHeight();
        }

        public boolean persistentInventory() {
            return capability.persistentInventory();
        }

        public TableDisplayService.TableKey displayKey() {
            return new TableDisplayService.TableKey(dimension, pos);
        }

        boolean recordOpId(int opId) {
            if (!recentOps.add(opId)) return false;
            recentOpsOrder.addLast(opId);
            if (recentOpsOrder.size() > RECENT_OP_CAPACITY) {
                recentOps.remove(recentOpsOrder.removeFirst());
            }
            return true;
        }

        boolean allowRate() {
            long now = System.currentTimeMillis();
            if (now - rateWindowStartMs >= 1000L) {
                rateWindowStartMs = now;
                rateCount = 0;
            }
            return ++rateCount <= MAX_OPS_PER_SECOND;
        }
    }

    private static final Map<UUID, Context> CONTEXTS = new HashMap<>();

    @Nullable
    public static Context get(ServerPlayer player) {
        return CONTEXTS.get(player.getUUID());
    }

    /** Called every server player tick to attach, validate, refresh pages, or expire table contexts. */
    public static void tickPlayer(ServerPlayer player, int dataGeneration) {
        AbstractContainerMenu menu = player.containerMenu;
        Context existing = CONTEXTS.get(player.getUUID());

        if (menu == null || menu == player.inventoryMenu || !ServerConfig.get(ServerConfig.ENABLED)) {
            if (existing != null) expire(player, existing, true);
            return;
        }

        // Check if existing context still matches exact menu object, dimension, loaded block and reach.
        if (existing != null) {
            boolean valid = existing.menu == menu
                    && existing.containerId == menu.containerId
                    && existing.dimension.equals(player.serverLevel().dimension().location())
                    && isTableStillPresent(player, existing.pos, menu);
            if (!valid) {
                expire(player, existing, true);
                existing = null;
            }
        }

        // Attach a fresh context if needed.
        if (existing == null) {
            Optional<EnchantingContextAdapter> owner = AdapterRegistry.find(player, menu);
            if (owner.isEmpty()) return;
            EnchantingContextAdapter adapter = owner.get();
            Optional<TablePresentationCapability> capOpt = adapter.tablePresentation(player, menu);
            Optional<BlockPos> posOpt = adapter.position(player, menu);
            if (capOpt.isEmpty() || posOpt.isEmpty()) return;
            BlockPos pos = posOpt.get();
            if (!isTableStillPresent(player, pos, menu)) return;
            TablePresentationCapability cap = capOpt.get();
            if (cap.targetSlotIndex(menu) < 0 || cap.targetSlotIndex(menu) >= menu.slots.size()
                    || cap.fuelSlotIndex(menu) < 0 || cap.fuelSlotIndex(menu) >= menu.slots.size()) return;

            Direction approach = TableFrame.resolveApproach(pos, player.position(), player.getLookAngle());
            Context ctx = new Context(player, menu, player.serverLevel().dimension().location(), pos, adapter, cap, approach);
            CONTEXTS.put(player.getUUID(), ctx);
            ModNetwork.sendTo(player, new TableContextS2C(ctx.openToken, ctx.containerId, true, ctx.dimension,
                    ctx.pos, ctx.approachSide, ctx.surfaceHeight(), ctx.targetSlotIndex, ctx.fuelSlotIndex,
                    ctx.persistentInventory(), ctx.adapter.id(), ctx.revision));
            existing = ctx;
        }

        // Sync public display phase while open (coarse only: OPEN, READING, or BINDING).
        ItemStack target = targetStack(existing);
        boolean inRitual = RitualSessionManager.get(player).isPresent();
        PublicPhase publicPhase = inRitual ? PublicPhase.BINDING : (target.isEmpty() ? PublicPhase.OPEN : PublicPhase.READING);
        TableDisplayService.updateOperator(player, existing.displayKey(), existing.approachSide, existing.surfaceHeight(), target, publicPhase);

        if (inRitual) return;

        // Recompute private page summary whenever offers, fuel, XP, policy, stats, or data generation change.
        refreshPageIfChanged(player, existing, dataGeneration, false);
    }

    /** Forces a revision bump and page recompute (e.g. after a ritual resolves or a direct bypass runs). */
    public static void onMenuStateChanged(ServerPlayer player, int dataGeneration) {
        Context ctx = CONTEXTS.get(player.getUUID());
        if (ctx == null || player.containerMenu != ctx.menu) return;
        ctx.revision++;
        refreshPageIfChanged(player, ctx, dataGeneration, true);
        if (ctx.persistentInventory()) {
            invalidateOtherPersistentViewers(player, ctx, dataGeneration);
        }
    }

    /** Validates openToken + revision when a world-mode StartRitualC2S arrives. Null if valid, else AbortReason. */
    @Nullable
    public static AbortReason validateStart(ServerPlayer player, AbstractContainerMenu menu, @Nullable UUID openToken, int revision) {
        if (openToken == null) return null; // screen/legacy start path
        Context ctx = CONTEXTS.get(player.getUUID());
        if (ctx == null || ctx.menu != menu || !ctx.openToken.equals(openToken)) {
            return AbortReason.MENU_CHANGED;
        }
        if (revision != ctx.revision) {
            refreshPageIfChanged(player, ctx, SessionEvents.dataGeneration(), true);
            return AbortReason.OFFER_CHANGED;
        }
        if (!isTableStillPresent(player, ctx.pos, menu)) {
            expire(player, ctx, true);
            return AbortReason.MENU_CHANGED;
        }
        return null;
    }

    public static void handleTransfer(ServerPlayer player, TableTransferC2S msg) {
        Context ctx = CONTEXTS.get(player.getUUID());
        if (ctx == null || msg.verb() == null || !ctx.openToken.equals(msg.openToken()) || player.containerMenu != ctx.menu) {
            ModNetwork.sendTo(player, new TableTransferResultS2C(msg.openToken(), msg.operationId(), false,
                    Component.translatable("immersive_enchanting.table.error.closed"), 0));
            return;
        }
        if (!ctx.recordOpId(msg.operationId())) {
            // Duplicate operation id: ignore cleanly with current authoritative revision.
            ModNetwork.sendTo(player, new TableTransferResultS2C(ctx.openToken, msg.operationId(), false,
                    Component.translatable("immersive_enchanting.table.error.duplicate"), ctx.revision));
            return;
        }
        if (!ctx.allowRate()) {
            ModNetwork.sendTo(player, new TableTransferResultS2C(ctx.openToken, msg.operationId(), false,
                    Component.translatable("immersive_enchanting.table.error.busy"), ctx.revision));
            return;
        }
        if (RitualSessionManager.isMenuLocked(player, ctx.menu)) {
            ctx.menu.sendAllDataToRemote();
            ModNetwork.sendTo(player, new TableTransferResultS2C(ctx.openToken, msg.operationId(), false,
                    Component.translatable("immersive_enchanting.abort.already_active"), ctx.revision));
            return;
        }
        if (!isTableStillPresent(player, ctx.pos, ctx.menu)) {
            expire(player, ctx, true);
            ModNetwork.sendTo(player, new TableTransferResultS2C(msg.openToken(), msg.operationId(), false,
                    Component.translatable("immersive_enchanting.abort.menu_changed"), 0));
            return;
        }
        if (msg.revision() != ctx.revision) {
            refreshPageIfChanged(player, ctx, SessionEvents.dataGeneration(), true);
            ModNetwork.sendTo(player, new TableTransferResultS2C(ctx.openToken, msg.operationId(), false,
                    Component.translatable("immersive_enchanting.table.error.stale"), ctx.revision));
            return;
        }
        if (!ctx.menu.getCarried().isEmpty()) {
            ctx.menu.sendAllDataToRemote();
            ModNetwork.sendTo(player, new TableTransferResultS2C(ctx.openToken, msg.operationId(), false,
                    Component.translatable("immersive_enchanting.table.error.carried"), ctx.revision));
            return;
        }

        Component failure = switch (msg.verb()) {
            case PLACE_TARGET -> placeTarget(player, ctx, msg.playerSlot());
            case SWAP_TARGET -> swapTarget(player, ctx, msg.playerSlot());
            case TAKE_TARGET -> takeTarget(player, ctx, msg.playerSlot());
            case SEAT_FUEL_TO_THREE -> seatFuel(player, ctx, msg.playerSlot(), FuelMode.TO_THREE);
            case SEAT_FUEL_ONE -> seatFuel(player, ctx, msg.playerSlot(), FuelMode.ONE);
            case SEAT_FUEL_STACK -> seatFuel(player, ctx, msg.playerSlot(), FuelMode.STACK);
            case TAKE_FUEL_ONE -> takeFuel(player, ctx, true, msg.playerSlot());
            case TAKE_FUEL_ALL -> takeFuel(player, ctx, false, msg.playerSlot());
            case TABLE_ACTION -> invokeExtraAction(player, ctx, msg.actionButtonId());
        };

        if (failure != null) {
            ctx.menu.sendAllDataToRemote();
            ModNetwork.sendTo(player, new TableTransferResultS2C(ctx.openToken, msg.operationId(), false, failure, ctx.revision));
            return;
        }

        ctx.revision++;
        ctx.menu.broadcastChanges();
        ModNetwork.sendTo(player, new TableTransferResultS2C(ctx.openToken, msg.operationId(), true, null, ctx.revision));
        refreshPageIfChanged(player, ctx, SessionEvents.dataGeneration(), true);
        ItemStack target = targetStack(ctx);
        TableDisplayService.updateOperator(player, ctx.displayKey(), ctx.approachSide, ctx.surfaceHeight(), target,
                target.isEmpty() ? PublicPhase.OPEN : PublicPhase.READING);
        if (ctx.persistentInventory()) {
            invalidateOtherPersistentViewers(player, ctx, SessionEvents.dataGeneration());
        }
    }

    // ---- validated transfer primitives ---------------------------------------------------------------------------

    private enum FuelMode { TO_THREE, ONE, STACK }

    private static boolean isLegalPlayerSlot(int slot) {
        return (slot >= 0 && slot < 36) || slot == Inventory.SLOT_OFFHAND;
    }

    @Nullable
    private static Component placeTarget(ServerPlayer player, Context ctx, int playerSlot) {
        if (!isLegalPlayerSlot(playerSlot)) return Component.translatable("immersive_enchanting.table.error.invalid_slot");
        Slot targetSlot = ctx.menu.getSlot(ctx.targetSlotIndex);
        if (targetSlot.hasItem()) return Component.translatable("immersive_enchanting.table.error.cradle_occupied");
        Inventory inv = player.getInventory();
        ItemStack source = inv.getItem(playerSlot);
        if (source.isEmpty()) return Component.translatable("immersive_enchanting.table.error.empty_source");
        ItemStack probe = source.copyWithCount(1);
        if (!targetSlot.mayPlace(probe)) return Component.translatable("immersive_enchanting.table.error.not_placeable");
        // Apply once after full validation.
        ItemStack placed = source.split(1);
        if (source.isEmpty()) inv.setItem(playerSlot, ItemStack.EMPTY);
        inv.setChanged();
        targetSlot.set(placed);
        targetSlot.setChanged();
        ctx.menu.slotsChanged(targetSlot.container);
        return null;
    }

    @Nullable
    private static Component swapTarget(ServerPlayer player, Context ctx, int playerSlot) {
        if (!isLegalPlayerSlot(playerSlot)) return Component.translatable("immersive_enchanting.table.error.invalid_slot");
        Slot targetSlot = ctx.menu.getSlot(ctx.targetSlotIndex);
        if (!targetSlot.hasItem()) return placeTarget(player, ctx, playerSlot);
        if (!targetSlot.mayPickup(player)) return Component.translatable("immersive_enchanting.table.error.cannot_take");
        Inventory inv = player.getInventory();
        ItemStack source = inv.getItem(playerSlot);
        if (source.isEmpty()) return Component.translatable("immersive_enchanting.table.error.empty_source");
        ItemStack probe = source.copyWithCount(1);
        if (!targetSlot.mayPlace(probe)) return Component.translatable("immersive_enchanting.table.error.not_placeable");

        ItemStack existing = targetSlot.getItem();
        // Simulate receiving existing back into player inventory before mutating anything.
        if (source.getCount() == 1) {
            ItemStack taken = targetSlot.remove(existing.getCount());
            ItemStack placed = source.split(1);
            inv.setItem(playerSlot, taken);
            inv.setChanged();
            targetSlot.set(placed);
            targetSlot.setChanged();
            ctx.menu.slotsChanged(targetSlot.container);
            return null;
        }
        if (!canFitEntirely(inv, existing)) {
            return Component.translatable("immersive_enchanting.table.error.inventory_full");
        }
        ItemStack taken = targetSlot.remove(existing.getCount());
        ItemStack placed = source.split(1);
        insertIntoPlayerInventory(inv, taken, -1);
        inv.setChanged();
        targetSlot.set(placed);
        targetSlot.setChanged();
        ctx.menu.slotsChanged(targetSlot.container);
        return null;
    }

    @Nullable
    private static Component takeTarget(ServerPlayer player, Context ctx, int preferredSlot) {
        Slot targetSlot = ctx.menu.getSlot(ctx.targetSlotIndex);
        if (!targetSlot.hasItem()) return Component.translatable("immersive_enchanting.table.error.cradle_empty");
        if (!targetSlot.mayPickup(player)) return Component.translatable("immersive_enchanting.table.error.cannot_take");
        Inventory inv = player.getInventory();
        ItemStack existing = targetSlot.getItem();
        int moved = computeInsertableCount(inv, existing, isLegalPlayerSlot(preferredSlot) ? preferredSlot : -1);
        if (moved <= 0) return Component.translatable("immersive_enchanting.table.error.inventory_full");
        ItemStack taken = targetSlot.remove(moved);
        insertIntoPlayerInventory(inv, taken, isLegalPlayerSlot(preferredSlot) ? preferredSlot : -1);
        inv.setChanged();
        targetSlot.setChanged();
        ctx.menu.slotsChanged(targetSlot.container);
        return null;
    }

    @Nullable
    private static Component seatFuel(ServerPlayer player, Context ctx, int playerSlot, FuelMode mode) {
        if (!isLegalPlayerSlot(playerSlot)) return Component.translatable("immersive_enchanting.table.error.invalid_slot");
        Slot fuelSlot = ctx.menu.getSlot(ctx.fuelSlotIndex);
        Inventory inv = player.getInventory();
        ItemStack source = inv.getItem(playerSlot);
        if (source.isEmpty()) return Component.translatable("immersive_enchanting.table.error.empty_source");
        if (!fuelSlot.mayPlace(source)) return Component.translatable("immersive_enchanting.table.error.not_fuel");
        ItemStack existing = fuelSlot.getItem();
        if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, source)) {
            return Component.translatable("immersive_enchanting.table.error.fuel_mismatch");
        }
        int maxStack = Math.min(fuelSlot.getMaxStackSize(source), source.getMaxStackSize());
        int room = Math.max(0, maxStack - existing.getCount());
        if (room <= 0) return Component.translatable("immersive_enchanting.table.error.sockets_full");
        int desired = switch (mode) {
            case TO_THREE -> Math.max(0, 3 - existing.getCount());
            case ONE -> 1;
            case STACK -> source.getCount();
        };
        if (desired <= 0) return Component.translatable("immersive_enchanting.table.error.sockets_full");
        int move = Math.min(desired, Math.min(room, source.getCount()));
        if (move <= 0) return Component.translatable("immersive_enchanting.table.error.sockets_full");

        ItemStack split = source.split(move);
        if (source.isEmpty()) inv.setItem(playerSlot, ItemStack.EMPTY);
        inv.setChanged();
        if (existing.isEmpty()) {
            fuelSlot.set(split);
        } else {
            existing.grow(split.getCount());
            fuelSlot.set(existing);
        }
        fuelSlot.setChanged();
        ctx.menu.slotsChanged(fuelSlot.container);
        return null;
    }

    @Nullable
    private static Component takeFuel(ServerPlayer player, Context ctx, boolean singleUnit, int preferredSlot) {
        Slot fuelSlot = ctx.menu.getSlot(ctx.fuelSlotIndex);
        if (!fuelSlot.hasItem()) return Component.translatable("immersive_enchanting.table.error.sockets_empty");
        if (!fuelSlot.mayPickup(player)) return Component.translatable("immersive_enchanting.table.error.cannot_take");
        Inventory inv = player.getInventory();
        ItemStack existing = fuelSlot.getItem();
        int want = singleUnit ? 1 : existing.getCount();
        int pref = isLegalPlayerSlot(preferredSlot) ? preferredSlot : -1;
        int canMove = Math.min(want, computeInsertableCount(inv, existing, pref));
        if (canMove <= 0) return Component.translatable("immersive_enchanting.table.error.inventory_full");
        ItemStack taken = fuelSlot.remove(canMove);
        insertIntoPlayerInventory(inv, taken, pref);
        inv.setChanged();
        fuelSlot.setChanged();
        ctx.menu.slotsChanged(fuelSlot.container);
        return null;
    }

    @Nullable
    private static Component invokeExtraAction(ServerPlayer player, Context ctx, int buttonId) {
        if (ctx.adapter.isOfferButton(ctx.menu, buttonId)) {
            return Component.translatable("immersive_enchanting.abort.invalid_offer");
        }
        List<TablePresentationCapability.TableAction> actions = ctx.capability.extraActions(player, ctx.menu);
        TablePresentationCapability.TableAction match = null;
        for (TablePresentationCapability.TableAction a : actions) {
            if (a.buttonId() == buttonId) {
                match = a;
                break;
            }
        }
        if (match == null || !match.enabled()) {
            return Component.translatable("immersive_enchanting.table.error.action_unavailable");
        }
        boolean ok = ctx.menu.clickMenuButton(player, buttonId);
        return ok ? null : Component.translatable("immersive_enchanting.table.error.action_unavailable");
    }

    // ---- inventory fit helpers (simulate before mutating) --------------------------------------------------------

    private static boolean canFitEntirely(Inventory inv, ItemStack stack) {
        return computeInsertableCount(inv, stack, -1) >= stack.getCount();
    }

    private static int computeInsertableCount(Inventory inv, ItemStack stack, int preferredSlot) {
        if (stack.isEmpty()) return 0;
        int remaining = stack.getCount();
        int maxStack = stack.getMaxStackSize();
        boolean[] visited = new boolean[41];
        if (preferredSlot >= 0 && preferredSlot < visited.length) {
            visited[preferredSlot] = true;
            remaining -= roomInSlot(inv.getItem(preferredSlot), stack, maxStack);
            if (remaining <= 0) return stack.getCount();
        }
        // First merge into matching stacks, then empty main/hotbar slots (0..35).
        for (int i = 0; i < 36 && remaining > 0; i++) {
            if (visited[i]) continue;
            ItemStack cur = inv.getItem(i);
            if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(cur, stack)) {
                remaining -= Math.max(0, maxStack - cur.getCount());
            }
        }
        for (int i = 0; i < 36 && remaining > 0; i++) {
            if (visited[i]) continue;
            if (inv.getItem(i).isEmpty()) {
                remaining -= maxStack;
            }
        }
        return stack.getCount() - Math.max(0, remaining);
    }

    private static int roomInSlot(ItemStack cur, ItemStack incoming, int maxStack) {
        if (cur.isEmpty()) return maxStack;
        if (ItemStack.isSameItemSameComponents(cur, incoming)) return Math.max(0, maxStack - cur.getCount());
        return 0;
    }

    /** Assumes {@link #computeInsertableCount} already verified space for {@code stack.getCount()}. */
    private static void insertIntoPlayerInventory(Inventory inv, ItemStack stack, int preferredSlot) {
        if (stack.isEmpty()) return;
        int maxStack = stack.getMaxStackSize();
        if (preferredSlot >= 0 && isLegalPlayerSlot(preferredSlot)) {
            ItemStack cur = inv.getItem(preferredSlot);
            if (cur.isEmpty()) {
                inv.setItem(preferredSlot, stack.copy());
                stack.setCount(0);
                return;
            } else if (ItemStack.isSameItemSameComponents(cur, stack) && cur.getCount() < maxStack) {
                int add = Math.min(stack.getCount(), maxStack - cur.getCount());
                cur.grow(add);
                stack.shrink(add);
                if (stack.isEmpty()) return;
            }
        }
        for (int i = 0; i < 36 && !stack.isEmpty(); i++) {
            ItemStack cur = inv.getItem(i);
            if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(cur, stack) && cur.getCount() < maxStack) {
                int add = Math.min(stack.getCount(), maxStack - cur.getCount());
                cur.grow(add);
                stack.shrink(add);
            }
        }
        for (int i = 0; i < 36 && !stack.isEmpty(); i++) {
            if (inv.getItem(i).isEmpty()) {
                int put = Math.min(stack.getCount(), maxStack);
                inv.setItem(i, stack.split(put));
            }
        }
    }

    // ---- decoupled page projection -------------------------------------------------------------------------------

    private static void refreshPageIfChanged(ServerPlayer player, Context ctx, int dataGeneration, boolean force) {
        ItemStack target = targetStack(ctx);
        ItemStack fuel = fuelStack(ctx);
        long offerKey = ctx.adapter.offerStateKey(player, ctx.menu);
        boolean previewDifficulty = ServerConfig.get(ServerConfig.PREVIEW_RITUAL_DIFFICULTY);
        boolean creative = player.getAbilities().instabuild;
        boolean requiresRitual = RitualPolicy.requiresRitual(player, ctx.adapter, ctx.menu);

        long key = 17L;
        key = key * 31 + offerKey;
        key = key * 31 + ctx.containerId;
        key = key * 31 + dataGeneration;
        key = key * 31 + ItemFingerprint.of(target).hash();
        key = key * 31 + ItemFingerprint.of(fuel).hash();
        key = key * 31 + fuel.getCount();
        key = key * 31 + player.experienceLevel;
        key = key * 31 + Math.round(player.experienceProgress * 1000.0F);
        key = key * 31 + (creative ? 1 : 0);
        key = key * 31 + (requiresRitual ? 1 : 0);
        key = key * 31 + (previewDifficulty ? 1 : 0);
        key = key * 31 + ServerConfig.failureCostMode().ordinal();
        key = key * 31 + (ServerConfig.get(ServerConfig.ADVANCE_SEED_ON_FAILURE) ? 1 : 0);
        Optional<TablePresentationCapability.TableStats> statsOpt = ctx.capability.tableStats(player, ctx.menu);
        if (statsOpt.isPresent()) key = key * 31 + statsOpt.get().hashCode();
        List<TablePresentationCapability.TableAction> actions = ctx.capability.extraActions(player, ctx.menu);
        for (TablePresentationCapability.TableAction a : actions) {
            key = key * 31 + a.buttonId() * 7 + (a.enabled() ? 1 : 0) + a.costHint().getString().hashCode();
        }

        if (!force && key == ctx.lastPageKey) return;
        boolean offerChanged = ctx.lastPageKey != Long.MIN_VALUE && key != ctx.lastPageKey;
        ctx.lastPageKey = key;
        if (offerChanged && !force) {
            ctx.revision++;
        }

        Component fuelName = fuel.isEmpty() ? Items.LAPIS_LAZULI.getDescription() : fuel.getHoverName();
        int fuelCount = fuel.getCount();
        boolean targetPresent = !target.isEmpty();

        List<OfferEntry> offers = new ArrayList<>(3);
        byte[] legacyTiers = new byte[]{-1, -1, -1};
        Component[] legacyDenials = new Component[3];
        boolean anyOffer = false;

        for (int i = 0; i < 3; i++) {
            Optional<OfferSnapshot> snapOpt = Optional.empty();
            try {
                snapOpt = ctx.adapter.snapshot(player, ctx.menu, i);
            } catch (RuntimeException e) {
                ImmersiveEnchantment.debug("page snapshot failed for offer {} on {}: {}", i, ctx.adapter.id(), e.toString());
            }
            if (snapOpt.isEmpty() || snapOpt.get().plannedEnchantments().isEmpty()) {
                offers.add(new OfferEntry(i, ActionKind.EMPTY, 0, 0, 0, i + 1, null, 0, false, (byte) -1, null, null, false));
                continue;
            }
            anyOffer = true;
            OfferSnapshot snap = snapOpt.get();
            OfferPlanner.Plan plan = null;
            try {
                plan = OfferPlanner.plan(player, ctx.adapter, snap, 1.0, true);
            } catch (RuntimeException e) {
                ImmersiveEnchantment.debug("page plan failed for offer {} on {}: {}", i, ctx.adapter.id(), e.toString());
            }
            byte tier = (previewDifficulty && plan != null) ? (byte) plan.tier() : (byte) -1;
            Component denial = plan != null ? plan.denial() : null;
            legacyTiers[i] = tier;
            legacyDenials[i] = denial;

            Optional<AbortReason> blocked = ctx.adapter.checkStart(player, ctx.menu, snap);
            ActionKind kind;
            Component missingReason = null;
            if (requiresRitual && denial != null) {
                kind = ActionKind.LOCKED;
            } else if (blocked.isPresent()) {
                kind = ActionKind.UNFUNDED;
                missingReason = describeMissing(player, snap, fuelCount, fuelName, blocked.get());
            } else if (!requiresRitual || (plan != null && !plan.ritualEnabled())) {
                kind = ActionKind.DIRECT_BYPASS;
            } else {
                kind = ActionKind.BIND_RITUAL;
            }

            boolean transformation = ctx.capability.isTransformationClue(snap);
            offers.add(new OfferEntry(i, kind, snap.displayedRequirement(), snap.cost().xpLevels(), snap.cost().xpPoints(),
                    snap.cost().lapis(), snap.primaryClueId(), snap.primaryClueLevel(), snap.primaryClueId() != null,
                    tier, denial, missingReason, transformation));
        }

        Component targetExplanation = null;
        if (targetPresent && !anyOffer) {
            if (target.isEnchanted() || target.is(Items.ENCHANTED_BOOK)) {
                targetExplanation = Component.translatable("immersive_enchanting.table.ineligible.already_enchanted");
            } else if (!target.isEnchantable() && !target.is(Items.BOOK)) {
                targetExplanation = Component.translatable("immersive_enchanting.table.ineligible.cannot_enchant");
            } else {
                targetExplanation = Component.translatable("immersive_enchanting.table.ineligible.no_offers");
            }
        }

        ModNetwork.sendTo(player, new TablePageUpdateS2C(ctx.openToken, ctx.containerId, ctx.revision, List.copyOf(offers),
                fuelName, fuelCount, targetPresent, targetExplanation, ServerConfig.failureCostMode(),
                ServerConfig.get(ServerConfig.ADVANCE_SEED_ON_FAILURE), actions, statsOpt.orElse(null)));

        // Also keep legacy OfferDifficultyS2C in sync when difficulty preview is enabled (for screen-mode fallback).
        if (previewDifficulty && offerKey != 0L) {
            long legacyKey = offerKey * 31 + ctx.containerId;
            legacyKey = legacyKey * 31 + dataGeneration;
            if (force || legacyKey != ctx.lastLegacyPreviewKey) {
                ctx.lastLegacyPreviewKey = legacyKey;
                ModNetwork.sendTo(player, new OfferDifficultyS2C(ctx.containerId, legacyTiers, legacyDenials));
            }
        }
    }

    private static Component describeMissing(ServerPlayer player, OfferSnapshot snap, int fuelCount, Component fuelName, AbortReason reason) {
        if (reason != AbortReason.CANNOT_AFFORD) {
            return Component.translatable(reason.translationKey());
        }
        boolean creative = player.getAbilities().instabuild;
        boolean needFuel = !creative && fuelCount < snap.cost().lapis();
        boolean needLevel = !creative && (player.experienceLevel < snap.displayedRequirement() || player.experienceLevel < snap.cost().xpLevels());
        if (needFuel && needLevel) {
            return Component.translatable("immersive_enchanting.table.missing.level_and_fuel",
                    snap.displayedRequirement(), snap.cost().lapis(), fuelName);
        }
        if (needFuel) {
            return Component.translatable("immersive_enchanting.table.missing.fuel", snap.cost().lapis(), fuelName);
        }
        if (needLevel) {
            return Component.translatable("immersive_enchanting.table.missing.level", snap.displayedRequirement());
        }
        return Component.translatable(reason.translationKey());
    }

    private static void invalidateOtherPersistentViewers(ServerPlayer actor, Context sourceCtx, int dataGeneration) {
        for (Context other : List.copyOf(CONTEXTS.values())) {
            if (other.playerId.equals(actor.getUUID())) continue;
            if (!other.dimension.equals(sourceCtx.dimension) || !other.pos.equals(sourceCtx.pos)) continue;
            ServerPlayer viewer = actor.serverLevel().getServer().getPlayerList().getPlayer(other.playerId);
            if (viewer != null && viewer.containerMenu == other.menu) {
                other.revision++;
                refreshPageIfChanged(viewer, other, dataGeneration, true);
            }
        }
    }

    private static boolean isTableStillPresent(ServerPlayer player, BlockPos pos, AbstractContainerMenu menu) {
        ServerLevel level = player.serverLevel();
        if (!level.isLoaded(pos)) return false;
        if (!menu.stillValid(player)) return false;
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_REACH_SQ) return false;
        return !level.getBlockState(pos).isAir();
    }

    private static ItemStack targetStack(Context ctx) {
        return ctx.targetSlotIndex >= 0 && ctx.targetSlotIndex < ctx.menu.slots.size()
                ? ctx.menu.getSlot(ctx.targetSlotIndex).getItem() : ItemStack.EMPTY;
    }

    private static ItemStack fuelStack(Context ctx) {
        return ctx.fuelSlotIndex >= 0 && ctx.fuelSlotIndex < ctx.menu.slots.size()
                ? ctx.menu.getSlot(ctx.fuelSlotIndex).getItem() : ItemStack.EMPTY;
    }

    private static void expire(ServerPlayer player, Context ctx, boolean notifyClient) {
        CONTEXTS.remove(player.getUUID(), ctx);
        TableDisplayService.removeOperator(player, ctx.displayKey());
        if (notifyClient) {
            ModNetwork.sendTo(player, TableContextS2C.expired(ctx.openToken, ctx.containerId));
        }
    }

    public static void onMenuRemoved(ServerPlayer player, AbstractContainerMenu menu) {
        Context ctx = CONTEXTS.get(player.getUUID());
        if (ctx != null && ctx.menu == menu) {
            expire(player, ctx, true);
        }
    }

    public static void onLogout(ServerPlayer player) {
        Context ctx = CONTEXTS.remove(player.getUUID());
        if (ctx != null) TableDisplayService.removeOperator(player, ctx.displayKey());
        TableDisplayService.removePlayerEverywhere(player.getUUID());
    }

    public static void onDataReload() {
        for (Context ctx : CONTEXTS.values()) {
            ctx.lastPageKey = Long.MIN_VALUE;
            ctx.lastLegacyPreviewKey = Long.MIN_VALUE;
        }
    }

    public static void clear() {
        CONTEXTS.clear();
    }

    private TableContextService() {}
}
