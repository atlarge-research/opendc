/*
 * Copyright (c) 2026 AtLarge Research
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

package org.opendc.cli.legacy

import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.testing.test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.io.TempDir
import org.opendc.cli.OpendcCommand
import org.opendc.cli.RunCommand
import org.opendc.cli.ShowCommand
import org.opendc.cli.ValidateCommand
import org.opendc.common.units.DataRate
import org.opendc.common.units.DataSize
import org.opendc.common.units.Energy
import org.opendc.common.units.Frequency
import org.opendc.common.units.Power
import org.opendc.common.units.TimeDelta
import org.opendc.sdk.model.carbon.TraceBasedCarbonSpec
import org.opendc.sdk.model.checkpoint.CheckpointModelSpec
import org.opendc.sdk.model.checkpoint.NoCheckpointSpec
import org.opendc.sdk.model.checkpoint.StaticCheckpointSpec
import org.opendc.sdk.model.experiment.ExperimentSpec
import org.opendc.sdk.model.failure.CustomFailureSpec
import org.opendc.sdk.model.failure.ExponentialDistributionSpec
import org.opendc.sdk.model.failure.FailurePrefabSpec
import org.opendc.sdk.model.failure.LogNormalDistributionSpec
import org.opendc.sdk.model.failure.NoFailureSpec
import org.opendc.sdk.model.failure.PrefabFailureSpec
import org.opendc.sdk.model.failure.TraceBasedFailureSpec
import org.opendc.sdk.model.failure.UniformDistributionSpec
import org.opendc.sdk.model.resource.NamedReference
import org.opendc.sdk.model.scheduler.ComputeHostFilterSpec
import org.opendc.sdk.model.scheduler.CoreRamWeigherSpec
import org.opendc.sdk.model.scheduler.FilterAllocationPolicySpec
import org.opendc.sdk.model.scheduler.InstanceCountFilterSpec
import org.opendc.sdk.model.scheduler.InstanceCountWeigherSpec
import org.opendc.sdk.model.scheduler.PrefabAllocationPolicySpec
import org.opendc.sdk.model.scheduler.RamFilterSpec
import org.opendc.sdk.model.scheduler.RamWeigherSpec
import org.opendc.sdk.model.scheduler.SchedulerPrefabSpec
import org.opendc.sdk.model.scheduler.TaskStopperSpec
import org.opendc.sdk.model.scheduler.TimeshiftSpec
import org.opendc.sdk.model.scheduler.VCpuCapacityWeigherSpec
import org.opendc.sdk.model.scheduler.VCpuFilterSpec
import org.opendc.sdk.model.telemetry.AllColumns
import org.opendc.sdk.model.telemetry.OnlyColumns
import org.opendc.sdk.model.telemetry.OutputFileSpec
import org.opendc.sdk.model.topology.AsymptoticPowerModelSpec
import org.opendc.sdk.model.topology.BestEffortPolicySpec
import org.opendc.sdk.model.topology.ConstantPowerModelSpec
import org.opendc.sdk.model.topology.ConstantVirtualizationOverheadSpec
import org.opendc.sdk.model.topology.EqualSharePolicySpec
import org.opendc.sdk.model.topology.FixedSharePolicySpec
import org.opendc.sdk.model.topology.LinearPowerModelSpec
import org.opendc.sdk.model.topology.MaxMinFairnessPolicySpec
import org.opendc.sdk.model.topology.MsePowerModelSpec
import org.opendc.sdk.model.topology.RunningMeanPolicySpec
import org.opendc.sdk.model.topology.ShareBasedVirtualizationOverheadSpec
import org.opendc.sdk.model.topology.SqrtPowerModelSpec
import org.opendc.sdk.model.workload.ScalingPolicySpec
import org.opendc.sdk.model.workload.TraceWorkloadSpec
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Proves that experiments written in the deprecated `opendc-experiments-base` JSON format still load.
 *
 * The four `opendc-demos` experiments are the validation set. They and their topologies are copied
 * here byte for byte, in the demo's own directory layout, so what is under test is the format exactly
 * as it was shipped; a fifth fixture covers the parts of the old format the demos never exercised.
 * Each is read against the root of that layout, which is the directory a demo was run from and hence
 * what the old runner resolved its relative paths against.
 *
 * These tests assert *loadability* — that an old document becomes an equivalent, valid SDK
 * [ExperimentSpec]. That the simulator then reproduces the old numbers is asserted separately, by
 * `opendc-sdk`.
 */
