package com.otectus.immersiveenchantment.client;

import com.otectus.immersiveenchantment.client.render.table.TableRenderTypes;
import com.otectus.immersiveenchantment.client.render.table.TableSceneRenderer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** Client-only wiring, reached only on Dist.CLIENT from the mod constructor. */
public final class ClientSetup {
    public static void init(IEventBus modBus) {
        modBus.addListener(RitualKeyMappings::register);
        modBus.addListener(TableRenderTypes::registerShaders);
        modBus.addListener(ClientSetup::onRegisterReloadListeners);
    }

    private static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) rm -> TableSceneRenderer.onResourceReload());
    }

    private ClientSetup() {}
}
