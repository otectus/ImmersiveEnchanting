package com.otectus.immersiveenchantment.client;

import com.otectus.immersiveenchantment.client.render.table.TableRenderTypes;
import com.otectus.immersiveenchantment.client.render.table.TableSceneRenderer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/** Client-only wiring, reached through {@code DistExecutor} from the mod constructor. */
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
