package com.otectus.immersiveenchantment.enchanting;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.permission.events.PermissionGatherEvent;
import net.minecraftforge.server.permission.nodes.PermissionNode;
import net.minecraftforge.server.permission.nodes.PermissionTypes;

@Mod.EventBusSubscriber(modid = ImmersiveEnchantment.MOD_ID)
public final class Permissions {
    /** Players with this node enchant instantly when {@code allowServerBypassPermission} is on. Default: nobody. */
    public static final PermissionNode<Boolean> BYPASS_RITUAL = new PermissionNode<>(ImmersiveEnchantment.MOD_ID, "bypass_ritual",
            PermissionTypes.BOOLEAN, (player, uuid, context) -> false);

    @SubscribeEvent
    public static void onGatherNodes(PermissionGatherEvent.Nodes event) {
        event.addNodes(BYPASS_RITUAL);
    }

    private Permissions() {}
}
