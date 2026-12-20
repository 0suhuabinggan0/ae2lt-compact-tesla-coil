package com.moakiee.ae2lt.compact;

import appeng.api.inventories.InternalInventory;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/**
 * Small, standalone big-stack inventory. Vanilla ItemStack serialization only
 * stores counts up to 99, so the real count is saved separately as CountInt
 * and the item payload is saved as a single item.
 */
public class LargeStackInventory implements IItemHandlerModifiable, InternalInventory {
    private static final String TAG_ITEMS = "Items";
    private static final String TAG_SIZE = "Size";
    private static final String TAG_SLOT = "Slot";
    private static final String TAG_COUNT_INT = "CountInt";
    private static final String TAG_STACK = "Stack";

    private final NonNullList<ItemStack> stacks;
    private final Runnable changeListener;
    private final IntUnaryOperator slotLimits;
    private final BiPredicate<Integer, ItemStack> validator;
    private boolean loading;

    public LargeStackInventory(int size, Runnable changeListener,
            IntUnaryOperator slotLimits, BiPredicate<Integer, ItemStack> validator) {
        if (size <= 0) {
            throw new IllegalArgumentException("size must be positive");
        }
        this.stacks = NonNullList.withSize(size, ItemStack.EMPTY);
        this.changeListener = changeListener;
        this.slotLimits = slotLimits;
        this.validator = validator;
    }

    @Override
    public int getSlots() {
        return this.stacks.size();
    }

    @Override
    public int size() {
        return this.stacks.size();
    }

