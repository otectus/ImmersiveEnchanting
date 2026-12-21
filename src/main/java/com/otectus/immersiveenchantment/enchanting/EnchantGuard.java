package com.otectus.immersiveenchantment.enchanting;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchanting.api.AbortReason;
import com.otectus.immersiveenchanting.api.EnchantingContextAdapter;
import com.otectus.immersiveenchanting.api.OfferSnapshot;
import com.otectus.immersiveenchanting.api.event.RitualPlanEvent;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.data.EnchantmentProfileManager;
import com.otectus.immersiveenchantment.network.ModNetwork;
import com.otectus.immersiveenchantment.network.RitualAbortedS2C;
import com.otectus.immersiveenchantment.session.RitualSessionManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.common.MinecraftForge;

import java.util.Optional;

/** Decides whether a direct enchant-button packet must be refused because a ritual or lock applies. */
public final class EnchantGuard {
    private static boolean warnedDisabled;

    public static boolean shouldBlock(ServerPlayer player, AbstractContainerMenu menu, int buttonId) {
        if (player == null || menu == null || !ServerConfig.get(ServerConfig.ENABLED)) return false;
        // Any menu button (including rerolls) is blocked while an active ritual owns this menu or persistent table.
        if (RitualSessionManager.isMenuLocked(player, menu)) return true;
        if (!ServerConfig.get(ServerConfig.SERVER_GUARD_VANILLA_ENCHANT_BUTTON)) {
            if (!warnedDisabled) {
                warnedDisabled = true;
                ImmersiveEnchantment.LOGGER.info("Immersive Enchantment server guard is disabled (serverGuardVanillaEnchantButton = false); "
                        + "clients can enchant without a ritual by sending the vanilla button packet.");
            }
            return false;
        }
        Optional<EnchantingContextAdapter> owner = AdapterRegistry.find(player, menu);
        if (owner.isEmpty()) return false;
        EnchantingContextAdapter adapter = owner.get();
        if (!adapter.guardsDirectEnchanting() || !adapter.isOfferButton(menu, buttonId)) return false;
        if (!RitualPolicy.requiresRitual(player, adapter, menu)) return false;
        // Offers whose plan contains an enchantment with ritual behaviour disabled keep the direct path ONLY if
        // no RitualPlanEvent listener denies the offer (parity with RitualSessionManager.start).
        Optional<OfferSnapshot> snapshotOpt = adapter.snapshot(player, menu, buttonId);
        if (snapshotOpt.isPresent()) {
            OfferSnapshot snapshot = snapshotOpt.get();
            boolean disabledByProfile = snapshot.plannedEnchantments().stream()
                    .anyMatch(e -> !EnchantmentProfileManager.resolve(e.enchantment).enabled());
            if (disabledByProfile) {
                RitualPlanEvent event = new RitualPlanEvent(player, adapter.id(), snapshot, false);
                MinecraftForge.EVENT_BUS.post(event);
                if (event.isDenied()) {
                    ImmersiveEnchantment.debug("rejected direct enchant button {} from {} on {} ({}): denied by mod ({})",
                            buttonId, player.getGameProfile().getName(), menu.getClass().getSimpleName(), adapter.id(),
                            event.getDenial().getString());
                    ModNetwork.sendTo(player, new RitualAbortedS2C(null, menu.containerId, AbortReason.DENIED_BY_MOD, event.getDenial()));
                    return true;
                }
                return false;
            }
        }
        ImmersiveEnchantment.debug("rejected direct enchant button {} from {} on {} ({})", buttonId,
                player.getGameProfile().getName(), menu.getClass().getSimpleName(), adapter.id());
        return true;
    }

    private EnchantGuard() {}
}
