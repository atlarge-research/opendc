/*
 * Copyright (c) 2021 AtLarge Research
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

package org.opendc.simulator.failure.hostfault

import kotlinx.coroutines.delay
import org.opendc.common.units.TimeDelta
import org.opendc.simulator.compute.infrastructure.SimHost
import org.opendc.simulator.compute.service.ComputeService
import org.opendc.simulator.compute.service.HostFailureTracker

/**
 * A type of [HostFault] where the hosts are stopped and recover after a given amount of time.
 */
public class StartStopHostFault(
    private val service: ComputeService,
    private val failureTracker: HostFailureTracker,
) : HostFault(service) {
    override suspend fun apply(
        victims: List<SimHost>,
        now: Long,
        faultDuration: TimeDelta,
    ) {
        for (host in victims) {
            val tasks = host.getInstances().toList()

            val snapshots = tasks.map { it.virtualMachine!!.snapshot }
            host.fail()
            failureTracker.recordHostFail(now, host)

            for ((task, snapshot) in tasks.zip(snapshots)) {
                service.rescheduleTask(task, snapshot)
            }
        }

        delay(faultDuration.toMsLong())

        val recoveryTime = now + faultDuration.toMsLong()
        for (host in victims) {
            host.recover()
            failureTracker.recordHostActive(recoveryTime, host)
        }
    }

    override fun toString(): String = "StartStopHostFault"
}
