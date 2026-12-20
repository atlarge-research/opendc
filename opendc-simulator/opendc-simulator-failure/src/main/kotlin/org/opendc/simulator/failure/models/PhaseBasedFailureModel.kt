package org.opendc.simulator.failure.models

import kotlinx.coroutines.delay
import org.apache.commons.math3.distribution.RealDistribution
import org.opendc.common.units.TimeDelta
import org.opendc.simulator.compute.service.ComputeService
import org.opendc.simulator.compute.service.HostFailureTracker
import java.time.InstantSource
import java.util.random.RandomGenerator
import kotlin.coroutines.CoroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds

public data class Phase(
    val duration: TimeDelta,
    val iatSampler: RealDistribution,
    val durationSampler: RealDistribution,
    val nohSampler: RealDistribution,
)

public class PhaseBasedFailureModel(
    context: CoroutineContext,
    failureTracker: HostFailureTracker,
    clock: InstantSource,
    service: ComputeService,
    random: RandomGenerator,
    private val phases: List<Phase>,
    private val repeat: Boolean = true,
) : FailureModel(context, failureTracker, clock, service, random) {
    override suspend fun runInjector() {
        // Repeating an empty list would loop forever without suspending, stalling the simulation
        if (phases.isEmpty()) {
            return
        }

        do {
            for ((duration, iatSampler, durationSampler, nohSampler) in phases) {

                val phaseEndAt = clock.millis() + duration.toMsLong()

                while (true) {
                    val now = clock.millis()

                    if (now >= phaseEndAt) {
                        break
                    }
                    val iatSample = max(0.0, iatSampler.sample())
                    val intervalDuration = (iatSample * 3.6e6).roundToLong()

                    // Handle long overflow
                    if (now + intervalDuration <= 0) {
                        return
                    }

                    if (now + intervalDuration > phaseEndAt) {
                        val remainingMs = max(0L, phaseEndAt - now)
                        if (remainingMs > 0L) {
                            delay(remainingMs.milliseconds)
                        }
                        break
                    }

                    delay(intervalDuration.milliseconds)

                    val faultTime = clock.millis()
                    if (faultTime >= phaseEndAt) {
                        break
                    }

                    val numberOfHosts = min(1.0, max(0.0, nohSampler.sample()))
                    val victims = victimSelector.select(hosts, numberOfHosts)

                    // Round up to at least 1 ms so every failure advances the simulation clock, even when its interval is 0
                    val durationSample = max(0.0, durationSampler.sample())
                    val faultDuration = max(1L, (durationSample * 3.6e6).toLong())

                    fault.apply(victims, faultTime, TimeDelta.ofMs(faultDuration))
                }
            }
        } while (repeat)
    }
}
