package com.moakiee.ae2lt.compact;

import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import com.moakiee.ae2lt.menu.LargeStackAppEngSlot;
import com.moakiee.ae2lt.menu.FrequencyBindingMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;

/**
 * Server/client menu for the compact Tesla coil. The menu uses AE2LT's
 * big-stack slot implementation so 64+ stacks survive inventory clicks, while
 * the AE2LT click mixin keeps the backing inventory authoritative.
 */
public final class CompactTeslaCoilMenu extends AEBaseMenu implements FrequencyBindingMenu {
    public static final MenuType<CompactTeslaCoilMenu> TYPE =
            IMenuTypeExtension.create((id, inventory, data) -> new CompactTeslaCoilMenu(id, inventory, data));

    @GuiSync(value = 50)
    public long storedEnergy;
    @GuiSync(value = 51)
    public long consumedEnergy;
    @GuiSync(value = 52)
    public long totalEnergy;
    @GuiSync(value = 53)
    public boolean working;
    @GuiSync(value = 54)
    public int modeOrdinal;
    @GuiSync(value = 55)
    public boolean locked;
    @GuiSync(value = 56)
    public boolean matrixInstalled;
    @GuiSync(value = 57)
    public boolean upgradeInstalled;
    @GuiSync(value = 58)
    public int processingTicks;
    @GuiSync(value = 59)
    public long batchSize;
    @GuiSync(value = 60)
    public long highVoltageAvailable;
    @GuiSync(value = 61)
    public long extremeHighVoltageAvailable;
    @GuiSync(value = 62)
    public boolean crystalUpgradeInstalled;

    private final CompactTeslaCoilBlockEntity host;
    private final List<Slot> machineSlots = new ArrayList<>();