class LegacyExperimentTest {
    private fun opendc() = OpendcCommand().subcommands(RunCommand(), ValidateCommand(), ShowCommand())

    // TODO: This one does not work I think
    @Test
    fun testCli() {
        opendc().test(arrayOf("run", "--legacy", "legacy/experiments/1.first_experiment_answers/simple_experiment.json"))
    }

    /**
     * Demo 1 — the plainest old experiment there is. It is also the sharpest test of the units,
     * because every magnitude in it is a bare number: `2100` must still mean 2100 MHz, `100000` must
     * still mean 100000 MiB, and `3600` must still mean an hour.
     */
    @Test
    fun `demo 1 loads with its units intact`() {
        val experiment = load("experiments/1.first_experiment_answers/simple_experiment.json")

        assertEquals("1.first_experiment", experiment.name)
        val datacenter = experiment.topologies.single().datacenters!!.single()
        val cluster = datacenter.clusters.single()
        val host = cluster.hosts.single()

        assertEquals(279, host.count)
        assertEquals(16, host.cpu.coreCount)
        assertEquals(Frequency.ofMHz(2100), host.cpu.coreSpeed, "a bare coreSpeed still counts MHz")
        assertEquals(DataSize.ofMiB(100000), host.memory.size, "a bare memorySize still counts MiB")
        assertEquals(
            LinearPowerModelSpec(maxPower = Power.ofWatts(180), idlePower = Power.ofWatts(32)),
            host.cpuPowerModel,
            "a bare maxPower still counts Watts",
        )
        assertEquals(TraceBasedCarbonSpec(NamedReference("carbon_traces/NL_2021-2024.parquet")), datacenter.powerSource.carbon)

        val workload = experiment.workloads.single()
        assertEquals(TraceWorkloadSpec(source = NamedReference("workload_traces/surf_week")), workload)

        val export = experiment.exportModels.single()
        assertEquals(
            TimeDelta.ofSec(3600),
            export.exportInterval,
            "the legacy export interval counts seconds, so 3600 is an hour — not 3.6 seconds",
        )
        assertEquals(24, export.printFrequency)
        assertEquals(
            listOf(OutputFileSpec.HOST, OutputFileSpec.POWER_SOURCE, OutputFileSpec.SERVICE, OutputFileSpec.TASK),
            export.filesToExport,
        )
    }

    /** Demo 2 — four topologies, each a `sqrt` power model in a different country. */
    @Test
    fun `demo 2 loads every topology it references`() {
        val experiment = load("experiments/2.datacenter_location_answers/location_experiment.json")

        assertEquals(4, experiment.topologies.size)
        val carbon = experiment.topologies.map { it.datacenters!!.single().powerSource.carbon }
        assertEquals(
            listOf("AT", "AU", "BE", "NL").map { TraceBasedCarbonSpec(NamedReference("carbon_traces/${it}_2021-2024.parquet")) }.toSet(),
            carbon.toSet(),
        )
        assertTrue(
            experiment.topologies.all {
                it.datacenters!!.single().clusters.single().hosts.single().cpuPowerModel is SqrtPowerModelSpec
            },
            "every location uses the sqrt power model",
        )
    }

    /** Demo 3 — the same datacenter at four sizes; the host `count` is what varies. */
    @Test
    fun `demo 3 loads each datacenter sizing`() {
        val experiment = load("experiments/3.horizontal_scaling_answers/scaling_experiment.json")

        assertEquals(
            setOf(100, 150, 200, 279),
            experiment.topologies.map { it.datacenters!!.single().clusters.single().hosts.single().count }.toSet(),
        )
    }

    /** Demo 4 — the only demo with failure models, mixing the no-failure baseline with three traces. */
    @Test
    fun `demo 4 loads its failure models`() {
        val experiment = load("experiments/4.failures_answers/failure_experiment.json")

        assertContains(experiment.failureModels, NoFailureSpec)
        assertEquals(
            listOf("Facebook", "Instagram", "Netflix")
                .map { NamedReference("failure_traces/${it}_user_reported.parquet") }
                .toSet(),
            experiment.failureModels.filterIsInstance<TraceBasedFailureSpec>().map { it.source }.toSet(),
        )
    }

