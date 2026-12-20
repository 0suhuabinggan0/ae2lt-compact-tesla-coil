package com.moakiee.ae2lt.compact;

import appeng.block.AEBaseBlock;
import appeng.block.AEBaseEntityBlock;
import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.menu.locator.MenuLocators;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Single-block compact Tesla coil. Right-click without an item opens the
 * control panel; right-click with dust, matrix or upgrade deposits materials.
 */
public final class CompactTeslaCoilBlock extends AEBaseEntityBlock<CompactTeslaCoilBlockEntity> {
    public CompactTeslaCoilBlock() {
        super(AEBaseBlock.metalProps().noOcclusion().forceSolidOn());
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack heldItem, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (CompactTeslaCoilBlockEntity.isDust(heldItem)
                || CompactTeslaCoilBlockEntity.isOverloadCrystal(heldItem)
                || CompactTeslaCoilBlockEntity.isMatrix(heldItem)
                || CompactTeslaCoilBlockEntity.isDirectEhvUpgrade(heldItem)
                || CompactTeslaCoilBlockEntity.isOverloadCrystalUpgrade(heldItem)) {
            if (level.isClientSide()) {
                return ItemInteractionResult.sidedSuccess(true);
            }
            CompactTeslaCoilBlockEntity be = this.getBlockEntity(level, pos);
            if (be != null && be.handleItemInsert(heldItem)) {
                return ItemInteractionResult.sidedSuccess(false);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        return super.useItemOn(heldItem, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hitResult) {
        if (!level.isClientSide()) {
            CompactTeslaCoilBlockEntity be = this.getBlockEntity(level, pos);
            if (be != null) {
                be.openMenu(player, MenuLocators.forBlockEntity(be));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
