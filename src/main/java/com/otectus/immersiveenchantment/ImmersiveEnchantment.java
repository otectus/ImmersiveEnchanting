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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(ImmersiveEnchantment.MOD_ID)
public class ImmersiveEnchantment {
    public static final String MOD_ID = ModIdentity.ID;
    public static final Logger LOGGER = LogUtils.getLogger();

    public ImmersiveEnchantment() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModSounds.SOUNDS.register(modBus);

        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        modBus.addListener(ServerConfig::onConfigChanged);

        modBus.addListener(this::commonSetup);
        modBus.addListener(this::loadComplete);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSetup.init(modBus));
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ModNetwork.register();
            AdapterRegistry.registerBuiltIn();
            CompatibilityBootstrap.init();
        });
    }

    private void loadComplete(final FMLLoadCompleteEvent event) {
        AdapterRegistry.freeze();
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }

    /** Diagnostic logging for adapter choice, profiles, complexity and session transitions. */
    public static void debug(String message, Object... args) {
        if (ServerConfig.verboseLogging()) LOGGER.info("[ritual] " + message, args);
        else LOGGER.debug("[ritual] " + message, args);
    }
}
