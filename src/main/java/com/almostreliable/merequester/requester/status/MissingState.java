package com.almostreliable.merequester.requester.status;

import appeng.api.networking.ticking.TickRateModulation;
import com.almostreliable.merequester.platform.Platform;
import com.almostreliable.merequester.requester.RequesterBlockEntity;

import javax.annotation.Nullable;

public class MissingState implements StatusState {

    @Nullable private PlanState simulatedPlanState;
    private int retryTicks;

    MissingState() {}

    @Override
    public StatusState handle(RequesterBlockEntity host, int slot) {
        if (simulatedPlanState != null) {
            var planSim = simulatedPlanState.handle(host, slot);
            simulatedPlanState = null;
            retryTicks = 0;
            return planSim;
        }

        if (++this.retryTicks < Platform.getMissingRetryTicks()) return this;
        this.retryTicks = 0;

        var idleSim = IDLE.handle(host, slot);
        if (idleSim == IDLE || idleSim == EXPORT) {
            // idle simulation returning idle means a request is no
            // longer required because we have enough items
            // idle state returning export should not be possible,
            // but just in case, we will return to idle to handle it
            return IDLE;
        }

        // idle sim returned that we can request
        var requestSim = REQUEST.handle(host, slot);
        if (requestSim == IDLE) {
            return IDLE;
        }

        // request sim returned that we can start planning
        simulatedPlanState = (PlanState) requestSim;
        return this;
    }

    @Override
    public RequestStatus type() {
        return RequestStatus.MISSING;
    }

    @Override
    public TickRateModulation getTickRateModulation() {
        return TickRateModulation.SLOWER;
    }
}