    /** Every demo experiment is a *valid* SDK experiment, not merely a parseable one. */
    @Test
    fun `every demo experiment validates`() {
        for (fixture in DEMOS) {
            assertEquals(emptyList(), load(fixture).validate(), "$fixture should validate cleanly")
        }
    }

    @Test
    fun `the experiment axes carry over`() {
        val experiment = load(FEATURES)

        assertEquals("features", experiment.name)
        assertEquals(3, experiment.runs)
        assertEquals(7, experiment.initialSeed)
        assertEquals(setOf(5, 20), experiment.maxNumFailures)
        assertEquals(emptyList(), experiment.validate())
    }

    @Test
    fun `a workload keeps its sampling, submission time and scaling policy`() {
        val experiment = load(FEATURES)

        assertEquals(
            TraceWorkloadSpec(
                source = NamedReference("workload_traces/surf_week"),
                sampleFraction = 0.5,
                submissionTime = "2024-03-01T00:00:00",
                scalingPolicy = ScalingPolicySpec.Perfect,
                deferAll = true,
            ),
            experiment.workloads.single(),
        )
    }

    @Test
    fun `prefab, filter and timeshift allocation policies carry over`() {
        val policies = load(FEATURES).allocationPolicies

        assertContains(policies, PrefabAllocationPolicySpec(SchedulerPrefabSpec.CoreMem))
        assertContains(
            policies,
            FilterAllocationPolicySpec(
                filters =
                    listOf(
                        ComputeHostFilterSpec,
                        RamFilterSpec(allocationRatio = 1.5),
                        VCpuFilterSpec(allocationRatio = 16.0),
                        InstanceCountFilterSpec(limit = 8),
                    ),
                weighers = listOf(CoreRamWeigherSpec(multiplier = 1.0), VCpuCapacityWeigherSpec(multiplier = -1.0)),
            ),
        )
        assertContains(
            policies,
            FilterAllocationPolicySpec(
                filters = listOf(ComputeHostFilterSpec),
                weighers = listOf(RamWeigherSpec(multiplier = 1.0)),
                timeshift =
                    TimeshiftSpec(
                        taskStopper = TaskStopperSpec(windowSize = 168, forecast = true, forecastThreshold = 0.6, forecastSize = 24),
                    ),
            ),
        )

        // Memorizing policies placed each task on the host running the fewest tasks; timeshift policies did so by default
        assertContains(
            policies,
            FilterAllocationPolicySpec(
                filters = listOf(RamFilterSpec(allocationRatio = 1.0)),
                weighers = listOf(InstanceCountWeigherSpec(multiplier = -1.0)),
            ),
        )
        assertContains(
            policies,
            FilterAllocationPolicySpec(
                filters = listOf(VCpuFilterSpec(allocationRatio = 1.0)),
                weighers = listOf(InstanceCountWeigherSpec(multiplier = -1.0)),
                timeshift = TimeshiftSpec(),
            ),
        )
    }

    @Test
    fun `prefab, trace-based and custom failure models carry over, and a null one means no failure`() {
        val failures = load(FEATURES).failureModels

        assertContains(failures, NoFailureSpec, "a null failure model, like an explicit 'no' one, injects no failures")
        assertContains(failures, PrefabFailureSpec(FailurePrefabSpec.G5k06Exp))
        assertContains(
            failures,
            TraceBasedFailureSpec(
                source = NamedReference("failure_traces/Facebook_user_reported.parquet"),
                startPoint = 0.25,
                repeat = false,
            ),
        )
        assertContains(
            failures,
            CustomFailureSpec(
                interArrival = ExponentialDistributionSpec(mean = 3600.0),
                duration = LogNormalDistributionSpec(scale = 2.0, shape = 0.5),
                hostFraction = UniformDistributionSpec(upper = 0.5, lower = 0.1),
            ),
        )
    }

