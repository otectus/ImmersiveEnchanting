package com.otectus.immersiveenchantment.test;

import com.otectus.immersiveenchanting.api.EnchantingContextAdapter;
import com.otectus.immersiveenchanting.api.OfferSnapshot;
import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.compat.easymagic.EasyMagicAdapter;
import com.otectus.immersiveenchantment.enchanting.AdapterRegistry;
import com.otectus.immersiveenchantment.enchanting.EnchantGuard;
import com.otectus.immersiveenchantment.network.RitualAbortedS2C;
import com.otectus.immersiveenchantment.network.RitualInputBatchC2S;
import com.otectus.immersiveenchantment.network.RitualResolvedS2C;
import com.otectus.immersiveenchantment.network.RitualStartedS2C;
import com.otectus.immersiveenchantment.ritual.Autoplay;
import com.otectus.immersiveenchantment.ritual.RitualPattern;
import com.otectus.immersiveenchantment.session.RitualSessionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Easy Magic 21.1.x compatibility GameTests. Active only when {@code -PcompatMods=easymagic} is loaded;
 * succeeds immediately without linking any Easy Magic classes otherwise.
 */
@GameTestHolder(ImmersiveEnchantment.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EasyMagicGameTests {
    private static final int RITUAL_TIMEOUT = 900;

    private static boolean skipped(GameTestHelper h) {
        if (ModList.get().isLoaded("easymagic")) return false;
        h.succeed();
        return true;
    }

    @GameTest(template = "empty", timeoutTicks = RITUAL_TIMEOUT)
    public static void easyMagicAdapterOwnsMenuPreservesRerollAndBindsCleanly(GameTestHelper h) {
        if (skipped(h)) return;
        FakePlayer p = TestSupport.player(h);
        TestSupport.table(h);
        Block easyTable = BuiltInRegistries.BLOCK.getOptional(
                ResourceLocation.fromNamespaceAndPath("easymagic", "enchanting_table")).orElse(Blocks.ENCHANTING_TABLE);
        h.setBlock(TestSupport.TABLE, easyTable);
        BlockPos pos = h.absolutePos(TestSupport.TABLE);
        MenuProvider provider = h.getLevel().getBlockState(pos).getMenuProvider(h.getLevel(), pos);
        h.assertTrue(provider != null, "Easy Magic enchanting table provides a menu");
        AbstractContainerMenu raw = provider.createMenu(960, p.getInventory(), p);
        h.assertTrue(raw instanceof EnchantmentMenu && raw.getClass().getName().equals("fuzs.easymagic.world.inventory.ModEnchantmentMenu"),
                "Easy Magic menu opened, got " + raw);
        EnchantmentMenu menu = (EnchantmentMenu) raw;
        p.containerMenu = menu;

        EnchantingContextAdapter adapter = AdapterRegistry.find(p, menu).orElse(null);
        h.assertTrue(adapter != null && adapter.id().equals(EasyMagicAdapter.ID),
                "EasyMagicAdapter owns ModEnchantmentMenu, got " + (adapter == null ? "null" : adapter.id()));
        var cap = adapter.tablePresentation(p, menu).orElse(null);
        h.assertTrue(cap != null && cap.persistentInventory(), "Easy Magic reports persistent table inventory");

        menu.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 10));
        menu.getSlot(0).set(new ItemStack(Items.DIAMOND_SWORD));
        menu.slotsChanged(menu.getSlot(0).container);
        h.assertTrue(EnchantGuard.shouldBlock(p, menu, 2), "offer buttons are guarded for rituals");
        h.assertTrue(!EnchantGuard.shouldBlock(p, menu, 4), "Easy Magic reroll button (4) is never intercepted as a ritual");

        OfferSnapshot plan = adapter.snapshot(p, menu, 2).orElseThrow();
        h.assertTrue(!plan.plannedEnchantments().isEmpty(), "Easy Magic offer 3 has planned enchantments");

        RitualSessionManager.start(p, menu.containerId, 2, 1f);
        RitualStartedS2C started = TestSupport.last(p, RitualStartedS2C.class);
        h.assertTrue(started != null, "ritual started: " + TestSupport.last(p, RitualAbortedS2C.class));
        RitualPattern pattern = TestSupport.pattern(started);
        h.runAfterDelay(TestSupport.ticks(pattern.endMs() + 300), () -> {
            RitualSessionManager.receiveInputs(p, new RitualInputBatchC2S(started.sessionId(), 0, true, Autoplay.perfect(pattern)));
            RitualResolvedS2C resolved = TestSupport.last(p, RitualResolvedS2C.class);
            h.assertTrue(resolved != null && resolved.band().grantsFull(), "perfect ritual binds on Easy Magic table");
            h.assertTrue(!TestSupport.enchantments(menu.getSlot(0).getItem()).isEmpty(), "sword enchanted cleanly");
            h.assertTrue(p.experienceLevel == 27 && menu.getSlot(1).getItem().getCount() == 7, "charged once");
            h.succeed();
        });
    }

    private EasyMagicGameTests() {}
}
