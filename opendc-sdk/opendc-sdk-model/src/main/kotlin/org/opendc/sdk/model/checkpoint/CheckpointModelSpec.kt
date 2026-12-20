/*
 * Copyright (c) 2025 AtLarge Research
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

package org.opendc.sdk.model.checkpoint

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.opendc.common.units.TimeDelta
import org.opendc.sdk.model.validation.Validatable
import org.opendc.sdk.model.validation.ValidationIssue

@Serializable
public sealed interface CheckpointModelSpec : Validatable {
    override fun validate(): List<ValidationIssue> = emptyList()
}

@Serializable
@SerialName("none")
public data object NoCheckpointSpec : CheckpointModelSpec

/**
 * Configuration for periodic checkpointing of running tasks.
 *
 * @property interval Wall-clock time between consecutive checkpoints. The default unit is millisecond: a bare number
 *   such as `1000` means 1000 ms.
 * @property duration Time it takes to write a single checkpoint. The default unit is millisecond: a bare number such
 *   as `1000` means 1000 ms.
 * @property intervalScaling Multiplier applied to [interval] after each checkpoint.
 */
@Serializable
@SerialName("static")
public data class StaticCheckpointSpec(
    public val interval: TimeDelta = TimeDelta.ofHours(1),
    public val duration: TimeDelta = TimeDelta.ofMin(5),
    public val intervalScaling: Double = 1.0,
) : CheckpointModelSpec {
    override fun validate(): List<ValidationIssue> =
        buildList {
            if (interval.value <= 0.0) add(ValidationIssue("interval", "must be greater than zero"))
            if (duration.value <= 0.0) add(ValidationIssue("duration", "must be greater than zero"))
            if (intervalScaling <= 0.0) add(ValidationIssue("intervalScaling", "must be greater than zero"))
        }
}

@Serializable
public enum class AdaptiveModel {
    @SerialName("young")
    YOUNG,
    @SerialName("daly")
    DALY
}

@Serializable
@SerialName("adaptive")
public data class AdaptiveCheckpointSpec(
    public val model: AdaptiveModel = AdaptiveModel.YOUNG,
    public val duration: TimeDelta = TimeDelta.ofMin(5),
    public val windowSize: TimeDelta = TimeDelta.ofHours(12),
    public val priorMtbf: TimeDelta = TimeDelta.ofHours(6),
    public val minInterval: TimeDelta = TimeDelta.ofMin(1),
    public val maxInterval: TimeDelta = TimeDelta.ofHours(12),
) : CheckpointModelSpec {
    override fun validate(): List<ValidationIssue> =
        buildList {
            if (duration.value <= 0.0) add(ValidationIssue("duration", "must be greater than zero"))
            if (windowSize.value <= 0.0) add(ValidationIssue("windowSize", "must be greater than zero"))
            if (priorMtbf.value <= 0.0) add(ValidationIssue("priorMtbf", "must be greater than zero"))
            if (minInterval.value <= 0.0) add(ValidationIssue("minInterval", "must be greater than zero"))
            if (maxInterval.value <= 0.0) add(ValidationIssue("maxInterval", "must be greater than zero"))

            // If necessary it can be incremented in HostFailureTracker
            if (windowSize.toMsLong() > TimeDelta.ofDays(7).toMsLong())
                add(ValidationIssue("windowSize", "must be <= 7 days (tracker limit)"))

            if (minInterval.toMsLong() > maxInterval.toMsLong())
                add(ValidationIssue("minInterval", "must be <= maxInterval"))
        }
}