    /** Checkpoint intervals already counted milliseconds, which is what a bare `TimeDelta` number means. */
    @Test
    fun `checkpoint models keep their milliseconds`() {
        val checkpoints = load(FEATURES).checkpointModels

        assertContains(checkpoints, NoCheckpointSpec)
        assertContains(
            checkpoints,
            StaticCheckpointSpec(interval = TimeDelta.ofHours(1), duration = TimeDelta.ofMin(5), intervalScaling = 1.5),
        )
    }

    @Test
    fun `an export model keeps its interval in seconds and its hand-picked columns`() {
        val export = load(FEATURES).exportModels.single()

        assertEquals(TimeDelta.ofSec(300), export.exportInterval)
        assertEquals(OnlyColumns(setOf("timestamp", "host_name", "cpu_utilization")), export.columns.host)
        assertEquals(OnlyColumns(setOf("timestamp", "task_name")), export.columns.task)
        assertEquals(AllColumns, export.columns.service, "a file the legacy config never mentions exports every column")
    }

    @Test
    fun `a GPU host carries over its accelerator, overhead and distribution policy`() {
        val hosts =
            load(FEATURES).topologies.first {
                it.datacenters!!.single().clusters.single().name == "GpuCluster"
            }.datacenters!!.single().clusters.single().hosts
        val (constant, shareBased, unset) = hosts

        val gpu = checkNotNull(constant.gpu)
        assertEquals(4, gpu.count)
        assertEquals(5120, gpu.coreCount)
        assertEquals(Frequency.ofMHz(5000), gpu.coreSpeed)
        assertEquals(DataSize.ofGB(32), gpu.memory, "a bare GPU memorySize still counts MiB")
        assertEquals(DataRate.ofGBps(900), gpu.memoryBandwidth, "a spelled-out bandwidth is honoured as written")
        assertEquals("Volta", gpu.architecture)
        assertEquals(ConstantVirtualizationOverheadSpec(percentageOverhead = 0.05), gpu.virtualizationOverhead)
        assertEquals(SqrtPowerModelSpec(maxPower = Power.ofWatts(600), idlePower = Power.ofWatts(300)), constant.gpuPowerModel)
        assertEquals(MaxMinFairnessPolicySpec, constant.cpuDistribution)
        assertEquals(BestEffortPolicySpec(updateInterval = TimeDelta.ofMs(1000)), constant.gpuDistribution)

        // The CPU and memory keep the fields the two formats spell differently.
        assertEquals(2, constant.cpu.count)
        assertEquals("Zen2", constant.cpu.architecture)
        assertEquals("DDR4", constant.memory.architecture)
        assertEquals(Frequency.ofMHz(3200), constant.memory.speed)

        assertEquals(ShareBasedVirtualizationOverheadSpec, checkNotNull(shareBased.gpu).virtualizationOverhead)
        assertEquals(FixedSharePolicySpec(shareRatio = 0.5), shareBased.gpuDistribution)

        val unsetOverhead = checkNotNull(unset.gpu).virtualizationOverhead as ConstantVirtualizationOverheadSpec
        assertNull(unsetOverhead.percentageOverhead, "the legacy -1.0 sentinel meant 'unset'")
        assertEquals(EqualSharePolicySpec, unset.gpuDistribution)
    }

    @Test
    fun `a battery cluster carries over its power source, battery and power models`() {
        val datacenter =
            load(FEATURES).topologies.first {
                it.datacenters!!.single().clusters.single().name == "BatteryCluster"
            }.datacenters!!.single()
        val cluster = datacenter.clusters.single()

        assertEquals("grid", datacenter.powerSource.name)
        assertEquals(Power.ofWatts(50000), datacenter.powerSource.maxPower)
        assertEquals(TraceBasedCarbonSpec(NamedReference("carbon_traces/NL_2021-2024.parquet")), datacenter.powerSource.carbon)

        val battery = checkNotNull(cluster.battery)
        assertEquals(Energy.ofKWh(0.1), battery.capacity)
        assertEquals(Power.ofWatts(1000), battery.chargingSpeed)
        assertEquals(Energy.ofKWh(0.05), battery.initialCharge)
        assertEquals(RunningMeanPolicySpec(startingThreshold = 150.0, windowSize = 24), battery.policy)
        assertEquals(1200.0, battery.embodiedCarbon)
        assertEquals(10.0, battery.expectedLifetime)

        val (mse, asymptotic, constant) = cluster.hosts
        assertEquals(MsePowerModelSpec(Power.ofWatts(180), Power.ofWatts(32), calibrationFactor = 1.5), mse.cpuPowerModel)
        assertEquals(
            AsymptoticPowerModelSpec(Power.ofWatts(180), Power.ofWatts(32), asymUtil = 0.7, dvfs = false),
            asymptotic.cpuPowerModel,
        )
        assertEquals(ConstantPowerModelSpec(Power.ofWatts(350)), constant.cpuPowerModel)
    }

