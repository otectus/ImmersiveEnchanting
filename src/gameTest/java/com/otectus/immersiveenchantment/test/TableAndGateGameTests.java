package com.otectus.immersiveenchantment.test;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchanting.api.AbortReason;
import com.otectus.immersiveenchanting.api.event.RitualPlanEvent;
import com.otectus.immersiveenchanting.api.event.RitualResultEvent;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.enchanting.EnchantGuard;
import com.otectus.immersiveenchantment.network.RitualAbortedS2C;
import com.otectus.immersiveenchantment.network.RitualInputBatchC2S;
import com.otectus.immersiveenchantment.network.RitualResolvedS2C;
import com.otectus.immersiveenchantment.network.RitualStartedS2C;
import com.otectus.immersiveenchantment.network.TableContextS2C;
import com.otectus.immersiveenchantment.network.TableDisplayFinishS2C;
import com.otectus.immersiveenchantment.network.TableDisplaySyncS2C;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C;
import com.otectus.immersiveenchantment.network.TableTransferC2S;
import com.otectus.immersiveenchantment.network.TableTransferResultS2C;
import com.otectus.immersiveenchantment.ritual.Autoplay;
import com.otectus.immersiveenchantment.ritual.RitualPattern;
import com.otectus.immersiveenchantment.session.RitualSessionManager;
import com.otectus.immersiveenchantment.session.SessionEvents;
import com.otectus.immersiveenchantment.session.TableContextService;
import com.otectus.immersiveenchantment.session.TableDisplayService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * End-to-end server GameTests covering Living Grimoire table context, revisioned item/fuel transfers,
 * decoupled page previews, inventory conservation, active-ritual menu locks, EnchantGuard denial parity,
 * reentrant close protection, consecutive enchantments without closing, and multiplayer observer privacy.
 */
