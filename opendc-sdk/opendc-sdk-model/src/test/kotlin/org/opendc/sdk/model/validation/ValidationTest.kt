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

package org.opendc.sdk.model.validation

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.opendc.common.units.Frequency
import org.opendc.common.units.Power
import org.opendc.common.units.TimeDelta
import org.opendc.common.units.Timestamp
import org.opendc.sdk.model.carbon.CarbonIntensitySpec
import org.opendc.sdk.model.carbon.InlineTraceBasedCarbonSpec
import org.opendc.sdk.model.checkpoint.CheckpointModelSpec
import org.opendc.sdk.model.checkpoint.StaticCheckpointSpec
import org.opendc.sdk.model.experiment.ExperimentSpec
import org.opendc.sdk.model.failure.UniformDistributionSpec
import org.opendc.sdk.model.failure.WeibullDistributionSpec
import org.opendc.sdk.model.resource.NamedReference
import org.opendc.sdk.model.scheduler.InstanceCountFilterSpec
import org.opendc.sdk.model.scheduler.TaskStopperSpec
import org.opendc.sdk.model.topology.AsymptoticPowerModelSpec
import org.opendc.sdk.model.topology.ClusterSpec
import org.opendc.sdk.model.topology.CpuSpec
import org.opendc.sdk.model.topology.DataCenterSpec
import org.opendc.sdk.model.topology.HostSpec
import org.opendc.sdk.model.topology.LinearPowerModelSpec
import org.opendc.sdk.model.topology.MsePowerModelSpec
import org.opendc.sdk.model.topology.PowerSourceSpec
import org.opendc.sdk.model.topology.TopologySpec
import org.opendc.sdk.model.validExperiment
import org.opendc.sdk.model.validMemory
import org.opendc.sdk.model.validTask
import org.opendc.sdk.model.workload.TraceWorkloadSpec
import java.time.Instant
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Verifies that [Validatable.validate] reports the expected [ValidationIssue]s for malformed models,
 * never throws, and returns an empty list for well-formed models.
 */
class ValidationTest {
    @Test
    fun `trace workload with non-positive sampleFraction reports sampleFraction`() {
        val workload = TraceWorkloadSpec(source = NamedReference("trace"), sampleFraction = 0.0)

        val issues = assertDoesNotThrow { workload.validate() }

        assertEquals("must be greater than zero", issues.messageAt("sampleFraction"))
    }

    @Test
    fun `task stopper with out-of-range forecastThreshold reports forecastThreshold`() {
        val stopper = TaskStopperSpec(forecastThreshold = 2.0)

        val issues = assertDoesNotThrow { stopper.validate() }

        assertEquals("must be in 0.0..1.0", issues.messageAt("forecastThreshold"))
    }

    @Test
    fun `instance count filter with zero limit reports limit`() {
        val filter = InstanceCountFilterSpec(limit = 0)

        val issues = assertDoesNotThrow { filter.validate() }

        assertEquals("must be >= 1", issues.messageAt("limit"))
    }

    @Test
    fun `power model with maxPower below idlePower reports maxPower`() {
        val model = LinearPowerModelSpec(maxPower = Power.ofWatts(100), idlePower = Power.ofWatts(200))

        val issues = assertDoesNotThrow { model.validate() }

        assertEquals("must be >= idlePower", issues.messageAt("maxPower"))
    }

    @Test
    fun `mse power model reports both a non-positive calibrationFactor and maxPower below idlePower`() {
        val model = MsePowerModelSpec(maxPower = Power.ofWatts(100), idlePower = Power.ofWatts(200), calibrationFactor = 0.0)

        val issues = assertDoesNotThrow { model.validate() }

        assertEquals("must be >= idlePower", issues.messageAt("maxPower"))
        assertEquals("must be > 0", issues.messageAt("calibrationFactor"))
    }

    @Test
    fun `asymptotic power model with non-positive asymUtil reports asymUtil`() {
        val model = AsymptoticPowerModelSpec(maxPower = Power.ofWatts(400), idlePower = Power.ofWatts(200), asymUtil = 0.0)

        val issues = assertDoesNotThrow { model.validate() }

        assertEquals("must be > 0", issues.messageAt("asymUtil"))
    }

