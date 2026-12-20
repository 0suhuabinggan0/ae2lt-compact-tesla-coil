package com.moakiee.ae2lt.compact;

import appeng.blockentity.AEBaseBlockEntity;
import appeng.api.AECapabilities;
import appeng.menu.MenuOpener;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

@Mod(CompactTeslaCoilMod.MOD_ID)
public final class CompactTeslaCoilMod {
    public static final String MOD_ID = "ae2lt_compact";

    public CompactTeslaCoilMod(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener((BuildCreativeModeTabContentsEvent event) -> buildCreativeTabs(event));
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CompactTeslaCoilBlock block = ModBlocks.COMPACT_TESLA_COIL.get();
            block.setBlockEntity(CompactTeslaCoilBlockEntity.class,
                    ModBlockEntities.COMPACT_TESLA_COIL.get(), null,
                    CompactTeslaCoilBlockEntity::serverTick);
            AEBaseBlockEntity.registerBlockEntityItem(ModBlockEntities.COMPACT_TESLA_COIL.get(),
                    ModItems.COMPACT_TESLA_COIL.get());

            MenuOpener.addOpener(CompactTeslaCoilMenu.TYPE, (player, locator, fromSubMenu) -> {
                if (!(player instanceof ServerPlayer serverPlayer)) {
                    return false;
                }
                BlockEntity located = locator.locate(player, BlockEntity.class);
                if (!(located instanceof CompactTeslaCoilBlockEntity be)) {
                    return false;
                }
                serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> {
                    CompactTeslaCoilMenu menu = new CompactTeslaCoilMenu(id, inventory, be);
                    menu.setLocator(locator);
                    return menu;
                }, Component.translatable("block.ae2lt_compact.compact_tesla_coil")),
                        buffer -> CompactTeslaCoilMenu.writeExtraData(buffer, be.getBlockPos()));
                return true;
            });
        });
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModBlockEntities.COMPACT_TESLA_COIL.get(),
                (be, context) -> be);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.COMPACT_TESLA_COIL.get(),
                (be, side) -> be.getAutomationInventory());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                ModBlockEntities.COMPACT_TESLA_COIL.get(),
                (be, side) -> be.getEnergyStorageCapability(side));
    }

    private static void buildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        String tabPath = event.getTabKey().location().getPath();
        if ("functional_blocks".equals(tabPath)) {
            event.accept(ModItems.COMPACT_TESLA_COIL.get());
        }
        if ("tools_and_utilities".equals(tabPath)) {
            event.accept(ModItems.DIRECT_EHV_UPGRADE.get());
            event.accept(ModItems.OVERLOAD_CRYSTAL_UPGRADE.get());
        }
    }
}
