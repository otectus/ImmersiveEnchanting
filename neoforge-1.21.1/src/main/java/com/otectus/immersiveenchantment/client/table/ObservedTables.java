package com.otectus.immersiveenchantment.client.table;

import com.otectus.immersiveenchantment.network.TableDisplayFinishS2C;
import com.otectus.immersiveenchantment.network.TableDisplaySyncS2C;
import com.otectus.immersiveenchantment.network.TableDisplaySyncS2C.PublicPhase;
import com.otectus.immersiveenchantment.table.TableFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Client cache of sanitized nearby observed tables. Renders only displayed item, articulated book, ambient magic and
 * coarse final binding — never private lanes, strikes, clues, sockets or grades. Operator's private view always takes
 * priority at the same position.
 */
public final class ObservedTables {
    private static final long FINISH_EFFECT_MS = 1100L;

    public static final class Entry {
        public final UUID displayId;
        public final ResourceLocation dimension;
        public final TableFrame frame;
        public ItemStack item;
        public boolean hasFoil;
        public PublicPhase phase;
        public int revision;
        public long expiresAtMs;
        public long finishStartedAtMs = -1L;
        public boolean finishApplied;

        Entry(TableDisplaySyncS2C msg) {
            this.displayId = msg.displayId();
            this.dimension = msg.dimension();
            this.frame = new TableFrame(msg.pos(), msg.facing(), msg.surfaceHeight());
            this.item = msg.reconstructSafeStack();
            this.hasFoil = msg.hasFoil();
            this.phase = msg.phase();
            this.revision = msg.revision();
            this.expiresAtMs = System.currentTimeMillis() + msg.lifetimeTicks() * 50L;
        }

        public float finishProgress(long nowMs) {
            if (finishStartedAtMs < 0L) return -1.0F;
            return Math.min(1.0F, Math.max(0.0F, (nowMs - finishStartedAtMs) / (float) FINISH_EFFECT_MS));
        }
    }

    private static final Map<BlockPos, Entry> BY_POS = new HashMap<>();

    public static void onSync(TableDisplaySyncS2C msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(msg.dimension())) return;
        BlockPos pos = msg.pos().immutable();
        Entry cur = BY_POS.get(pos);
        if (cur != null && cur.displayId.equals(msg.displayId()) && msg.revision() < cur.revision) return;
        BY_POS.put(pos, new Entry(msg));
    }

    public static void onFinish(TableDisplayFinishS2C msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(msg.dimension())) return;
        BlockPos pos = msg.pos().immutable();
        Entry cur = BY_POS.get(pos);
        if (cur == null || !cur.displayId.equals(msg.displayId()) || msg.revision() < cur.revision) return;
        cur.revision = msg.revision();
        if (msg.kind() == TableDisplayFinishS2C.Kind.CLEARED) {
            BY_POS.remove(pos);
            return;
        }
        cur.item = msg.reconstructSafeStack();
        cur.hasFoil = msg.hasFoil();
        cur.phase = cur.item.isEmpty() ? PublicPhase.OPEN : PublicPhase.READING;
        cur.finishStartedAtMs = System.currentTimeMillis();
        cur.finishApplied = msg.kind() == TableDisplayFinishS2C.Kind.APPLIED;
        cur.expiresAtMs = Math.max(cur.expiresAtMs, System.currentTimeMillis() + 15_000L);
    }

    public static void tick() {
        if (BY_POS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            BY_POS.clear();
            return;
        }
        ResourceLocation dim = mc.level.dimension().location();
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<BlockPos, Entry>> it = BY_POS.entrySet().iterator();
        while (it.hasNext()) {
            Entry e = it.next().getValue();
            if (!e.dimension.equals(dim) || now > e.expiresAtMs || !mc.level.isLoaded(e.frame.pos())) {
                it.remove();
            } else if (e.finishStartedAtMs > 0L && now - e.finishStartedAtMs > FINISH_EFFECT_MS) {
                e.finishStartedAtMs = -1L;
            }
        }
    }

    public static boolean hasAt(BlockPos pos) {
        return BY_POS.containsKey(pos);
    }

    public static Collection<Entry> all() {
        return BY_POS.values();
    }

    public static void clear() {
        BY_POS.clear();
    }

    private ObservedTables() {}
}