    @Override
    public void setItemDirect(int slot, ItemStack stack) {
        this.setStackInSlot(slot, stack);
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        this.validateSlot(slot);
        return this.stacks.get(slot).copy();
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        this.validateSlot(slot);
        Objects.requireNonNull(stack, "stack");
        if (stack.isEmpty() || !this.isItemValid(slot, stack)) {
            return stack;
        }
        ItemStack existing = this.stacks.get(slot);
        if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) {
            return stack;
        }
        int free = this.getSlotLimit(slot) - existing.getCount();
        if (free <= 0) {
            return stack;
        }
        int toInsert = Math.min(stack.getCount(), free);
        if (toInsert <= 0) {
            return stack;
        }
        if (!simulate) {
            if (existing.isEmpty()) {
                this.stacks.set(slot, stack.copyWithCount(toInsert));
            } else {
                ItemStack updated = existing.copy();
                updated.grow(toInsert);
                this.stacks.set(slot, updated);
            }
            this.onContentsChanged(slot);
        }
        return toInsert == stack.getCount()
                ? ItemStack.EMPTY
                : stack.copyWithCount(stack.getCount() - toInsert);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        this.validateSlot(slot);
        if (amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack existing = this.stacks.get(slot);
        if (existing.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int toExtract = Math.min(amount, existing.getCount());
        if (toExtract <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack extracted = existing.copyWithCount(toExtract);
        if (!simulate) {
            if (toExtract == existing.getCount()) {
                this.stacks.set(slot, ItemStack.EMPTY);
            } else {
                this.stacks.set(slot, existing.copyWithCount(existing.getCount() - toExtract));
            }
            this.onContentsChanged(slot);
        }
        return extracted;
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        this.validateSlot(slot);
        Objects.requireNonNull(stack, "stack");
        ItemStack value = stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        if (!value.isEmpty()) {
            if (!this.isItemValid(slot, value)) {
                throw new IllegalArgumentException("Stack is not valid for slot " + slot);
            }
            int limit = this.getSlotLimit(slot);
            if (value.getCount() > limit) {
                value = value.copyWithCount(limit);
            }
        }
        this.stacks.set(slot, value);
        this.onContentsChanged(slot);
    }

    @Override
    public int getSlotLimit(int slot) {
        this.validateSlot(slot);
        return this.slotLimits.applyAsInt(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        this.validateSlot(slot);
        return !stack.isEmpty() && this.validator.test(slot, stack);
    }

    public void saveToTag(CompoundTag parent, String key, HolderLookup.Provider registries) {
        ListTag items = new ListTag();
        for (int slot = 0; slot < this.stacks.size(); slot++) {
            ItemStack stack = this.stacks.get(slot);
            if (stack.isEmpty()) {
                continue;
            }
            CompoundTag itemTag = new CompoundTag();
            itemTag.putInt(TAG_SLOT, slot);
            itemTag.putInt(TAG_COUNT_INT, stack.getCount());
            Tag stackTag = stack.copyWithCount(1).save(registries, new CompoundTag());
            itemTag.put(TAG_STACK, stackTag);
            items.add(itemTag);
        }
        CompoundTag inventory = new CompoundTag();
        inventory.put(TAG_ITEMS, items);
        inventory.putInt(TAG_SIZE, this.stacks.size());
        parent.put(key, inventory);
    }

    public void loadFromTag(CompoundTag parent, String key, HolderLookup.Provider registries) {
        this.loading = true;
        try {
            for (int slot = 0; slot < this.stacks.size(); slot++) {
                this.stacks.set(slot, ItemStack.EMPTY);
            }
            if (!parent.contains(key, Tag.TAG_COMPOUND)) {
                return;
            }
            CompoundTag inventory = parent.getCompound(key);
            int savedSize = inventory.contains(TAG_SIZE, Tag.TAG_INT)
                    ? inventory.getInt(TAG_SIZE)
                    : this.stacks.size();
            int legacySize = savedSize != this.stacks.size() ? savedSize : 0;
            if (!inventory.contains(TAG_ITEMS, Tag.TAG_LIST)) {
                return;
            }
            ListTag items = inventory.getList(TAG_ITEMS, Tag.TAG_COMPOUND);
            boolean bigStackFormat = false;
            for (int i = 0; i < items.size(); i++) {
                if (items.getCompound(i).contains(TAG_COUNT_INT, Tag.TAG_INT)
                        || items.getCompound(i).contains(TAG_STACK, Tag.TAG_COMPOUND)) {
                    bigStackFormat = true;
                    break;
                }
            }
            for (int i = 0; i < items.size(); i++) {
                CompoundTag itemTag = items.getCompound(i);
                int savedSlot = itemTag.getInt(TAG_SLOT);
                ItemStack stack;
                if (bigStackFormat) {
                    ItemStack payload = ItemStack.parseOptional(registries, itemTag.getCompound(TAG_STACK));
                    if (payload.isEmpty()) {
                        continue;
                    }
                    int count = itemTag.getInt(TAG_COUNT_INT);
                    if (count <= 0) {
                        continue;
                    }
                    stack = payload.copyWithCount(count);
                } else {
                    stack = ItemStack.parseOptional(registries, itemTag);
                    if (stack.isEmpty()) {
                        continue;
                    }
                }
                this.loadStack(savedSlot, stack, legacySize);
            }
        } finally {
            this.loading = false;
        }
    }

    private void loadStack(int savedSlot, ItemStack stack, int legacySize) {
        // The 3-slot layout (1.4.x) is 0 dust, 1 matrix, 2 upgrade; it maps
        // directly to the 4-slot layout's first three slots so old upgrade
        // cards survive the upgrade.
        if (legacySize == 0 || legacySize == 3) {
            if (savedSlot < 0 || savedSlot >= this.stacks.size() || !this.isItemValid(savedSlot, stack)) {
                return;
            }
            this.insertDuringLoad(savedSlot, stack);
            return;
        }

        // Older versions used 4 or 18 slots: 0/1 dust, 2 matrix, 3 upgrade,
        // and 4..17 extra dust. Fold dust into a single unlimited slot.
        if (savedSlot == 2) {
            this.insertDuringLoad(1, stack);
        } else if (savedSlot == 3) {
            this.insertDuringLoad(2, stack);
        } else if (savedSlot == 0 || savedSlot == 1 || (savedSlot >= 4 && savedSlot <= 17)) {
            this.insertDuringLoad(0, stack);
        }
    }

    private void insertDuringLoad(int slot, ItemStack stack) {
        if (stack.isEmpty() || !this.isItemValid(slot, stack)) {
            return;
        }
        ItemStack existing = this.stacks.get(slot);
        if (existing.isEmpty()) {
            // Preserve legacy over-cap stacks on load so upgrading a world does
            // not delete items already stored before the slot limit existed.
            // New insertions are still capped by insertItem/getSlotLimit.
            this.stacks.set(slot, stack.copy());
        } else if (ItemStack.isSameItemSameComponents(existing, stack)) {
            long total = (long) existing.getCount() + stack.getCount();
            existing.setCount((int) Math.min(Integer.MAX_VALUE, total));
        }
    }

    private void onContentsChanged(int slot) {
        if (!this.loading && this.changeListener != null) {
            this.changeListener.run();
        }
    }

    private void validateSlot(int slot) {
        if (slot < 0 || slot >= this.stacks.size()) {
            throw new IllegalArgumentException("Slot " + slot + " not in valid range [0," + this.stacks.size() + ")");
        }
    }
}
