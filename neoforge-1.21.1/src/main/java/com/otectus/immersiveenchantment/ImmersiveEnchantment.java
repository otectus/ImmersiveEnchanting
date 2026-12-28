package com.otectus.immersiveenchantment;

import com.mojang.logging.LogUtils;
import com.otectus.immersiveenchantment.client.ClientSetup;
import com.otectus.immersiveenchantment.compat.CompatibilityBootstrap;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.enchanting.AdapterRegistry;
import com.otectus.immersiveenchantment.network.ModNetwork;
import com.otectus.immersiveenchantment.registry.ModSounds;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

@Mod(ImmersiveEnchantment.MOD_ID)
public class ImmersiveEnchantment {
    public static final String MOD_ID = ModIdentity.ID;
    public static final Logger LOGGER = LogUtils.getLogger();

    public ImmersiveEnchantment(IEventBus modBus, ModContainer container) {
        ModSounds.SOUNDS.register(modBus);

        container.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        modBus.addListener(ServerConfig::onConfigChanged);
        modBus.addListener(ModNetwork::register);

        modBus.addListener(this::commonSetup);
        modBus.addListener(this::loadComplete);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientSetup.init(modBus);
        }
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            AdapterRegistry.registerBuiltIn();
            CompatibilityBootstrap.init();
        });
    }

    private void loadComplete(final FMLLoadCompleteEvent event) {
        AdapterRegistry.freeze();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    /** Diagnostic logging for adapter choice, profiles, complexity and session transitions. */
    public static void debug(String message, Object... args) {
        if (ServerConfig.verboseLogging()) LOGGER.info("[ritual] " + message, args);
        else LOGGER.debug("[ritual] " + message, args);
    }
}