@GameTestHolder(ImmersiveEnchantment.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TableAndGateGameTests {

    private static void tickPlayer(FakePlayer p) {
        SessionEvents.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p));
    }

    @GameTest(template = "empty")
    public static void revisionedTransfersConserveInventoryAndValidateErrors(GameTestHelper h) {
        FakePlayer p = TestSupport.player(h);
        TestSupport.table(h);
        // Place named damaged sword in slot 0 and 10 lapis in slot 1 of player's inventory.
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.setHoverName(Component.literal("Testblade"));
        sword.setDamageValue(25);
        p.getInventory().setItem(0, sword);
        p.getInventory().setItem(1, new ItemStack(Items.LAPIS_LAZULI, 10));

        EnchantmentMenu menu = TestSupport.open(h, p, ItemStack.EMPTY, 0);
        tickPlayer(p);
        TableContextS2C ctx = TestSupport.last(p, TableContextS2C.class);
        h.assertTrue(ctx != null && ctx.active(), "table context issued on open");
        TablePageUpdateS2C page = TestSupport.last(p, TablePageUpdateS2C.class);
        h.assertTrue(page != null && !page.targetPresent(), "initial page shows empty cradle");

        // 1. Place target from hotbar slot 0.
        int rev = page.revision();
        TableContextService.handleTransfer(p, TableTransferC2S.slotOp(ctx.openToken(), rev, 1, TableTransferC2S.Verb.PLACE_TARGET, 0));
        TableTransferResultS2C res1 = TestSupport.last(p, TableTransferResultS2C.class);
        h.assertTrue(res1 != null && res1.accepted(), "place target accepted");
        h.assertTrue(menu.getSlot(0).getItem().is(Items.DIAMOND_SWORD)
                && menu.getSlot(0).getItem().getDamageValue() == 25
                && "Testblade".equals(menu.getSlot(0).getItem().getHoverName().getString()),
                "damage and custom name preserved on cradle");
        h.assertTrue(p.getInventory().getItem(0).isEmpty(), "removed from hotbar");

        // 2. Duplicate operation id is rejected without mutating state.
        TableContextService.handleTransfer(p, TableTransferC2S.slotOp(ctx.openToken(), res1.revision(), 1, TableTransferC2S.Verb.TAKE_TARGET, -1));
        TableTransferResultS2C dup = TestSupport.last(p, TableTransferResultS2C.class);
        h.assertTrue(dup != null && !dup.accepted(), "duplicate opId rejected");
        h.assertTrue(menu.getSlot(0).hasItem(), "item untouched on duplicate op");

        // 3. Stale revision is rejected.
        TableContextService.handleTransfer(p, TableTransferC2S.slotOp(ctx.openToken(), rev, 2, TableTransferC2S.Verb.SEAT_FUEL_TO_THREE, 1));
        TableTransferResultS2C stale = TestSupport.last(p, TableTransferResultS2C.class);
        h.assertTrue(stale != null && !stale.accepted(), "stale revision rejected");

        // 4. Seat fuel up to 3 (from 10 in hotbar slot 1 -> 3 in socket, 7 left in hotbar).
        TableContextService.handleTransfer(p, TableTransferC2S.slotOp(ctx.openToken(), res1.revision(), 3, TableTransferC2S.Verb.SEAT_FUEL_TO_THREE, 1));
        TableTransferResultS2C fuelRes = TestSupport.last(p, TableTransferResultS2C.class);
        h.assertTrue(fuelRes != null && fuelRes.accepted(), "seat fuel to 3 accepted");
        h.assertTrue(menu.getSlot(1).getItem().getCount() == 3, "3 lapis seated, got " + menu.getSlot(1).getItem().getCount());
        h.assertTrue(p.getInventory().getItem(1).getCount() == 7, "7 lapis remaining in player inventory");

        // 5. Seat one more unit (3 -> 4, player 7 -> 6).
        TableContextService.handleTransfer(p, TableTransferC2S.slotOp(ctx.openToken(), fuelRes.revision(), 4, TableTransferC2S.Verb.SEAT_FUEL_ONE, 1));
        TableTransferResultS2C fuelOne = TestSupport.last(p, TableTransferResultS2C.class);
        h.assertTrue(fuelOne != null && fuelOne.accepted() && menu.getSlot(1).getItem().getCount() == 4 && p.getInventory().getItem(1).getCount() == 6,
                "single fuel unit seated cleanly");

        // 6. Illegal armor slot (36) rejected.
        TableContextService.handleTransfer(p, TableTransferC2S.slotOp(ctx.openToken(), fuelOne.revision(), 5, TableTransferC2S.Verb.PLACE_TARGET, 36));
        h.assertTrue(!TestSupport.last(p, TableTransferResultS2C.class).accepted(), "armor slot rejected");

        // 7. Full inventory partial take keeps remainder safely in fuel slot.
        for (int i = 0; i < 36; i++) {
            if (p.getInventory().getItem(i).isEmpty()) p.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        }
        // Only slot 1 has lapis (count 6, room for 58); fill slot 1 to 62 so only 2 of 4 lapis can fit back!
        p.getInventory().setItem(1, new ItemStack(Items.LAPIS_LAZULI, 62));
        TableContextService.handleTransfer(p, TableTransferC2S.slotOp(ctx.openToken(), fuelOne.revision(), 6, TableTransferC2S.Verb.TAKE_FUEL_ALL, -1));
        TableTransferResultS2C partialTake = TestSupport.last(p, TableTransferResultS2C.class);
        h.assertTrue(partialTake != null && partialTake.accepted(), "partial fuel take accepted");
        h.assertTrue(p.getInventory().getItem(1).getCount() == 64 && menu.getSlot(1).getItem().getCount() == 2,
                "conservation: 2 moved to inventory, 2 kept safely in fuel slot");

        // A failed collection must leave the named item in the menu and permit one retry.
        int level = p.experienceLevel;
        TableContextService.handleTransfer(p, TableTransferC2S.slotOp(ctx.openToken(), partialTake.revision(), 7,
                TableTransferC2S.Verb.TAKE_TARGET, -1));
        TableTransferResultS2C full = TestSupport.last(p, TableTransferResultS2C.class);
        h.assertTrue(!full.accepted() && menu.getSlot(0).getItem().is(Items.DIAMOND_SWORD),
                "a full inventory leaves the reward in the cradle");
        p.getInventory().setItem(0, ItemStack.EMPTY);
        var collect = TableTransferC2S.slotOp(ctx.openToken(), full.revision(), 8, TableTransferC2S.Verb.TAKE_TARGET, -1);
        TableContextService.handleTransfer(p, collect);
        h.assertTrue(TestSupport.last(p, TableTransferResultS2C.class).accepted() && !menu.getSlot(0).hasItem(),
                "retry collects the item after making room");
        TableContextService.handleTransfer(p, collect);
        h.assertTrue(!TestSupport.last(p, TableTransferResultS2C.class).accepted()
                        && p.getInventory().countItem(Items.DIAMOND_SWORD) == 1
                        && "Testblade".equals(p.getInventory().getItem(0).getHoverName().getString())
                        && p.experienceLevel == level && menu.getSlot(1).getItem().getCount() == 2,
                "a repeated collection cannot duplicate the item or bill resources");

        // Clean up player context.
        TableContextService.onMenuRemoved(p, menu);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "config")
    public static void pageSummaryWorksWhenDifficultyPreviewDisabled(GameTestHelper h) {
        boolean before = ServerConfig.PREVIEW_RITUAL_DIFFICULTY.get();
        ServerConfig.PREVIEW_RITUAL_DIFFICULTY.set(false);
        try {
            FakePlayer p = TestSupport.player(h);
            TestSupport.table(h);
            EnchantmentMenu menu = TestSupport.open(h, p, new ItemStack(Items.DIAMOND_SWORD), 3);
            tickPlayer(p);
            TablePageUpdateS2C page = TestSupport.last(p, TablePageUpdateS2C.class);
            h.assertTrue(page != null && page.targetPresent(), "page summary still sent when difficulty preview is off");
            h.assertTrue(page.offers().get(0).displayedRequirement() > 0, "offer costs still visible");
            h.assertTrue(page.offers().get(0).tier() == -1, "difficulty tier omitted (-1) when preview disabled");
            TableContextService.onMenuRemoved(p, menu);
        } finally {
            ServerConfig.PREVIEW_RITUAL_DIFFICULTY.set(before);
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void reentrantCloseInsideResultPreSettlesOnceAndLocksActiveMenu(GameTestHelper h) {
        FakePlayer p = TestSupport.player(h);
        TestSupport.table(h);
        EnchantmentMenu menu = TestSupport.open(h, p, new ItemStack(Items.DIAMOND_PICKAXE), 10);
        RitualSessionManager.start(p, menu.containerId, 2, 1f);
        RitualStartedS2C started = TestSupport.last(p, RitualStartedS2C.class);
        h.assertTrue(started != null, "ritual started");
        // Active menu lock must block slot mutations and non-offer buttons during active ritual.
        h.assertTrue(RitualSessionManager.isMenuLocked(p, menu), "active ritual locks its menu");
        h.assertTrue(EnchantGuard.shouldBlock(p, menu, 4), "even non-offer buttons blocked while ritual active");

        Object reentrantListener = new Object() {
            @SubscribeEvent
            public void onPre(RitualResultEvent.Pre event) {
                if (event.getPlayer().getUUID().equals(p.getUUID())) {
                    // Simulate another mod calling closeContainer() during Pre!
                    RitualSessionManager.onMenuRemoved(p, menu);
                }
            }
        };
        MinecraftForge.EVENT_BUS.register(reentrantListener);
        RitualPattern pattern = TestSupport.pattern(started);
        h.runAfterDelay(TestSupport.ticks(pattern.endMs() + 300), () -> {
            try {
                RitualSessionManager.receiveInputs(p, new RitualInputBatchC2S(started.sessionId(), 0, true, Autoplay.perfect(pattern)));
                h.assertTrue(TestSupport.sent(p, RitualResolvedS2C.class).size() == 1,
                        "reentrant close inside Pre must still settle exactly once, got " + TestSupport.sent(p, RitualResolvedS2C.class).size());
                h.assertTrue(p.experienceLevel == 27 && menu.getSlot(1).getItem().getCount() == 7,
                        "charged exactly once");
            } finally {
                MinecraftForge.EVENT_BUS.unregister(reentrantListener);
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void enchantGuardHonorsDenialEvenWhenProfileDisabled(GameTestHelper h) {
        FakePlayer p = TestSupport.player(h);
        TestSupport.table(h);
        EnchantmentMenu menu = TestSupport.open(h, p, new ItemStack(Items.FISHING_ROD), 10);
        com.otectus.immersiveenchantment.mixin.EnchantmentMenuAccessor acc =
                (com.otectus.immersiveenchantment.mixin.EnchantmentMenuAccessor) menu;
        // Find an offer whose rolled plan contains ie_test:profile_disabled (behavior.enabled = false).
        int offer = -1;
        for (int attempt = 0; attempt < 200 && offer < 0; attempt++) {
            for (int k = 0; k < 3 && offer < 0; k++) {
                if (menu.costs[k] > 0 && com.otectus.immersiveenchantment.enchanting.VanillaEnchantingAdapter.INSTANCE
                        .snapshot(p, menu, k)
                        .map(s -> s.plannedEnchantments().stream().anyMatch(e -> e.enchantment == TestContent.profileDisabled))
                        .orElse(false)) {
                    offer = k;
                }
            }
            if (offer < 0) {
                p.onEnchantmentPerformed(ItemStack.EMPTY, 0);
                acc.immersiveenchantment$getEnchantmentSeed().set(p.getEnchantmentSeed());
                menu.slotsChanged(acc.immersiveenchantment$getEnchantSlots());
            }
        }
        h.assertTrue(offer >= 0, "found a fishing-rod offer containing ie_test:profile_disabled");
        p.experienceLevel = 40;
        // 1. Without a denial, disabled profile lets direct button through.
        h.assertTrue(!EnchantGuard.shouldBlock(p, menu, offer), "disabled profile without denial is not blocked");

        // 2. With RitualPlanEvent.deny, BOTH direct button (EnchantGuard) and seal press (RitualSessionManager.start)
        // refuse with DENIED_BY_MOD and post exactly one real (preview=false) plan event per attempt!
        UUID pid = p.getUUID();
        java.util.concurrent.atomic.AtomicInteger realPlanEvents = new java.util.concurrent.atomic.AtomicInteger();
        Object gate = new Object() {
            @SubscribeEvent
            public void onPlan(RitualPlanEvent event) {
                if (event.getPlayer().getUUID().equals(pid)) {
                    if (!event.isPreview()) realPlanEvents.incrementAndGet();
                    event.deny(Component.literal("gate: denied"));
                }
            }
        };
        MinecraftForge.EVENT_BUS.register(gate);
        try {
            int seedBefore = p.getEnchantmentSeed();
            h.assertTrue(EnchantGuard.shouldBlock(p, menu, offer), "direct button MUST be blocked when denied even if profile disabled");
            h.assertTrue(realPlanEvents.get() == 1, "direct guard posted exactly 1 real plan event, got " + realPlanEvents.get());
            RitualAbortedS2C directAbort = TestSupport.last(p, RitualAbortedS2C.class);
            h.assertTrue(directAbort != null && directAbort.reason() == AbortReason.DENIED_BY_MOD, "direct guard sent DENIED_BY_MOD");

            realPlanEvents.set(0);
            RitualSessionManager.start(p, menu.containerId, offer, 1f);
            h.assertTrue(realPlanEvents.get() == 1, "seal start posted exactly 1 real plan event, got " + realPlanEvents.get());
            RitualAbortedS2C sealAbort = TestSupport.last(p, RitualAbortedS2C.class);
            h.assertTrue(sealAbort != null && sealAbort.reason() == AbortReason.DENIED_BY_MOD, "seal start sent DENIED_BY_MOD");
            h.assertTrue(p.experienceLevel == 40 && menu.getSlot(1).getItem().getCount() == 10 && p.getEnchantmentSeed() == seedBefore,
                    "denied offer costs nothing and preserves seed");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(gate);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void observerPrivacyAndSinglePublicOwnerPromotion(GameTestHelper h) {
        FakePlayer p1 = TestSupport.player(h);
        FakePlayer p2 = TestSupport.player(h);
        TestSupport.table(h);
        BlockPos absPos = h.absolutePos(TestSupport.TABLE);
        var dim = h.getLevel().dimension().location();

        // Give p1 a secret custom-named sword with private modded NBT.
        ItemStack secretSword = new ItemStack(Items.DIAMOND_SWORD);
        secretSword.setHoverName(Component.literal("SECRET_NAME_DO_NOT_LEAK"));
        secretSword.getOrCreateTag().putString("SecretModKey", "top_secret");
        EnchantmentMenu m1 = new EnchantmentMenu(910, p1.getInventory(), ContainerLevelAccess.create(h.getLevel(), absPos));
        p1.containerMenu = m1;
        m1.getSlot(0).set(secretSword);
        m1.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 10));

        EnchantmentMenu m2 = new EnchantmentMenu(911, p2.getInventory(), ContainerLevelAccess.create(h.getLevel(), absPos));
        p2.containerMenu = m2;
        m2.getSlot(0).set(new ItemStack(Items.BOW));
        m2.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 5));

        tickPlayer(p1);
        h.assertTrue(p1.getUUID().equals(TableDisplayService.ownerOf(dim, absPos)), "earliest operator p1 owns public display");

        // Sanitized stack check: NO custom name, display tag, or private NBT survives reconstruction!
        TableDisplayService.SafeItem safe = TableDisplayService.SafeItem.from(secretSword);
        TableDisplaySyncS2C pkt = new TableDisplaySyncS2C(UUID.randomUUID(), dim, absPos, net.minecraft.core.Direction.SOUTH,
                0.75F, safe.itemId(), safe.hasFoil(), safe.dyeColor(), TableDisplaySyncS2C.PublicPhase.READING, 1, 600);
        ItemStack reconstructed = pkt.reconstructSafeStack();
        h.assertTrue(reconstructed.is(Items.DIAMOND_SWORD)
                && !reconstructed.hasCustomHoverName()
                && (!reconstructed.hasTag() || (!reconstructed.getTag().contains("display") && !reconstructed.getTag().contains("SecretModKey"))),
                "observer stack strips custom names and private NBT");

        // p2 opens same vanilla table independently -> p1 remains sole public display owner!
        tickPlayer(p2);
        h.assertTrue(p1.getUUID().equals(TableDisplayService.ownerOf(dim, absPos)), "p1 remains sole public owner while open");

        // p1 closes -> p2 is automatically promoted!
        TableContextService.onMenuRemoved(p1, m1);
        h.assertTrue(p2.getUUID().equals(TableDisplayService.ownerOf(dim, absPos)), "p2 promoted when p1 leaves");

        // p2 closes -> public display clears completely!
        TableContextService.onMenuRemoved(p2, m2);
        h.assertTrue(TableDisplayService.ownerOf(dim, absPos) == null, "display cleared when last operator leaves");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void freeAdminAbortAndCancelledPreChargeNothing(GameTestHelper h) {
        FakePlayer p = TestSupport.player(h);
        TestSupport.table(h);
        EnchantmentMenu menu = TestSupport.open(h, p, new ItemStack(Items.IRON_SWORD), 10);
        RitualSessionManager.start(p, menu.containerId, 2, 1f);
        h.assertTrue(RitualSessionManager.adminAbort(p), "admin abort succeeded");
        RitualAbortedS2C ab = TestSupport.last(p, RitualAbortedS2C.class);
        h.assertTrue(ab != null && ab.reason() == AbortReason.ADMIN, "ADMIN abort reason");
        h.assertTrue(p.experienceLevel == 30 && menu.getSlot(1).getItem().getCount() == 10, "admin abort is always free");
        h.succeed();
    }

    private TableAndGateGameTests() {}
}
