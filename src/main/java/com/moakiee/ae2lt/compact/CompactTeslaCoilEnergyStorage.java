package com.moakiee.ae2lt.compact;

import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Long-backed energy buffer for the compact coil. The public capability
 * remains an integer-based NeoForge energy storage.
 */
public final class CompactTeslaCoilEnergyStorage implements IEnergyStorage {
    public static final long CAPACITY = 64_000_000L;

    private final long capacity;
    private final Runnable onChange;
    private long energy;

    public CompactTeslaCoilEnergyStorage(long capacity, Runnable onChange) {
        this.capacity = Math.max(1L, capacity);
        this.onChange = onChange;
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        if (maxReceive <= 0) {
            return 0;
        }
        long accepted = Math.min((long) maxReceive, this.capacity - this.energy);
        if (accepted <= 0L) {
            return 0;
        }
        if (!simulate) {
            this.energy += accepted;
            this.onChange.run();
        }
        return (int) accepted;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return (int) this.extractInternal(maxExtract, simulate, true);
    }

    public long receiveInternal(long maxReceive, boolean simulate) {
        if (maxReceive <= 0L) {
            return 0L;
        }
        long accepted = Math.min(maxReceive, this.capacity - this.energy);
        if (accepted <= 0L) {
            return 0L;
        }
        if (!simulate) {
            this.energy += accepted;
            this.onChange.run();
        }
        return accepted;
    }

    public long extractInternal(long maxExtract, boolean simulate) {
        return this.extractInternal(maxExtract, simulate, true);
    }

    public long extractInternal(long maxExtract, boolean simulate, boolean notify) {
        if (maxExtract <= 0L) {
            return 0L;
        }
        long extracted = Math.min(maxExtract, this.energy);
        if (extracted <= 0L) {
            return 0L;
        }
        if (!simulate) {
            this.energy -= extracted;
            if (notify) {
                this.onChange.run();
            }
        }
        return extracted;
    }

    @Override
    public int getEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, this.energy);
    }

    @Override
    public int getMaxEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, this.capacity);
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return true;
    }

    public long getStoredEnergyLong() {
        return this.energy;
    }

    public long getCapacityLong() {
        return this.capacity;
    }

    public void setEnergy(long energy) {
        this.energy = Math.max(0L, Math.min(this.capacity, energy));
    }
}
