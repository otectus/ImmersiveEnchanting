package com.otectus.immersiveenchantment.test;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Resource keys and lookup helpers for the datapack-defined test enchantments under {@code ie_test:*}.
 * Loaded only in {@code runGameTestServer}, never packaged into the release jar.
 */
public final class TestContent {
    public static final ResourceLocation ODD_ID = ResourceLocation.fromNamespaceAndPath("ie_test", "odd_binding");
    public static final ResourceLocation PROFILE_DISABLED_ID = ResourceLocation.fromNamespaceAndPath("ie_test", "profile_disabled");
    public static final ResourceKey<Enchantment> ODD_KEY = ResourceKey.create(Registries.ENCHANTMENT, ODD_ID);
    public static final ResourceKey<Enchantment> PROFILE_DISABLED_KEY = ResourceKey.create(Registries.ENCHANTMENT, PROFILE_DISABLED_ID);

    public static Holder<Enchantment> odd(RegistryAccess access) {
        return access.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(ODD_KEY);
    }

    public static Holder<Enchantment> profileDisabled(RegistryAccess access) {
        return access.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(PROFILE_DISABLED_KEY);
    }

    public static Holder<Enchantment> holder(RegistryAccess access, ResourceKey<Enchantment> key) {
        return access.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
    }

    private TestContent() {}
}
