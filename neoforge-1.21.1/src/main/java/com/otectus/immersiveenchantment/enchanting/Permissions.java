package com.otectus.immersiveenchantment.enchanting;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

@EventBusSubscriber(modid = ImmersiveEnchantment.MOD_ID)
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
