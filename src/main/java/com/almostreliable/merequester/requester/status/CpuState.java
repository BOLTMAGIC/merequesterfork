package com.almostreliable.merequester.requester.status;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.security.IActionSource;
import com.almostreliable.merequester.requester.RequesterBlockEntity;

public class CpuState extends BlockingState {

    CpuState() {}

    @Override
    public RequestStatus type() {
        return RequestStatus.CPU;
    }

    @Override
    boolean canRetry(RequesterBlockEntity host) {
        var source = host.getActionSource();
        for (var cpu : host.getMainNodeGrid().getCraftingService().getCpus()) {
            if (!cpu.isBusy() && cpu.getAvailableStorage() > 0 && isSuitable(cpu, source)) return true;
        }
        return false;
    }

    static boolean isSuitable(ICraftingCPU cpu, IActionSource source) {
        return switch (cpu.getSelectionMode()) {
            case ANY -> true;
            case PLAYER_ONLY -> source.player().isPresent();
            case MACHINE_ONLY -> source.player().isEmpty();
        };
    }
}