    @Test
    fun `experiment with empty topologies and workloads reports both`() {
        val experiment = ExperimentSpec(topologies = emptySet(), workloads = emptySet())

        val issues = assertDoesNotThrow { experiment.validate() }

        val paths = issues.paths()
        assertContains(paths, "topologies")
        assertContains(paths, "workloads")
    }

    @Test
    fun `uniform distribution with upper not above lower reports upper`() {
        val distribution = UniformDistributionSpec(upper = 1.0, lower = 1.0)

        val issues = assertDoesNotThrow { distribution.validate() }

        assertEquals("must be > lower", issues.messageAt("upper"))
    }

    @Test
    fun `weibull distribution with non-positive alpha reports alpha`() {
        val distribution = WeibullDistributionSpec(alpha = 0.0, beta = 1.0)

        val issues = assertDoesNotThrow { distribution.validate() }

        assertContains(issues.paths(), "alpha")
    }

    @Test
    fun `checkpoint model with non-positive interval reports interval`() {
        val model = StaticCheckpointSpec(interval = TimeDelta.zero)

        val issues = assertDoesNotThrow { model.validate() }

        assertEquals("must be greater than zero", issues.messageAt("interval"))
    }

    @Test
    fun `task with zero cpuCoreCount reports cpuCoreCount`() {
        val task = validTask.copy(cpuCoreCount = 0)

        val issues = assertDoesNotThrow { task.validate() }

        assertEquals(listOf("cpuCoreCount"), issues.paths())
    }

    @Test
    fun `inline carbon trace without intensities reports intensities`() {
        val carbon = InlineTraceBasedCarbonSpec(intensities = emptyList())

        val issues = assertDoesNotThrow { carbon.validate() }

        assertEquals("must not be empty", issues.messageAt("intensities"))
    }

    @Test
    fun `inline carbon trace reports a repeated timestamp and a negative carbon intensity`() {
        val timestamp = Timestamp.ofInstant(Instant.parse("2022-01-01T00:00:00Z"))
        val carbon =
            InlineTraceBasedCarbonSpec(intensities = listOf(CarbonIntensitySpec(timestamp, 80.0), CarbonIntensitySpec(timestamp, -1.0)))

        val issues = assertDoesNotThrow { carbon.validate() }

        assertEquals("must not contain two carbon intensities with the same timestamp", issues.messageAt("intensities"))
        assertEquals("must be at least zero", issues.messageAt("intensities[1].carbonIntensity"))
    }

    @Test
    fun `issues of the carbon model are prefixed with the power source of the datacenter`() {
        val datacenter =
            DataCenterSpec(
                clusters =
                    listOf(
                        ClusterSpec(
                            hosts = listOf(HostSpec(cpu = CpuSpec(coreCount = 1, coreSpeed = Frequency.ofGHz(3.0)), memory = validMemory)),
                        ),
                    ),
                powerSource = PowerSourceSpec(carbon = InlineTraceBasedCarbonSpec(intensities = emptyList())),
            )

        val issues = assertDoesNotThrow { datacenter.validate() }

        assertEquals(listOf("powerSource.carbon.intensities"), issues.paths())
    }

    @Test
    fun `fully valid experiment reports no issues`() {
        val issues = assertDoesNotThrow { validExperiment.validate() }

        assertTrue(issues.isEmpty(), "expected no validation issues but got $issues")
    }

    @Test
    fun `nested issue paths are prefixed down to the offending field`() {
        val topology =
            TopologySpec(
                listOf(
                    DataCenterSpec(
                        listOf(
                            ClusterSpec(
                                hosts =
                                    listOf(
                                        HostSpec(cpu = CpuSpec(coreCount = 0, coreSpeed = Frequency.ofGHz(3.0)), memory = validMemory),
                                    ),
                            ),
                        ),
                    ),
                ),
            )

        val issues = assertDoesNotThrow { topology.validate() }

        assertContains(issues.paths(), "datacenters[0].clusters[0].hosts[0].cpu.coreCount")
        assertTrue(issues.any { it.path.contains("datacenters[0].clusters[0].hosts[0].cpu") })
    }

    private fun List<ValidationIssue>.paths(): List<String> = map { it.path }

    private fun List<ValidationIssue>.messageAt(path: String): String? = firstOrNull { it.path == path }?.message
}
