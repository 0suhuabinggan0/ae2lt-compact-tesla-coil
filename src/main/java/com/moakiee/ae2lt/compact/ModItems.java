package com.moakiee.ae2lt.compact;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(CompactTeslaCoilMod.MOD_ID);

    public static final DeferredItem<BlockItem> COMPACT_TESLA_COIL =
            ITEMS.register("compact_tesla_coil",
                    () -> new BlockItem(ModBlocks.COMPACT_TESLA_COIL.get(), new Item.Properties().stacksTo(64)));

    public static final DeferredItem<Item> DIRECT_EHV_UPGRADE =
            ITEMS.register("direct_ehv_upgrade",
                    () -> new DirectEhvUpgradeItem(new Item.Properties().stacksTo(64)));

    public static final DeferredItem<Item> OVERLOAD_CRYSTAL_UPGRADE =
            ITEMS.register("overload_crystal_upgrade",
                    () -> new OverloadCrystalUpgradeItem(new Item.Properties().stacksTo(64)));

    private ModItems() {
    }
}
