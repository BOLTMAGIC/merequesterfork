package com.almostreliable.merequester.requester.status;

import appeng.api.networking.ticking.TickRateModulation;
import com.almostreliable.merequester.requester.RequesterBlockEntity;

/**
 * Waits for a while before returning to {@link IdleState}, used after a failed
 * craft submission so the requester does not immediately resend the same job.
 */
public final class RetryState implements StatusState {

    private final int delay;
    private int elapsed;

    RetryState(int delay) {
        this.delay = delay;
    }

    @Override
    public StatusState handle(RequesterBlockEntity host, int slot) {
        if (++elapsed >= delay) return IDLE;
        return this;
    }

    @Override
    public RequestStatus type() {
        return RequestStatus.IDLE;
    }

    @Override
    public TickRateModulation getTickRateModulation() {
        return TickRateModulation.SLOWER;
    }
}
