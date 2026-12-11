package com.almostreliable.merequester.requester.status;

import appeng.api.networking.ticking.TickRateModulation;
import com.almostreliable.merequester.requester.RequesterBlockEntity;

import javax.annotation.Nullable;

public abstract class BlockingState implements StatusState {

    private static final int MIN_RETRY_DELAY = 20;
    private static final int MAX_RETRY_DELAY = 600;

    private int retryDelay = MIN_RETRY_DELAY;
    private long retryTick = -1;
    @Nullable private PlanState retryPlan;

    @Override
    public StatusState handle(RequesterBlockEntity host, int slot) {
        var level = host.getLevel();
        if (level == null) return this;

        if (retryPlan != null) {
            if (retryPlan.isNotDone()) return this;
            var result = retryPlan.handle(host, slot);
            retryPlan = null;
            if (result instanceof BlockingState blocking) {
                retryDelay = Math.min(retryDelay * 2, MAX_RETRY_DELAY);
                retryTick = level.getGameTime() + retryDelay + level.getRandom().nextInt(retryDelay / 4 + 1);
                blocking.copyRetryTimingFrom(this);
                return result;
            }
            retryDelay = MIN_RETRY_DELAY;
            retryTick = -1;
            return result;
        }

        if (IDLE.handle(host, slot) != REQUEST) return IDLE;

        var gameTime = level.getGameTime();
        if (retryTick < 0) {
            retryTick = gameTime + retryDelay + level.getRandom().nextInt(retryDelay / 4 + 1);
        }
        if (gameTime < retryTick || !canRetry(host)) return this;

        var result = REQUEST.handle(host, slot);
        if (result instanceof PlanState plan) {
            retryPlan = plan;
            return this;
        }
        return result;
    }

    @Override
    public RequestStatus type() {
        return RequestStatus.IDLE;
    }

    @Override
    public TickRateModulation getTickRateModulation() {
        return TickRateModulation.IDLE;
    }

    boolean canRetry(RequesterBlockEntity host) {
        return true;
    }

    /**
     * Transfers the current retry timing to a freshly created blocking state so the
     * backoff is not restarted from {@link #MIN_RETRY_DELAY} on every transition.
     */
    void copyRetryTimingFrom(BlockingState source) {
        this.retryDelay = source.retryDelay;
        this.retryTick = source.retryTick;
    }
}
