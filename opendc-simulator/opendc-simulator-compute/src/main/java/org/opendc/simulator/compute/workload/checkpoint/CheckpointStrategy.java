
package org.opendc.simulator.compute.workload.checkpoint;

public interface CheckpointStrategy {
    // Assumes the checkpointDuration is static
    // We might want to change this property but it would require a lot of refactor in TraceWorkloadNode
    long checkpointDuration();

    long nextCheckpoint(long now);

    CheckpointStrategy copy();
}