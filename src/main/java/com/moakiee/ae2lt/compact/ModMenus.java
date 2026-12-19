package com.moakiee.ae2lt.compact;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, CompactTeslaCoilMod.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<CompactTeslaCoilMenu>> COMPACT_TESLA_COIL =
            MENUS.register("compact_tesla_coil", () -> CompactTeslaCoilMenu.TYPE);

    private ModMenus() {
    }
}
