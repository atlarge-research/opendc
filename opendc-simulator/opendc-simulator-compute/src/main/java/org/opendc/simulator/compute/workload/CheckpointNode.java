/*
 * Copyright (c) 2024 AtLarge Research
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package org.opendc.simulator.compute.workload;

import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.opendc.simulator.compute.workload.checkpoint.CheckpointStrategy;
import org.opendc.simulator.flow.graph.FlowEdge;
import org.opendc.simulator.flow.graph.FlowNode;

/**
 * An interval based model that periodically triggers the connected WorkloadNode to make a snapshot.
 */
public class CheckpointNode extends FlowNode {
    private WorkloadNode workload;
    private CheckpointStrategy strategy;

    private long nextCheckpoint;
    private long startOfInterval;

    public CheckpointNode(@NotNull WorkloadNode workload) {
        super(workload.getEngine());

        this.workload = workload;
        this.strategy = null;
        this.nextCheckpoint = 0;
        this.startOfInterval = this.clock.millis();
    }

    @Override
    public long onUpdate(long now) {
        if (this.workload == null) {
            return Long.MAX_VALUE;
        }

        if (this.strategy == null) {
            CheckpointStrategy template = workload.getCheckpointStrategy();
            if (template == null) {
                return Long.MAX_VALUE;
            }
            this.strategy = template.copy();
            this.nextCheckpoint = this.strategy.nextCheckpoint(this.startOfInterval);
        }

        // Interval not completed
        if (now < this.nextCheckpoint) {
            return this.nextCheckpoint;
        }

        workload.makeSnapshot(now);

        this.nextCheckpoint = this.strategy.nextCheckpoint(now);
        return this.nextCheckpoint;
    }

    public void start() {
        this.invalidate();
    }

    public void close() {
        this.closeNode();

        this.workload = null;
        this.strategy = null;
    }

    @Override
    public Map<FlowEdge.NodeType, List<FlowEdge>> getConnectedEdges() {
        return Map.of();
    }
}
