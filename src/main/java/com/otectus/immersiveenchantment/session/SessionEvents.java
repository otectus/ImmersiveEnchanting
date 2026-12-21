package com.otectus.immersiveenchantment.session;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchanting.api.EnchantingContextAdapter;
import com.otectus.immersiveenchanting.api.OfferSnapshot;
import com.otectus.immersiveenchantment.command.RitualCommands;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.data.EnchantmentProfileManager;
import com.otectus.immersiveenchantment.data.PatternSetManager;
import com.otectus.immersiveenchantment.enchanting.AdapterRegistry;
import com.otectus.immersiveenchantment.enchanting.OfferPlanner;
import com.otectus.immersiveenchantment.network.ModNetwork;
import com.otectus.immersiveenchantment.network.OfferDifficultyS2C;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Forge-bus wiring for sessions, physical table context, public observer displays, datapack data, commands and previews. */
@Mod.EventBusSubscriber(modid = ImmersiveEnchantment.MOD_ID)
public final class SessionEvents {
    /** Offer-state key last previewed per player for menus without a physical TableContext. */
    private static final Map<UUID, Long> PREVIEWED = new HashMap<>();
    private static int dataGeneration;

    static int dataGeneration() {
        return dataGeneration;
    }

    @SubscribeEvent
    public static void onReload(AddReloadListenerEvent event) {
        event.addListener(new PatternSetManager());
        event.addListener(new EnchantmentProfileManager());
        dataGeneration++;
        PREVIEWED.clear();
        TableContextService.onDataReload();
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        RitualCommands.register(event.getDispatcher(), event.getBuildContext());
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            RitualSessionManager.tick(event.getServer());
            TableDisplayService.tick(event.getServer());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RitualSessionManager.onLogout(player);
            PREVIEWED.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TableContextService.onLogout(player);
            PREVIEWED.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            TableDisplayService.onBlockBroken(level, event.getPos());
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            TableDisplayService.onChunkUnload(level, event.getChunk().getPos());
        }
    }

    @SubscribeEvent
    public static void onChunkWatch(ChunkWatchEvent.Watch event) {
        TableDisplayService.onChunkWatch(event.getPlayer(), event.getLevel(), event.getPos());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        RitualSessionManager.clear();
        TableContextService.clear();
        TableDisplayService.clear();
        PREVIEWED.clear();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.SERVER || !(event.player instanceof ServerPlayer player)) return;
        // Maintain physical table context, revisioned page summaries and public display.
        TableContextService.tickPlayer(player, dataGeneration);

        // If TableContextService owns this player's menu, it already dispatches OfferDifficultyS2C alongside TablePageUpdateS2C.
        if (TableContextService.get(player) != null) {
            PREVIEWED.remove(player.getUUID());
            return;
        }

        AbstractContainerMenu menu = player.containerMenu;
        if (menu == player.inventoryMenu) {
            if (!PREVIEWED.isEmpty()) PREVIEWED.remove(player.getUUID());
            return;
        }
        if (!ServerConfig.get(ServerConfig.ENABLED) || !ServerConfig.get(ServerConfig.PREVIEW_RITUAL_DIFFICULTY)) return;
        if (RitualSessionManager.get(player).isPresent()) return;
        Optional<EnchantingContextAdapter> owner = AdapterRegistry.find(player, menu);
        if (owner.isEmpty()) return;
        EnchantingContextAdapter adapter = owner.get();
        long key = adapter.offerStateKey(player, menu);
        if (key == 0) return;
        key = key * 31 + menu.containerId;
        key = key * 31 + dataGeneration;
        Long previous = PREVIEWED.put(player.getUUID(), key);
        if (previous != null && previous == key) return;
        byte[] tiers = new byte[3];
        Component[] denials = new Component[3];
        for (int offer = 0; offer < 3; offer++) {
            tiers[offer] = -1;
            try {
                Optional<OfferSnapshot> snapshot = adapter.snapshot(player, menu, offer);
                if (snapshot.isPresent() && !snapshot.get().plannedEnchantments().isEmpty()) {
                    OfferPlanner.Plan plan = OfferPlanner.plan(player, adapter, snapshot.get(), 1.0, true);
                    tiers[offer] = (byte) plan.tier();
                    denials[offer] = plan.denial();
                }
            } catch (RuntimeException e) {
                ImmersiveEnchantment.debug("offer preview failed for offer {} on {}: {}", offer, adapter.id(), e.toString());
            }
        }
        ModNetwork.sendTo(player, new OfferDifficultyS2C(menu.containerId, tiers, denials));
    }

    private SessionEvents() {}
}
