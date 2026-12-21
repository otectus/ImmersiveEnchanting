package com.otectus.immersiveenchantment.session;

import com.otectus.immersiveenchantment.network.ModNetwork;
import com.otectus.immersiveenchantment.network.TableDisplayFinishS2C;
import com.otectus.immersiveenchantment.network.TableDisplaySyncS2C;
import com.otectus.immersiveenchantment.network.TableDisplaySyncS2C.PublicPhase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side public visual coordinator for enchanting tables in use.
 *
 * <p>Privacy and ownership invariants:
 * <ul>
 *   <li>At most one public display owner per {@code (dimension, BlockPos)} — the earliest active operator. When that
 *       operator leaves, the next active operator at the same table is promoted.</li>
 *   <li>Public packets carry only an opaque display id, orientation, sanitized item appearance (registry id, foil
 *       boolean, leather dye color), coarse phase ({@code OPEN | READING | BINDING}) and coarse finish
 *       ({@code APPLIED | UNBOUND | CLEARED}). No plans, clues, fuel counts, inputs, note results, grades or scores
 *       ever leave the server to observers.</li>
 *   <li>Updates are sent only on meaningful changes and chunk-watch transitions, culled to {@value #OBSERVER_RANGE}
 *       blocks in the same dimension, and cleaned up on exit, chunk unload, block break, logout and expiry.</li>
 * </ul>
 */
public final class TableDisplayService {
    public static final double OBSERVER_RANGE = 48.0;
    private static final int LIFETIME_TICKS = 600;
    private static final int HEARTBEAT_TICKS = 300;

    public record TableKey(ResourceLocation dimension, BlockPos pos) {}

    public record SafeItem(ResourceLocation itemId, boolean hasFoil, int dyeColor) {
        public static final SafeItem EMPTY = new SafeItem(TableDisplaySyncS2C.EMPTY_ITEM, false, -1);

        public static SafeItem from(@Nullable ItemStack stack) {
            if (stack == null || stack.isEmpty()) return EMPTY;
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (id == null) return EMPTY;
            int dye = -1;
            if (stack.getItem() instanceof DyeableLeatherItem dyeable && dyeable.hasCustomColor(stack)) {
                dye = dyeable.getColor(stack);
            }
            return new SafeItem(id, stack.hasFoil(), dye);
        }
    }

    private static final class OperatorEntry {
        final UUID playerId;
        final ServerLevel level;
        final Direction facing;
        final float surfaceHeight;
        SafeItem item;
        PublicPhase phase;

        OperatorEntry(UUID playerId, ServerLevel level, Direction facing, float surfaceHeight, SafeItem item, PublicPhase phase) {
            this.playerId = playerId;
            this.level = level;
            this.facing = facing;
            this.surfaceHeight = surfaceHeight;
            this.item = item;
            this.phase = phase;
        }
    }

    private static final class ActiveDisplay {
        final TableKey key;
        final UUID displayId = UUID.randomUUID();
        final LinkedHashMap<UUID, OperatorEntry> operators = new LinkedHashMap<>();
        @Nullable UUID ownerPlayerId;
        int revision;
        @Nullable SafeItem lastSentItem;
        @Nullable PublicPhase lastSentPhase;
        @Nullable Direction lastSentFacing;
        long lastBroadcastTick;

        ActiveDisplay(TableKey key) {
            this.key = key;
        }

        @Nullable
        OperatorEntry owner() {
            return ownerPlayerId == null ? null : operators.get(ownerPlayerId);
        }
    }

    private static final Map<TableKey, ActiveDisplay> DISPLAYS = new HashMap<>();

    public static void updateOperator(ServerPlayer player, TableKey key, Direction facing, float surfaceHeight,
                                      ItemStack rawItem, PublicPhase phase) {
        ServerLevel level = player.serverLevel();
        SafeItem safe = SafeItem.from(rawItem);
        ActiveDisplay display = DISPLAYS.computeIfAbsent(key, ActiveDisplay::new);
        OperatorEntry entry = display.operators.get(player.getUUID());
        if (entry == null) {
            entry = new OperatorEntry(player.getUUID(), level, facing, surfaceHeight, safe, phase);
            display.operators.put(player.getUUID(), entry);
        } else {
            entry.item = safe;
            entry.phase = phase;
        }
        if (display.ownerPlayerId == null || !display.operators.containsKey(display.ownerPlayerId)) {
            display.ownerPlayerId = display.operators.keySet().iterator().next();
            display.lastSentItem = null; // force sync on ownership change
        }
        if (player.getUUID().equals(display.ownerPlayerId)) {
            syncOwner(display, entry, false);
        }
    }

    public static void onRitualFinished(ServerPlayer player, TableKey key, boolean boundAnything, ItemStack resultStack) {
        ActiveDisplay display = DISPLAYS.get(key);
        if (display == null || !player.getUUID().equals(display.ownerPlayerId)) return;
        OperatorEntry entry = display.owner();
        if (entry == null) return;
        SafeItem safe = SafeItem.from(resultStack);
        entry.item = safe;
        entry.phase = safe.equals(SafeItem.EMPTY) ? PublicPhase.OPEN : PublicPhase.READING;
        display.revision++;
        display.lastSentItem = safe;
        display.lastSentPhase = entry.phase;
        display.lastBroadcastTick = entry.level.getGameTime();
        TableDisplayFinishS2C.Kind kind = boundAnything ? TableDisplayFinishS2C.Kind.APPLIED : TableDisplayFinishS2C.Kind.UNBOUND;
        ModNetwork.sendToNearby(entry.level, key.pos, OBSERVER_RANGE, player,
                new TableDisplayFinishS2C(display.displayId, key.dimension, key.pos, display.revision, kind,
                        safe.itemId, safe.hasFoil, safe.dyeColor));
    }

    public static void removeOperator(ServerPlayer player, TableKey key) {
        ActiveDisplay display = DISPLAYS.get(key);
        if (display == null) return;
        OperatorEntry removed = display.operators.remove(player.getUUID());
        if (removed == null) return;
        if (display.operators.isEmpty()) {
            DISPLAYS.remove(key);
            display.revision++;
            ModNetwork.sendToNearby(removed.level, key.pos, OBSERVER_RANGE, null,
                    new TableDisplayFinishS2C(display.displayId, key.dimension, key.pos, display.revision,
                            TableDisplayFinishS2C.Kind.CLEARED, TableDisplaySyncS2C.EMPTY_ITEM, false, -1));
            return;
        }
        if (player.getUUID().equals(display.ownerPlayerId)) {
            // Promote the next earliest active operator at this table.
            display.ownerPlayerId = display.operators.keySet().iterator().next();
            display.lastSentItem = null;
            OperatorEntry next = display.owner();
            if (next != null) syncOwner(display, next, true);
        }
    }

    public static void removePlayerEverywhere(UUID playerId) {
        for (TableKey key : List.copyOf(DISPLAYS.keySet())) {
            ActiveDisplay display = DISPLAYS.get(key);
            if (display == null || !display.operators.containsKey(playerId)) continue;
            OperatorEntry removed = display.operators.remove(playerId);
            if (display.operators.isEmpty()) {
                DISPLAYS.remove(key);
                if (removed != null) {
                    display.revision++;
                    ModNetwork.sendToNearby(removed.level, key.pos, OBSERVER_RANGE, null,
                            new TableDisplayFinishS2C(display.displayId, key.dimension, key.pos, display.revision,
                                    TableDisplayFinishS2C.Kind.CLEARED, TableDisplaySyncS2C.EMPTY_ITEM, false, -1));
                }
            } else if (playerId.equals(display.ownerPlayerId)) {
                display.ownerPlayerId = display.operators.keySet().iterator().next();
                display.lastSentItem = null;
                OperatorEntry next = display.owner();
                if (next != null) syncOwner(display, next, true);
            }
        }
    }

    public static void onBlockBroken(ServerLevel level, BlockPos pos) {
        TableKey key = new TableKey(level.dimension().location(), pos.immutable());
        ActiveDisplay display = DISPLAYS.remove(key);
        if (display != null) {
            display.revision++;
            ModNetwork.sendToNearby(level, pos, OBSERVER_RANGE, null,
                    new TableDisplayFinishS2C(display.displayId, key.dimension, key.pos, display.revision,
                            TableDisplayFinishS2C.Kind.CLEARED, TableDisplaySyncS2C.EMPTY_ITEM, false, -1));
        }
    }

    public static void onChunkUnload(ServerLevel level, ChunkPos chunkPos) {
        ResourceLocation dim = level.dimension().location();
        List<TableKey> doomed = new ArrayList<>();
        for (TableKey key : DISPLAYS.keySet()) {
            if (key.dimension.equals(dim) && new ChunkPos(key.pos).equals(chunkPos)) doomed.add(key);
        }
        for (TableKey key : doomed) {
            ActiveDisplay display = DISPLAYS.remove(key);
            if (display != null) {
                display.revision++;
                ModNetwork.sendToNearby(level, key.pos, OBSERVER_RANGE, null,
                        new TableDisplayFinishS2C(display.displayId, key.dimension, key.pos, display.revision,
                                TableDisplayFinishS2C.Kind.CLEARED, TableDisplaySyncS2C.EMPTY_ITEM, false, -1));
            }
        }
    }

    /** Sends current public snapshots for active tables in a newly watched chunk (late trackers). */
    public static void onChunkWatch(ServerPlayer watcher, ServerLevel level, ChunkPos chunkPos) {
        ResourceLocation dim = level.dimension().location();
        for (ActiveDisplay display : DISPLAYS.values()) {
            if (!display.key.dimension.equals(dim)) continue;
            if (!new ChunkPos(display.key.pos).equals(chunkPos)) continue;
            OperatorEntry owner = display.owner();
            if (owner == null) continue;
            if (watcher.getUUID().equals(owner.playerId)) continue;
            if (watcher.distanceToSqr(display.key.pos.getX() + 0.5, display.key.pos.getY() + 0.5, display.key.pos.getZ() + 0.5)
                    > OBSERVER_RANGE * OBSERVER_RANGE) continue;
            ModNetwork.sendTo(watcher, syncPacket(display, owner));
        }
    }

    public static void tick(MinecraftServer server) {
        if (DISPLAYS.isEmpty()) return;
        Iterator<Map.Entry<TableKey, ActiveDisplay>> it = DISPLAYS.entrySet().iterator();
        while (it.hasNext()) {
            ActiveDisplay display = it.next().getValue();
            OperatorEntry owner = display.owner();
            if (owner == null || !owner.level.isLoaded(display.key.pos)) {
                it.remove();
                continue;
            }
            long nowTick = owner.level.getGameTime();
            if (nowTick - display.lastBroadcastTick >= HEARTBEAT_TICKS) {
                syncOwner(display, owner, true);
            }
        }
    }

    /** Test/diagnostic visibility: returns current public owner player UUID for a table, if any. */
    @Nullable
    public static UUID ownerOf(ResourceLocation dimension, BlockPos pos) {
        ActiveDisplay d = DISPLAYS.get(new TableKey(dimension, pos.immutable()));
        return d == null ? null : d.ownerPlayerId;
    }

    public static void clear() {
        DISPLAYS.clear();
    }

    private static void syncOwner(ActiveDisplay display, OperatorEntry owner, boolean force) {
        boolean changed = force
                || !owner.item.equals(display.lastSentItem)
                || owner.phase != display.lastSentPhase
                || owner.facing != display.lastSentFacing;
        if (!changed) return;
        display.revision++;
        display.lastSentItem = owner.item;
        display.lastSentPhase = owner.phase;
        display.lastSentFacing = owner.facing;
        display.lastBroadcastTick = owner.level.getGameTime();
        ServerPlayer exclude = owner.level.getServer().getPlayerList().getPlayer(owner.playerId);
        ModNetwork.sendToNearby(owner.level, display.key.pos, OBSERVER_RANGE, exclude, syncPacket(display, owner));
    }

    private static TableDisplaySyncS2C syncPacket(ActiveDisplay display, OperatorEntry owner) {
        return new TableDisplaySyncS2C(display.displayId, display.key.dimension, display.key.pos,
                owner.facing, owner.surfaceHeight, owner.item.itemId, owner.item.hasFoil, owner.item.dyeColor,
                owner.phase, display.revision, LIFETIME_TICKS);
    }

    private TableDisplayService() {}
}