    /** The legacy format gave every power model every field; only the ones its type reads may reach the SDK. */
    @Test
    fun `a power model carries over only the fields its type reads`() {
        assertDoesNotThrow { readLegacyExperiment(File(legacyRoot, FEATURES), legacyRoot, strict = true) }
    }

    @Test
    fun `a power model field the legacy format defaulted gets its legacy default`(
        @TempDir dir: File,
    ) {
        File(dir, "topology.json").writeText(
            """
            {"clusters": [{"name": "C01", "hosts": [{
                "name": "H01",
                "cpu": {"coreCount": 1, "coreSpeed": 1000},
                "memory": {"memorySize": 1000},
                "cpuPowerModel": {"modelType": "constant", "maxPower": 200, "idlePower": 100},
                "gpuPowerModel": {"modelType": "mse", "maxPower": 200, "idlePower": 100}
            }]}]}
            """.trimIndent(),
        )
        File(dir, "experiment.json").writeText("""{"topologies": [{"pathToFile": "topology.json"}], "workloads": []}""")

        val host =
            readLegacyExperiment(File(dir, "experiment.json"), dir)
                .topologies.single().datacenters!!.single().clusters.single().hosts.single()

        assertEquals(ConstantPowerModelSpec(Power.ofWatts(400)), host.cpuPowerModel)
        assertEquals(MsePowerModelSpec(Power.ofWatts(200), Power.ofWatts(100), calibrationFactor = 1.0), host.gpuPowerModel)
    }

    /** A topology is read relative to the given root, not to wherever the experiment file happens to sit. */
    @Test
    fun `relative paths resolve against the root, not the experiment file`() {
        val experiment =
            readLegacyExperiment(File(legacyRoot, "experiments/1.first_experiment_answers/simple_experiment.json"), legacyRoot)

        // The experiment lives two directories below the root, yet its "topologies/..." path resolved.
        assertEquals(1, experiment.topologies.single().datacenters!!.single().clusters.size)
    }

    @Test
    fun `an unreadable legacy document is reported against the field that caused it`() {
        assertFailsWith<LegacyFormatException> { read("""{"workloads": []}""") }
            .also { assertContains(it.message.orEmpty(), "topologies") }

        assertFailsWith<LegacyFormatException> {
            read("""{"topologies": [{"pathToFile": "nowhere.json"}], "workloads": []}""")
        }.also { assertContains(it.message.orEmpty(), "nowhere.json") }

        assertFailsWith<LegacyFormatException> {
            read("""{"topologies": [], "workloads": [], "allocationPolicies": [{"type": "psychic"}]}""")
        }.also { assertContains(it.message.orEmpty(), "psychic") }
    }

    private fun load(fixture: String): ExperimentSpec = readLegacyExperiment(File(legacyRoot, fixture), legacyRoot)

    /** Reads a throwaway legacy document, used to pin down the error a malformed one produces. */
    private fun read(json: String): ExperimentSpec {
        val file =
            File.createTempFile("legacy-experiment", ".json").apply {
                deleteOnExit()
                writeText(json)
            }
        return readLegacyExperiment(file, checkNotNull(file.parentFile))
    }

    /** The root of the copied demo layout: what a demo was run from, and so what its paths resolve against. */
    private val legacyRoot: File =
        File(checkNotNull(javaClass.classLoader.getResource("legacy")) { "missing legacy fixtures" }.toURI())

    private companion object {
        val DEMOS =
            listOf(
                "experiments/1.first_experiment_answers/simple_experiment.json",
                "experiments/2.datacenter_location_answers/location_experiment.json",
                "experiments/3.horizontal_scaling_answers/scaling_experiment.json",
                "experiments/4.failures_answers/failure_experiment.json",
            )
        const val FEATURES = "experiments/features/features_experiment.json"
    }
}
