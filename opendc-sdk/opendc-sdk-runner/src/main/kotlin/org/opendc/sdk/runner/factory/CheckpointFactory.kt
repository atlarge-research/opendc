import org.opendc.sdk.model.checkpoint.AdaptiveCheckpointSpec
import org.opendc.sdk.model.checkpoint.AdaptiveModel
import org.opendc.sdk.model.checkpoint.CheckpointModelSpec
import org.opendc.sdk.model.checkpoint.NoCheckpointSpec
import org.opendc.sdk.model.checkpoint.StaticCheckpointSpec
import org.opendc.simulator.compute.service.HostFailureTracker
import org.opendc.simulator.compute.workload.checkpoint.AdaptiveCheckpointStrategy
import org.opendc.simulator.compute.workload.checkpoint.CheckpointStrategy
import org.opendc.simulator.compute.workload.checkpoint.StaticCheckpointStrategy

internal fun CheckpointModelSpec.toStrategy(
    failureTracker: HostFailureTracker
): CheckpointStrategy? =
    when (this) {
        is NoCheckpointSpec -> null
        is StaticCheckpointSpec -> {
            StaticCheckpointStrategy(interval.toMsLong(), duration.toMsLong(), intervalScaling)
        }
        is AdaptiveCheckpointSpec -> {
            val model = when (this.model) {
                AdaptiveModel.DALY -> AdaptiveCheckpointStrategy.AdaptiveModel.DALY
                AdaptiveModel.YOUNG -> AdaptiveCheckpointStrategy.AdaptiveModel.YOUNG
            }
            AdaptiveCheckpointStrategy(
                model,
                duration.toMsLong(),
                windowSize.toMsLong(),
                priorMtbf.toMsLong(),
                minInterval.toMsLong(),
                maxInterval.toMsLong(),
                failureTracker)
        }
    }
