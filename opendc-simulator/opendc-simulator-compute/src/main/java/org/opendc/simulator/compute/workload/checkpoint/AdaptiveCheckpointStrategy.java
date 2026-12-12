
package org.opendc.simulator.compute.workload.checkpoint;

import org.opendc.simulator.compute.service.HostFailureTracker;

public class AdaptiveCheckpointStrategy implements CheckpointStrategy {

    public enum AdaptiveModel {
        YOUNG,
        DALY
    }

    private final AdaptiveModel model;
    private final long checkpointDuration;

    private final long windowSize;
    private final long priorMtbf;
    private final long minInterval;
    private final long maxInterval;

    private boolean firstCheckpoint = true;

    private final HostFailureTracker failureTracker;

    public AdaptiveCheckpointStrategy(
        AdaptiveModel model,
        long checkpointDuration,
        long windowSize,
        long priorMtbf,
        long minInterval,
        long maxInterval,
        HostFailureTracker failureTracker
    ) {
        this.model = model;
        this.checkpointDuration = checkpointDuration;
        this.windowSize = windowSize;
        this.priorMtbf = priorMtbf;
        this.minInterval = minInterval;
        this.maxInterval = maxInterval;
        this.failureTracker = failureTracker;
    }

    @Override
    public long checkpointDuration() {
        return checkpointDuration;
    }

    @Override
    public long nextCheckpoint(long now) {
        long interval = checkpointInterval(now);

        if (firstCheckpoint) {
            firstCheckpoint = false;
            return now + interval;
        }

        return now + interval + checkpointDuration;
    }

    @Override
    public CheckpointStrategy copy() {
        return new AdaptiveCheckpointStrategy(
            model,
            checkpointDuration,
            windowSize,
            priorMtbf,
            minInterval,
            maxInterval,
            failureTracker
        );
    }

    private long checkpointInterval(long now) {
        return switch (model) {
            case AdaptiveModel.YOUNG -> (long)young(now);
            case AdaptiveModel.DALY -> (long)daly(now);
        };
    }

    private double young(long now) {
        double mtbf = estimatedMtbf(now);
        double delta = checkpointDuration;
        double interval = Math.sqrt(2.0 * mtbf * delta);
        return Math.min(maxInterval, Math.max(minInterval, interval));
    }

    private double daly(long now) {
        double mtbf = estimatedMtbf(now);
        double delta = checkpointDuration;

        double interval;
        if (delta < 2.0 * mtbf) {
            double ratio = delta / (2.0 * mtbf);
            interval = Math.sqrt(2.0 * mtbf * delta) * (1 + Math.sqrt(ratio) / 3.0 + ratio / 9.0) - delta;
        } else {
            interval = mtbf;
        }

        return Math.min(maxInterval, Math.max(minInterval, interval));
    }

    private double estimatedMtbf(long now) {
        return failureTracker.estimatedMtbf(now, windowSize, priorMtbf);
    }
}
