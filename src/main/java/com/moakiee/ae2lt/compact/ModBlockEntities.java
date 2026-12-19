package com.moakiee.ae2lt.compact;

import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CompactTeslaCoilMod.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CompactTeslaCoilBlockEntity>>
            COMPACT_TESLA_COIL = BLOCK_ENTITY_TYPES.register("compact_tesla_coil",
                    () -> new BlockEntityType<>(CompactTeslaCoilBlockEntity::new,
                            Set.of(ModBlocks.COMPACT_TESLA_COIL.get()), null));

    private ModBlockEntities() {
    }
}
