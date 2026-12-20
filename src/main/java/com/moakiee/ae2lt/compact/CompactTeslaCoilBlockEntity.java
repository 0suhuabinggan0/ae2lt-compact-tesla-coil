package com.moakiee.ae2lt.compact;

import appeng.api.config.Actionable;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.orientation.BlockOrientation;
import appeng.api.orientation.RelativeSide;
import appeng.api.stacks.AEKey;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuHostLocator;
import com.moakiee.ae2lt.me.key.LightningKey;
import com.moakiee.ae2lt.grid.FrequencyBindingHelper;
import com.moakiee.ae2lt.grid.FrequencyBindingHost;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

public class CompactTeslaCoilBlockEntity extends AENetworkedBlockEntity implements IActionHost, FrequencyBindingHost {
    public static final int BATCH_SIZE = 64;
    public static final int PROCESS_TICKS = 5;
    public static final long ENERGY_CAPACITY = CompactTeslaCoilEnergyStorage.CAPACITY;
    private static final long DIRECT_EHV_ENERGY_PER_OPERATION = 700_000L;
    private static final int DIRECT_EHV_DUST_PER_OPERATION = 16;
    /** 64 parallel direct-EHV operations consume 16 dust each: 16 * 64 = 1024. */
    public static final int DUST_SLOT_CAPACITY = DIRECT_EHV_DUST_PER_OPERATION * BATCH_SIZE;

    private static final ResourceLocation DUST_ID =
            ResourceLocation.fromNamespaceAndPath("ae2lt", "overload_crystal_dust");
    private static final ResourceLocation OVERLOAD_CRYSTAL_ID =
            ResourceLocation.fromNamespaceAndPath("ae2lt", "overload_crystal");
    private static final ResourceLocation MATRIX_ID =
            ResourceLocation.fromNamespaceAndPath("ae2lt", "lightning_collapse_matrix");
    public static final int DUST_SLOT = 0;
    public static final int MATRIX_SLOT = 1;
    public static final int UPGRADE_SLOT = 2;
    public static final int CRYSTAL_UPGRADE_SLOT = 3;
    public static final int INVENTORY_SIZE = 4;

    public enum Mode {
        HIGH_VOLTAGE("high_voltage", 25_000L, 2, 0L),
        EXTREME_HIGH_VOLTAGE("extreme_high_voltage", 500_000L, 0, 8L);

        private final String serializedName;
        private final long totalEnergyPerOperation;
        private final int dustPerOperation;
        private final long highVoltagePerOperation;

        Mode(String serializedName, long totalEnergyPerOperation, int dustPerOperation, long highVoltagePerOperation) {
            this.serializedName = serializedName;
            this.totalEnergyPerOperation = totalEnergyPerOperation;
            this.dustPerOperation = dustPerOperation;
            this.highVoltagePerOperation = highVoltagePerOperation;
        }

        public String id() {
            return this.serializedName;
        }

        public static Mode fromName(String name) {
            return EXTREME_HIGH_VOLTAGE.serializedName.equals(name) ? EXTREME_HIGH_VOLTAGE : HIGH_VOLTAGE;
        }

        public static Mode fromNameOrNull(String name) {
            if (HIGH_VOLTAGE.serializedName.equals(name)) {
                return HIGH_VOLTAGE;
            }
            if (EXTREME_HIGH_VOLTAGE.serializedName.equals(name)) {
                return EXTREME_HIGH_VOLTAGE;
            }
            return null;
        }

        public Mode next() {
            return this == HIGH_VOLTAGE ? EXTREME_HIGH_VOLTAGE : HIGH_VOLTAGE;
        }

        public long totalEnergyPerOperation() {
            return this.totalEnergyPerOperation;
        }

        public int dustPerOperation() {
            return this.dustPerOperation;
        }

        public long highVoltagePerOperation() {
            return this.highVoltagePerOperation;
        }

        public LightningKey outputKey() {
            return this == EXTREME_HIGH_VOLTAGE ? LightningKey.EXTREME_HIGH_VOLTAGE : LightningKey.HIGH_VOLTAGE;
        }

