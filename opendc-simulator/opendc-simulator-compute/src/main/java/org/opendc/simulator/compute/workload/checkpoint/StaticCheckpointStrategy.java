
package org.opendc.simulator.compute.workload.checkpoint;

public class StaticCheckpointStrategy implements CheckpointStrategy {
    private final long initialCheckpointInterval;
    private long checkpointInterval;
    private final long checkpointDuration;
    private final double checkpointIntervalScaling;

    private boolean firstCheckpoint = true;

    public StaticCheckpointStrategy(long checkpointInterval, long checkpointDuration, double checkpointIntervalScaling) {
        this.initialCheckpointInterval = checkpointInterval;
        this.checkpointInterval = checkpointInterval;
        this.checkpointDuration = checkpointDuration;
        this.checkpointIntervalScaling = checkpointIntervalScaling;
    }

    @Override
    public long checkpointDuration() {
        return checkpointDuration;
    }

    @Override
    public long nextCheckpoint(long now) {
        if (firstCheckpoint) {
            firstCheckpoint = false;
            return now + checkpointInterval;
        }

        checkpointInterval = (long) (checkpointInterval * checkpointIntervalScaling);

        return now + checkpointInterval + checkpointDuration;
    }

    @Override
    public CheckpointStrategy copy() {
        return new StaticCheckpointStrategy(initialCheckpointInterval, checkpointDuration, checkpointIntervalScaling);
    }
}