    public CompactTeslaCoilMenu(int id, Inventory playerInventory, CompactTeslaCoilBlockEntity host) {
        super(TYPE, id, playerInventory, host);
        this.host = host;

        this.addMachineSlot(host, CompactTeslaCoilBlockEntity.MATRIX_SLOT, 26, 31);
        this.addMachineSlot(host, CompactTeslaCoilBlockEntity.DUST_SLOT, 80, 31);
        this.addMachineSlot(host, CompactTeslaCoilBlockEntity.UPGRADE_SLOT, 158, 4);
        this.addMachineSlot(host, CompactTeslaCoilBlockEntity.CRYSTAL_UPGRADE_SLOT, 140, 4);

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new Slot(playerInventory, column + row * 9 + 9,
                        8 + column * 18, 84 + row * 18), SlotSemantics.PLAYER_INVENTORY);
            }
        }
        for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(playerInventory, column, 8 + column * 18, 142),
                    SlotSemantics.PLAYER_HOTBAR);
        }

        this.registerClientAction("cycleMode", this::cycleMode);
    }

    public CompactTeslaCoilMenu(int id, Inventory playerInventory, RegistryFriendlyByteBuf data) {
        this(id, playerInventory, resolveHost(playerInventory, data));
    }

    private static CompactTeslaCoilBlockEntity resolveHost(Inventory inventory, RegistryFriendlyByteBuf data) {
        BlockPos pos = data.readBlockPos();
        if (inventory.player.level().getBlockEntity(pos) instanceof CompactTeslaCoilBlockEntity coil) {
            return coil;
        }
        throw new IllegalStateException("Compact Tesla Coil block entity missing at " + pos);
    }

    public static void writeExtraData(RegistryFriendlyByteBuf data, BlockPos pos) {
        data.writeBlockPos(pos);
    }

    private void addMachineSlot(CompactTeslaCoilBlockEntity host, int inventorySlot, int x, int y) {
        Slot slot = this.addSlot(new LargeStackAppEngSlot(host.getInternalInventory(), inventorySlot),
                SlotSemantics.STORAGE);
        this.machineSlots.add(slot);
    }

    @Override
    public void broadcastChanges() {
        if (this.isServerSide()) {
            this.storedEnergy = this.host.getEnergyStorage().getStoredEnergyLong();
            this.consumedEnergy = this.host.getConsumedEnergy();
            this.totalEnergy = this.host.getCurrentTotalEnergy();
            this.working = this.host.isWorking();
            this.modeOrdinal = this.host.getSelectedMode().ordinal();
            this.locked = this.host.hasLockedMode();
            this.matrixInstalled = this.host.isMatrixInstalled();
            this.upgradeInstalled = this.host.isDirectUpgradeInstalled();
            this.crystalUpgradeInstalled = this.host.isCrystalUpgradeInstalled();
            this.processingTicks = this.host.getProcessingTicksSpent();
            this.batchSize = this.host.getLockedBatchSize();
            this.highVoltageAvailable = this.host.getAvailableHighVoltage();
            this.extremeHighVoltageAvailable = this.host.getAvailableExtremeHighVoltage();
        }
        super.broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (this.isClientSide() || index < 0 || index >= this.slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot source = this.getSlot(index);
        if (!source.hasItem() || !source.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        if (source instanceof LargeStackAppEngSlot) {
            LargeStackAppEngSlot.handleMenuInteraction(this, index, 0, ClickType.QUICK_MOVE, player);
            return ItemStack.EMPTY;
        }
        if (!this.isPlayerSideSlot(source)) {
            return ItemStack.EMPTY;
        }
        ItemStack original = source.getItem();
        ItemStack remainder = moveIntoSlots(original.copy(), this.machineSlots);
        int moved = original.getCount() - remainder.getCount();
        if (moved <= 0) {
            return ItemStack.EMPTY;
        }
        source.remove(moved);
        source.setChanged();
        return original.copyWithCount(moved);
    }

    private static ItemStack moveIntoSlots(ItemStack stack, List<Slot> destinations) {
        ItemStack remainder = stack;
        for (Slot destination : destinations) {
            if (destination.hasItem() && (remainder = destination.safeInsert(remainder)).isEmpty()) {
                return ItemStack.EMPTY;
            }
        }
        for (Slot destination : destinations) {
            if (!destination.hasItem() && (remainder = destination.safeInsert(remainder)).isEmpty()) {
                return ItemStack.EMPTY;
            }
        }
        return remainder;
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.host.isRemoved() || this.host.getLevel() == null) {
            return false;
        }
        return this.host.getLevel().getBlockEntity(this.host.getBlockPos()) == this.host
                && player.level() == this.host.getLevel()
                && player.distanceToSqr(this.host.getBlockPos().getX() + 0.5,
                this.host.getBlockPos().getY() + 0.5, this.host.getBlockPos().getZ() + 0.5) <= 64.0;
    }

    public CompactTeslaCoilBlockEntity getHost() {
        return this.host;
    }

    public CompactTeslaCoilBlockEntity.Mode getMode() {
        CompactTeslaCoilBlockEntity.Mode[] modes = CompactTeslaCoilBlockEntity.Mode.values();
        return modes[Math.floorMod(this.modeOrdinal, modes.length)];
    }

    public long getEnergyCapacity() {
        return CompactTeslaCoilBlockEntity.ENERGY_CAPACITY;
    }

    public double getProgress() {
        if (this.totalEnergy > 0L) {
            return Math.min(1.0, (double) this.consumedEnergy / (double) this.totalEnergy);
        }
        if (this.locked) {
            return Math.min(1.0, (double) this.processingTicks / (double) CompactTeslaCoilBlockEntity.PROCESS_TICKS);
        }
        return 0.0;
    }

    public Component getModeMessage() {
        return Component.translatable(this.getMode().translationKey());
    }

    public Component getStatusMessage() {
        return Component.translatable(this.locked ? "gui.ae2lt_compact.status.running"
                : "gui.ae2lt_compact.status.idle");
    }

    public void clientCycleMode() {
        this.sendClientAction("cycleMode");
    }

    private void cycleMode() {
        if (!this.isServerSide()) {
            return;
        }
        this.host.toggleMode();
        this.broadcastChanges();
    }
}
