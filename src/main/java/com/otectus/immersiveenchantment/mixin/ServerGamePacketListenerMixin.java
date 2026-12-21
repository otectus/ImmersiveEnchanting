package com.otectus.immersiveenchantment.mixin;

import com.otectus.immersiveenchantment.enchanting.EnchantGuard;
import com.otectus.immersiveenchantment.session.RitualSessionManager;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Server guard:
 * <ul>
 *   <li>Rejects direct enchant-button packets while a ritual (or denial) applies, without touching non-offer buttons
 *       when idle.</li>
 *   <li>Locks ordinary container clicks (pickup, quick-move, drag, swap, throw, pickup-all) on the exact menu while
 *       an active ritual owns it (or a shared persistent table inventory), resynchronizing slots and carried stack.</li>
 * </ul>
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleContainerButtonClick", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;clickMenuButton(Lnet/minecraft/world/entity/player/Player;I)Z"))
    private void immersiveenchantment$guardEnchantButton(ServerboundContainerButtonClickPacket packet, CallbackInfo ci) {
        if (EnchantGuard.shouldBlock(player, player.containerMenu, packet.getButtonId())) {
            ci.cancel();
            if (RitualSessionManager.isMenuLocked(player, player.containerMenu)) {
                player.containerMenu.sendAllDataToRemote();
            }
        }
    }

    @Inject(method = "handleContainerClick", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;clicked(IILnet/minecraft/world/inventory/ClickType;Lnet/minecraft/world/entity/player/Player;)V"))
    private void immersiveenchantment$guardActiveRitualSlots(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        if (player.containerMenu != null && player.containerMenu.containerId == packet.getContainerId()
                && RitualSessionManager.isMenuLocked(player, player.containerMenu)) {
            ci.cancel();
            player.containerMenu.sendAllDataToRemote();
        }
    }
}