        public String translationKey() {
            return "tooltip.ae2lt_compact.mode." + this.serializedName;
        }
    }

    private final LargeStackInventory inventory = new LargeStackInventory(
            INVENTORY_SIZE,
            this::onInventoryChanged,
            slot -> isInputSlot(slot) ? DUST_SLOT_CAPACITY : 1,
            (slot, stack) -> isInputSlot(slot) ? isDust(stack) || isOverloadCrystal(stack)
                    : slot == MATRIX_SLOT ? isMatrix(stack)
                    : isUpgradeSlot(slot) && isUpgradeCard(stack)) {
        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (isUpgradeSlot(slot) && CompactTeslaCoilBlockEntity.this.lockedMode != null) {
                return stack;
            }
            if (slot == DUST_SLOT && isOverloadCrystal(stack)
                    && !CompactTeslaCoilBlockEntity.this.hasCrystalUpgradeInstalled()) {
                return stack;
            }
            return super.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (isUpgradeSlot(slot) && CompactTeslaCoilBlockEntity.this.lockedMode != null) {
                return ItemStack.EMPTY;
            }
            return super.extractItem(slot, amount, simulate);
        }
    };

    private final CompactTeslaCoilEnergyStorage energyStorage =
            new CompactTeslaCoilEnergyStorage(ENERGY_CAPACITY, this::onEnergyChanged);
    private final CompactTeslaCoilLogic logic;
    private final FrequencyBindingHelper frequencyBinding = new FrequencyBindingHelper(this);

    private Mode selectedMode = Mode.HIGH_VOLTAGE;
    private Mode lockedMode;
    private long lockedBatchSize;
    private long consumedEnergy;
    private int processingTicksSpent;
    private boolean working;

    public CompactTeslaCoilBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.COMPACT_TESLA_COIL.get(), pos, blockState);
        this.logic = new CompactTeslaCoilLogic(this);
        this.getMainNode().setIdlePowerUsage(0.0).addService(
                appeng.api.networking.ticking.IGridTickable.class, this.logic);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CompactTeslaCoilBlockEntity be) {
        if (!level.isClientSide()) {
            be.frequencyBinding.serverTick();
        }
    }

    @Override
    public FrequencyBindingHelper getFrequencyBinding() {
        return this.frequencyBinding;
    }

    @Override
    public AENetworkedBlockEntity getFrequencyBindingBlockEntity() {
        return this;
    }

    @Override
    public void saveFrequencyBindingChanges() {
        this.saveChanges();
    }

    @Override
    public void markFrequencyBindingForUpdate() {
        this.markForUpdate();
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        super.onMainNodeStateChanged(reason);
        this.frequencyBinding.onMainNodeStateChanged(reason);
    }

    @Override
    public void onReady() {
        super.onReady();
        this.frequencyBinding.onReady();
    }

    @Override
    public void setRemoved() {
        this.frequencyBinding.setRemoved();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        this.frequencyBinding.onChunkUnloaded();
        super.onChunkUnloaded();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        this.frequencyBinding.clearRemoved();
    }

    public static boolean isDust(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item dust = BuiltInRegistries.ITEM.get(DUST_ID);
        return dust != null && stack.is(dust);
    }

    public static boolean isOverloadCrystal(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item crystal = BuiltInRegistries.ITEM.get(OVERLOAD_CRYSTAL_ID);
        return crystal != null && stack.is(crystal);
    }

    public static boolean isMatrix(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item matrix = BuiltInRegistries.ITEM.get(MATRIX_ID);
        return matrix != null && stack.is(matrix);
    }

    public static boolean isDirectEhvUpgrade(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return stack.is(ModItems.DIRECT_EHV_UPGRADE.get());
    }

    public static boolean isOverloadCrystalUpgrade(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return stack.is(ModItems.OVERLOAD_CRYSTAL_UPGRADE.get());
    }

    private static boolean isUpgradeCard(ItemStack stack) {
        return isDirectEhvUpgrade(stack) || isOverloadCrystalUpgrade(stack);
    }

    private static boolean isInputSlot(int slot) {
        return slot == DUST_SLOT;
    }

    private static boolean isUpgradeSlot(int slot) {
        return slot == UPGRADE_SLOT || slot == CRYSTAL_UPGRADE_SLOT;
    }

    public IItemHandler getAutomationInventory() {
        return this.inventory;
    }

    public InternalInventory getInternalInventory() {
        return this.inventory;
    }

    public IEnergyStorage getEnergyStorageCapability(Direction side) {
        return this.energyStorage;
    }

    public CompactTeslaCoilEnergyStorage getEnergyStorage() {
        return this.energyStorage;
    }

    public Mode getSelectedMode() {
        return this.selectedMode;
    }

    public boolean hasLockedMode() {
        return this.lockedMode != null;
    }

    public long getConsumedEnergy() {
        return this.consumedEnergy;
    }

    public long getCurrentTotalEnergy() {
        return this.lockedMode == null ? 0L : this.getLockedTotalEnergy();
    }

    public boolean isWorking() {
        return this.working;
    }

    public boolean isMatrixInstalled() {
        return this.hasMatrix();
    }

    public boolean isDirectUpgradeInstalled() {
        return this.hasDirectUpgradeInstalled();
    }

    public boolean isCrystalUpgradeInstalled() {
        return this.hasCrystalUpgradeInstalled();
    }

    public int getProcessingTicksSpent() {
        return this.processingTicksSpent;
    }

    public long getLockedBatchSize() {
        return this.lockedBatchSize;
    }

    public long getAvailableHighVoltage() {
        return this.networkExtract(LightningKey.HIGH_VOLTAGE, Long.MAX_VALUE, Actionable.SIMULATE);
    }

    public long getAvailableExtremeHighVoltage() {
        return this.networkExtract(LightningKey.EXTREME_HIGH_VOLTAGE, Long.MAX_VALUE, Actionable.SIMULATE);
    }

    public boolean toggleMode() {
        if (this.lockedMode != null) {
            return false;
        }
        this.selectedMode = this.selectedMode.next();
        this.saveChanges();
        this.markForClientUpdate();
        this.logic.onStateChanged();
        return true;
    }

    public boolean handleItemInsert(ItemStack heldItem) {
        if (heldItem.isEmpty()) {
            return false;
        }
        boolean moved = false;
        if (isDust(heldItem) || (isOverloadCrystal(heldItem) && this.hasCrystalUpgradeInstalled())) {
            for (int slot = 0; slot < INVENTORY_SIZE && !heldItem.isEmpty(); slot++) {
                if (isInputSlot(slot)) {
                    moved |= this.insertIntoSlot(slot, heldItem);
                }
            }
        } else if (isMatrix(heldItem)) {
            moved = this.insertIntoSlot(MATRIX_SLOT, heldItem);
        } else if (isUpgradeCard(heldItem)) {
            for (int slot = UPGRADE_SLOT; slot <= CRYSTAL_UPGRADE_SLOT && !heldItem.isEmpty(); slot++) {
                if (this.inventory.getStackInSlot(slot).isEmpty()) {
                    moved |= this.insertIntoSlot(slot, heldItem);
                }
            }
        }
        return moved;
    }

    private boolean insertIntoSlot(int slot, ItemStack heldItem) {
        ItemStack remainder = this.inventory.insertItem(slot, heldItem.copy(), false);
        int moved = heldItem.getCount() - remainder.getCount();
        if (moved <= 0) {
            return false;
        }
        heldItem.shrink(moved);
        return true;
    }

    private void onInventoryChanged() {
        if (this.level != null && !this.level.isClientSide()) {
            this.saveChanges();
            this.markForClientUpdate();
            if (this.logic != null) {
                this.logic.onStateChanged();
            }
        }
    }

    private void onEnergyChanged() {
        if (this.level != null && !this.level.isClientSide()) {
            this.saveChanges();
            this.markForClientUpdate();
            if (this.logic != null) {
                this.logic.onStateChanged();
            }
        }
    }

    private int getInputCount() {
        ItemStack stack = this.inventory.getStackInSlot(DUST_SLOT);
        if (isDust(stack)) {
            return stack.getCount();
        }
        if (isOverloadCrystal(stack) && this.hasCrystalUpgradeInstalled()) {
            return stack.getCount();
        }
        return 0;
    }

    private boolean hasMatrix() {
        return isMatrix(this.inventory.getStackInSlot(MATRIX_SLOT));
    }

    private boolean hasDirectUpgradeInstalled() {
        return isDirectEhvUpgrade(this.inventory.getStackInSlot(UPGRADE_SLOT))
                || isDirectEhvUpgrade(this.inventory.getStackInSlot(CRYSTAL_UPGRADE_SLOT));
    }

    private boolean hasCrystalUpgradeInstalled() {
        return isOverloadCrystalUpgrade(this.inventory.getStackInSlot(UPGRADE_SLOT))
                || isOverloadCrystalUpgrade(this.inventory.getStackInSlot(CRYSTAL_UPGRADE_SLOT));
    }

    private boolean hasLocalResourcesForMode(Mode mode, long batchSize) {
        if (batchSize <= 0L) {
            return false;
        }
        if (mode == Mode.HIGH_VOLTAGE) {
            long required = (long) mode.dustPerOperation() * batchSize;
            return this.getInputCount() >= required;
        }
        if (this.hasDirectUpgradeInstalled()) {
            long requiredDust = (long) DIRECT_EHV_DUST_PER_OPERATION * batchSize;
            return this.hasMatrix() && this.getInputCount() >= requiredDust;
        }
        return this.hasMatrix();
    }

    private ItemStack consumeInput(int amount) {
        if (amount <= 0 || this.getInputCount() < amount) {
            return ItemStack.EMPTY;
        }
        ItemStack extracted = this.inventory.extractItem(DUST_SLOT, amount, false);
        if (extracted.getCount() == amount) {
            return extracted;
        }
        if (!extracted.isEmpty()) {
            this.refundInput(extracted);
        }
        return ItemStack.EMPTY;
    }

    private void refundInput(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        ItemStack remainder = this.inventory.insertItem(DUST_SLOT, stack.copy(), false);
        int remaining = remainder.getCount();
        if (remaining > 0 && this.level != null && !this.level.isClientSide()) {
            int chunkSize = Math.max(1, stack.getMaxStackSize());
            while (remaining > 0) {
                int chunk = Math.min(chunkSize, remaining);
                Block.popResource(this.level, this.worldPosition, stack.copyWithCount(chunk));
                remaining -= chunk;
            }
        }
    }

    private long totalEnergyFor(Mode mode, long batchSize) {
        if (mode == null || batchSize <= 0L) {
            return 0L;
        }
        long energyPerOperation = mode.totalEnergyPerOperation();
        if (mode == Mode.EXTREME_HIGH_VOLTAGE && this.hasDirectUpgradeInstalled()) {
            energyPerOperation = DIRECT_EHV_ENERGY_PER_OPERATION;
        }
        return Math.multiplyExact(energyPerOperation, batchSize);
    }

    private long requiredEnergyForTick(Mode mode, int completedTicks, long consumedEnergy, long totalEnergy) {
        if (completedTicks >= PROCESS_TICKS) {
            return 0L;
        }
        int remainingTicks = Math.max(1, PROCESS_TICKS - completedTicks);
        long remainingEnergy = Math.max(0L, totalEnergy - consumedEnergy);
        if (remainingEnergy <= 0L) {
            return 0L;
        }
        return (remainingEnergy + remainingTicks - 1L) / remainingTicks;
    }

    private long getLockedTotalEnergy() {
        return this.totalEnergyFor(this.lockedMode, this.lockedBatchSize);
    }

    private long networkInsert(LightningKey key, long amount, Actionable actionable) {
        if (amount <= 0L) {
            return 0L;
        }
        IGrid grid = this.getMainNode().getGrid();
        if (grid == null) {
            return 0L;
        }
        return grid.getStorageService().getInventory().insert(key, amount, actionable, IActionSource.ofMachine(this));
    }

    private long networkExtract(LightningKey key, long amount, Actionable actionable) {
        if (amount <= 0L) {
            return 0L;
        }
        IGrid grid = this.getMainNode().getGrid();
        if (grid == null) {
            return 0L;
        }
        return grid.getStorageService().getInventory().extract(key, amount, actionable, IActionSource.ofMachine(this));
    }

    private boolean canCommitAgainstNetwork(Mode mode, long batchSize) {
        if (batchSize <= 0L) {
            return false;
        }
        if (mode == Mode.HIGH_VOLTAGE) {
            return this.networkInsert(mode.outputKey(), batchSize, Actionable.SIMULATE) >= batchSize;
        }
        if (this.hasDirectUpgradeInstalled()) {
            return this.networkInsert(Mode.EXTREME_HIGH_VOLTAGE.outputKey(), batchSize, Actionable.SIMULATE) >= batchSize;
        }
        long requiredHighVoltage = mode.highVoltagePerOperation() * batchSize;
        return this.networkExtract(LightningKey.HIGH_VOLTAGE, requiredHighVoltage, Actionable.SIMULATE) >= requiredHighVoltage
                && this.networkInsert(mode.outputKey(), batchSize, Actionable.SIMULATE) >= batchSize;
    }

    public TickRateModulation tickProcessor() {
        if (this.getLevel() == null || this.getLevel().isClientSide() || this.isRemoved()) {
            return TickRateModulation.SLEEP;
        }

        if (this.lockedMode == null) {
            Mode mode = this.selectedMode;
            long candidate = this.availableBatchFor(mode);
            long chosenBatch = 0L;
            for (long batch = candidate; batch >= 1L; batch--) {
                if (!this.hasLocalResourcesForMode(mode, batch)
                        || !this.canCommitAgainstNetwork(mode, batch)) {
                    continue;
                }
                long total = this.totalEnergyFor(mode, batch);
                if (this.energyStorage.getStoredEnergyLong() >= total) {
                    chosenBatch = batch;
                    break;
                }
            }
            if (chosenBatch <= 0L) {
                this.setWorking(false);
                return candidate <= 0L ? TickRateModulation.SLEEP : TickRateModulation.SLOWER;
            }
            this.lockedMode = this.selectedMode;
            this.lockedBatchSize = chosenBatch;
            this.consumedEnergy = 0L;
            this.processingTicksSpent = 0;
            this.working = true;
            this.saveChanges();
            this.markForClientUpdate();
            this.logic.onStateChanged();
        } else if (!this.hasLocalResourcesForMode(this.lockedMode, this.lockedBatchSize)
                || !this.canCommitAgainstNetwork(this.lockedMode, this.lockedBatchSize)) {
            this.abortLockedBatch();
            return TickRateModulation.SLOWER;
        }

        if (this.processingTicksSpent >= PROCESS_TICKS) {
            return this.commitLockedMode() ? TickRateModulation.URGENT : TickRateModulation.SLOWER;
        }

        long total = this.getLockedTotalEnergy();
        long required = this.requiredEnergyForTick(this.lockedMode, this.processingTicksSpent, this.consumedEnergy, total);
        if (required <= 0L || this.energyStorage.getStoredEnergyLong() < required) {
            this.abortLockedBatch();
            return TickRateModulation.SLOWER;
        }
        long extracted = this.energyStorage.extractInternal(required, false, false);
        if (extracted < required) {
            if (extracted > 0L) {
                this.consumedEnergy += extracted;
            }
            this.abortLockedBatch();
            return TickRateModulation.SLOWER;
        }
        this.consumedEnergy += extracted;
        this.processingTicksSpent++;
        this.working = true;

        if (this.processingTicksSpent >= PROCESS_TICKS) {
            if (this.commitLockedMode()) {
                return TickRateModulation.URGENT;
            }
            this.setWorking(false);
            return TickRateModulation.SLOWER;
        }
        this.saveChanges();
        this.markForClientUpdate();
        return TickRateModulation.URGENT;
    }

    private long availableBatchFor(Mode mode) {
        long batch = BATCH_SIZE;
        if (mode == Mode.HIGH_VOLTAGE) {
            batch = Math.min(batch, (long) this.getInputCount() / Math.max(1, mode.dustPerOperation()));
            long outputCapacity = this.networkInsert(mode.outputKey(), BATCH_SIZE, Actionable.SIMULATE);
            return Math.max(0L, Math.min(batch, outputCapacity));
        }
        if (!this.hasMatrix()) {
            return 0L;
        }
        if (this.hasDirectUpgradeInstalled()) {
            batch = Math.min(batch,
                    (long) this.getInputCount() / Math.max(1, DIRECT_EHV_DUST_PER_OPERATION));
            long outputCapacity = this.networkInsert(Mode.EXTREME_HIGH_VOLTAGE.outputKey(), BATCH_SIZE, Actionable.SIMULATE);
            return Math.max(0L, Math.min(batch, outputCapacity));
        }
        long inputPerBatch = Math.max(1L, mode.highVoltagePerOperation());
        long inputAvailable = this.networkExtract(LightningKey.HIGH_VOLTAGE,
                inputPerBatch * BATCH_SIZE, Actionable.SIMULATE) / inputPerBatch;
        long outputCapacity = this.networkInsert(Mode.EXTREME_HIGH_VOLTAGE.outputKey(), BATCH_SIZE, Actionable.SIMULATE);
        return Math.max(0L, Math.min(Math.min(batch, inputAvailable), outputCapacity));
    }

    private boolean commitLockedMode() {
        if (this.lockedMode == null || this.lockedBatchSize <= 0L) {
            this.abortLockedBatch();
            return false;
        }
        Mode mode = this.lockedMode;
        long batch = this.lockedBatchSize;
        if (!this.hasLocalResourcesForMode(mode, batch) || !this.canCommitAgainstNetwork(mode, batch)) {
            this.abortLockedBatch();
            return false;
        }
        if (mode == Mode.HIGH_VOLTAGE) {
            int requiredDust = Math.toIntExact((long) mode.dustPerOperation() * batch);
            ItemStack consumedInput = this.consumeInput(requiredDust);
            if (consumedInput.isEmpty()) {
                this.abortLockedBatch();
                return false;
            }
            long inserted = this.networkInsert(LightningKey.HIGH_VOLTAGE, batch, Actionable.MODULATE);
            if (inserted < batch) {
                if (inserted > 0L) {
                    this.networkExtract(LightningKey.HIGH_VOLTAGE, inserted, Actionable.MODULATE);
                }
                this.refundInput(consumedInput);
                this.refundEnergy();
                this.clearLock();
                return false;
            }
            this.finishLock();
            return true;
        }

        if (this.hasDirectUpgradeInstalled()) {
            int requiredDust = Math.toIntExact((long) DIRECT_EHV_DUST_PER_OPERATION * batch);
            if (this.getInputCount() < requiredDust) {
                this.abortLockedBatch();
                return false;
            }
            ItemStack consumedInput = this.consumeInput(requiredDust);
            if (consumedInput.isEmpty()) {
                this.abortLockedBatch();
                return false;
            }
            long inserted = this.networkInsert(LightningKey.EXTREME_HIGH_VOLTAGE, batch, Actionable.MODULATE);
            if (inserted < batch) {
                if (inserted > 0L) {
                    this.networkExtract(LightningKey.EXTREME_HIGH_VOLTAGE, inserted, Actionable.MODULATE);
                }
                this.refundInput(consumedInput);
                this.refundEnergy();
                this.clearLock();
                return false;
            }
            this.finishLock();
            return true;
        }

        long requiredHighVoltage = mode.highVoltagePerOperation() * batch;
        long extracted = this.networkExtract(LightningKey.HIGH_VOLTAGE, requiredHighVoltage, Actionable.MODULATE);
        if (extracted < requiredHighVoltage) {
            if (extracted > 0L) {
                this.networkInsert(LightningKey.HIGH_VOLTAGE, extracted, Actionable.MODULATE);
            }
            this.abortLockedBatch();
            return false;
        }
        long inserted = this.networkInsert(LightningKey.EXTREME_HIGH_VOLTAGE, batch, Actionable.MODULATE);
        if (inserted < batch) {
            if (inserted > 0L) {
                this.networkExtract(LightningKey.EXTREME_HIGH_VOLTAGE, inserted, Actionable.MODULATE);
            }
            this.networkInsert(LightningKey.HIGH_VOLTAGE, extracted, Actionable.MODULATE);
            this.refundEnergy();
            this.clearLock();
            return false;
        }
        this.finishLock();
        return true;
    }

    private void refundEnergy() {
        if (this.consumedEnergy > 0L) {
            this.energyStorage.receiveInternal(this.consumedEnergy, false);
        }
    }

    private void abortLockedBatch() {
        this.refundEnergy();
        this.clearLock();
    }

    private void clearLock() {
        this.lockedMode = null;
        this.lockedBatchSize = 0L;
        this.consumedEnergy = 0L;
        this.processingTicksSpent = 0;
        this.working = false;
        this.saveChanges();
        this.markForClientUpdate();
        this.logic.onStateChanged();
    }

    private void finishLock() {
        this.clearLock();
    }

    private void setWorking(boolean working) {
        if (this.working != working) {
            this.working = working;
            this.markForClientUpdate();
        }
    }

    @Override
    public void saveAdditional(CompoundTag data, HolderLookup.Provider registries) {
        super.saveAdditional(data, registries);
        this.inventory.saveToTag(data, "Inventory", registries);
        data.putLong("Energy", this.energyStorage.getStoredEnergyLong());
        data.putLong("ConsumedEnergy", this.consumedEnergy);
        data.putInt("ProcessingTicks", this.processingTicksSpent);
        data.putString("SelectedMode", this.selectedMode.id());
        if (this.lockedMode != null) {
            data.putString("LockedMode", this.lockedMode.id());
            data.putLong("LockedBatchSize", this.lockedBatchSize);
        } else {
            data.remove("LockedMode");
            data.remove("LockedBatchSize");
        }
        this.frequencyBinding.save(data);
    }

    @Override
    public void loadTag(CompoundTag data, HolderLookup.Provider registries) {
        super.loadTag(data, registries);
        this.inventory.loadFromTag(data, "Inventory", registries);
        this.energyStorage.setEnergy(data.getLong("Energy"));
        this.selectedMode = Mode.fromName(data.getString("SelectedMode"));
        this.lockedMode = data.contains("LockedMode") ? Mode.fromNameOrNull(data.getString("LockedMode")) : null;
        this.lockedBatchSize = Math.max(0L, data.getLong("LockedBatchSize"));
        this.consumedEnergy = Math.max(0L, data.getLong("ConsumedEnergy"));
        this.processingTicksSpent = Math.max(0, data.getInt("ProcessingTicks"));
        this.frequencyBinding.load(data);
        if (this.lockedMode != null && this.lockedBatchSize <= 0L) {
            this.lockedMode = null;
        }
        if (this.lockedMode == null) {
            this.lockedBatchSize = 0L;
            this.consumedEnergy = 0L;
            this.processingTicksSpent = 0;
        } else {
            this.consumedEnergy = Math.min(this.consumedEnergy, this.totalEnergyFor(this.lockedMode, this.lockedBatchSize));
            this.processingTicksSpent = Math.min(this.processingTicksSpent, PROCESS_TICKS);
        }
        this.working = this.lockedMode != null;
    }

    @Override
    protected Item getItemFromBlockEntity() {
        return ModItems.COMPACT_TESLA_COIL.get();
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        for (int slot = 0; slot < this.inventory.getSlots(); slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                int chunkSize = Math.max(1, stack.getMaxStackSize());
                int remaining = stack.getCount();
                while (remaining > 0) {
                    int chunk = Math.min(chunkSize, remaining);
                    drops.add(stack.copyWithCount(chunk));
                    remaining -= chunk;
                }
            }
        }
    }

    public void openMenu(net.minecraft.world.entity.player.Player player, MenuHostLocator locator) {
        MenuOpener.open(CompactTeslaCoilMenu.TYPE, player, locator);
    }

    @Override
    public IGridNode getActionableNode() {
        return this.getMainNode().getNode();
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.allOf(Direction.class);
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }
}
