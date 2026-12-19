package com.moakiee.ae2lt.compact;

import appeng.api.networking.IGridNode;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;

public final class CompactTeslaCoilLogic implements IGridTickable {
    private final CompactTeslaCoilBlockEntity host;

    public CompactTeslaCoilLogic(CompactTeslaCoilBlockEntity host) {
        this.host = host;
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(1, 20, false);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (this.host.isRemoved() || this.host.getLevel() == null || this.host.isClientSide()) {
            return TickRateModulation.SLEEP;
        }
        return this.host.tickProcessor();
    }

    public void onStateChanged() {
        this.host.getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }
}
