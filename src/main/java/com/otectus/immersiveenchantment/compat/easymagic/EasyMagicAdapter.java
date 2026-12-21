package com.otectus.immersiveenchantment.compat.easymagic;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchanting.api.TablePresentationCapability;
import com.otectus.immersiveenchantment.enchanting.VanillaEnchantingAdapter;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

/**
 * Easy Magic 8.x ({@code fuzs.easymagic.world.inventory.ModEnchantmentMenu}). Its menu subclasses the vanilla one:
 * it swaps the vanilla item container for the table's persistent inventory (through the same field this mod reads),
 * builds offers with the vanilla private {@code getEnchantmentList}, and delegates offer buttons 0-2 to the vanilla
 * {@code clickMenuButton}. So capture and application are exactly the vanilla adapter's, and:
 * <ul>
 *   <li>the reroll button (id 4) is not an offer and is never intercepted or guarded, and a ritual never rerolls;</li>
 *   <li>items and lapis stay in the table's own inventory; a ritual closed mid-way is settled against it by the
 *       session tick, because this menu's {@code removed} does not call the vanilla one;</li>
 *   <li>offer previews follow Easy Magic's own offer updates through the vanilla offer arrays.</li>
 * </ul>
 * Needs no compile-time dependency: the menu is recognised by class name.
 */
public final class EasyMagicAdapter extends VanillaEnchantingAdapter {
    public static final ResourceLocation ID = ImmersiveEnchantment.id("easymagic");
    static final String MENU_CLASS = "fuzs.easymagic.world.inventory.ModEnchantmentMenu";
    public static final int REROLL_BUTTON_ID = 4;

    private static volatile Method canUseRerollMethod;
    private static volatile Method rerollCatalystCountMethod;
    private static volatile boolean reflectionChecked;

    private final TablePresentationCapability capability = new TablePresentationCapability() {
        @Override
        public boolean persistentInventory() {
            return true;
        }

        @Override
        public List<TableAction> extraActions(ServerPlayer player, AbstractContainerMenu menu) {
            if (!supportsMenu(menu)) return List.of();
            boolean canReroll = queryCanUseReroll(menu);
            int catalysts = queryRerollCatalysts(menu);
            boolean hasItem = menu.slots.size() > 0 && !menu.getSlot(0).getItem().isEmpty();
            boolean hasOffers = menu instanceof EnchantmentMenu em && (em.costs[0] > 0 || em.costs[1] > 0 || em.costs[2] > 0);
            if (!hasItem || !hasOffers) return List.of();
            Component costHint = catalysts >= 0
                    ? Component.translatable("immersive_enchanting.table.action.reroll_catalyst", catalysts)
                    : Component.translatable("immersive_enchanting.table.action.reroll_hint");
            return List.of(new TableAction(REROLL_BUTTON_ID,
                    Component.translatable("immersive_enchanting.table.action.reroll"),
                    costHint, canReroll));
        }
    };

    private static void ensureReflection(AbstractContainerMenu menu) {
        if (reflectionChecked) return;
        reflectionChecked = true;
        try {
            canUseRerollMethod = menu.getClass().getMethod("canUseReroll");
            rerollCatalystCountMethod = menu.getClass().getMethod("getRerollCatalystCount");
        } catch (ReflectiveOperationException ignored) {
            canUseRerollMethod = null;
            rerollCatalystCountMethod = null;
        }
    }

    private static boolean queryCanUseReroll(AbstractContainerMenu menu) {
        ensureReflection(menu);
        Method m = canUseRerollMethod;
        if (m == null) return false;
        try {
            return Boolean.TRUE.equals(m.invoke(menu));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static int queryRerollCatalysts(AbstractContainerMenu menu) {
        ensureReflection(menu);
        Method m = rerollCatalystCountMethod;
        if (m == null) return -1;
        try {
            Object v = m.invoke(menu);
            return v instanceof Integer i ? i : -1;
        } catch (ReflectiveOperationException e) {
            return -1;
        }
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public int priority() {
        return 100;
    }

    @Override
    public boolean supportsMenu(AbstractContainerMenu menu) {
        return menu instanceof EnchantmentMenu && menu.getClass().getName().equals(MENU_CLASS);
    }

    @Override
    public Optional<TablePresentationCapability> tablePresentation(ServerPlayer player, AbstractContainerMenu menu) {
        return supportsMenu(menu) && position(player, menu).isPresent() ? Optional.of(capability) : Optional.empty();
    }

    @Override
    public boolean supportsPhysicalTableClient(AbstractContainerMenu menu) {
        return supportsMenu(menu);
    }

    @Override
    public long offerStateKey(ServerPlayer player, AbstractContainerMenu menu) {
        long base = super.offerStateKey(player, menu);
        if (base == 0L) return 0L;
        long h = base * 31 + (queryCanUseReroll(menu) ? 1 : 0);
        h = h * 31 + queryRerollCatalysts(menu);
        if (menu.slots.size() > 2) {
            ItemStack cat = menu.getSlot(2).getItem();
            h = h * 31 + cat.getCount();
        }
        return h == 0 ? 1 : h;
    }
}
