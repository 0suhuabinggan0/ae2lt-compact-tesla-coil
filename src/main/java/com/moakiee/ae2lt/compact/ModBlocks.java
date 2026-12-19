package com.moakiee.ae2lt.compact;

import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(CompactTeslaCoilMod.MOD_ID);

    public static final DeferredBlock<CompactTeslaCoilBlock> COMPACT_TESLA_COIL =
            BLOCKS.register("compact_tesla_coil", CompactTeslaCoilBlock::new);

    private ModBlocks() {
    }
}
