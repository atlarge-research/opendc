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

package org.opendc.sdk.model

import org.opendc.sdk.model.carbon.TraceBasedCarbonSpec
import org.opendc.sdk.model.checkpoint.CheckpointModelSpec
import org.opendc.sdk.model.checkpoint.StaticCheckpointSpec
import org.opendc.sdk.model.dsl.ghz
import org.opendc.sdk.model.dsl.gib
import org.opendc.sdk.model.dsl.kwatts
import org.opendc.sdk.model.dsl.kwh
import org.opendc.sdk.model.dsl.minutes
import org.opendc.sdk.model.dsl.watts
import org.opendc.sdk.model.experiment.ExperimentSpec
import org.opendc.sdk.model.failure.NoFailureSpec
import org.opendc.sdk.model.resource.NamedReference
import org.opendc.sdk.model.scenario.ScenarioSpec
import org.opendc.sdk.model.scheduler.PrefabAllocationPolicySpec
import org.opendc.sdk.model.scheduler.SchedulerPrefabSpec
import org.opendc.sdk.model.telemetry.ExportSpec
import org.opendc.sdk.model.topology.BatterySpec
import org.opendc.sdk.model.topology.ClusterSpec
import org.opendc.sdk.model.topology.CpuSpec
import org.opendc.sdk.model.topology.DataCenterSpec
import org.opendc.sdk.model.topology.DoubleBatteryPolicySpec
import org.opendc.sdk.model.topology.EqualSharePolicySpec
import org.opendc.sdk.model.topology.FixedSharePolicySpec
import org.opendc.sdk.model.topology.HostSpec
import org.opendc.sdk.model.topology.MemorySpec
import org.opendc.sdk.model.topology.PowerSourceSpec
import org.opendc.sdk.model.topology.SquarePowerModelSpec
import org.opendc.sdk.model.topology.TopologySpec
import org.opendc.sdk.model.workload.InlineWorkloadSpec
import org.opendc.sdk.model.workload.ScalingPolicySpec
import org.opendc.sdk.model.workload.TaskFragmentSpec
import org.opendc.sdk.model.workload.TaskSpec

/**
 * Shared, constructor-built test data. This is the single source of truth for the SDK-model test suite;
 * the `valid*` fixtures are minimal well-formed models and the `sample*` fixtures exercise many fields.
 * All fixtures are built with whole-unit magnitudes so they survive a JSON round-trip unchanged.
 */

public val validMemory: MemorySpec = MemorySpec(size = 64.gib)

public val validCpu: CpuSpec = CpuSpec(coreCount = 8, coreSpeed = 3.ghz)

public val validHost: HostSpec = HostSpec(cpu = validCpu, memory = validMemory)

public val validTopology: TopologySpec =
    TopologySpec(
        listOf(
            DataCenterSpec(
                listOf(
                    ClusterSpec(hosts = listOf(validHost)),
                ),
            ),
        ),
    )

public val validTask: TaskSpec =
    TaskSpec(
        id = 0,
        submissionTime = 0.minutes,
        duration = 10.minutes,
        cpuCoreCount = 1,
        cpuCapacity = 1.ghz,
        memory = 1.gib,
        fragments = listOf(TaskFragmentSpec(duration = 10.minutes, cpuUsage = 1.ghz)),
    )

public val validWorkload: InlineWorkloadSpec = InlineWorkloadSpec(listOf(validTask))

public val validExperiment: ExperimentSpec = ExperimentSpec(topologies = setOf(validTopology), workloads = setOf(validWorkload))

public val sampleHost: HostSpec =
    HostSpec(
        name = "compute-host",
        count = 4,
        cpu = CpuSpec(coreCount = 8, coreSpeed = 3.ghz, count = 2, vendor = "AMD", modelName = "EPYC", architecture = "Zen4"),
        memory = MemorySpec(size = 32.gib, speed = 3.ghz, vendor = "Samsung"),
        cpuPowerModel = SquarePowerModelSpec(maxPower = 500.watts, idlePower = 100.watts),
        cpuDistribution = FixedSharePolicySpec(0.5),
        gpuDistribution = EqualSharePolicySpec,
    )

public val sampleCluster: ClusterSpec =
    ClusterSpec(
        name = "cluster-a",
        count = 2,
        hosts = listOf(sampleHost),
    )

public val sampleDataCenter: DataCenterSpec =
    DataCenterSpec(
        name = "DC-a",
        clusters = listOf(sampleCluster),
        powerSource = PowerSourceSpec(name = "grid", maxPower = 50.kwatts, carbon = TraceBasedCarbonSpec(NamedReference("carbon-trace"))),
        battery =
            BatterySpec(
                name = "cell",
                capacity = 100.kwh,
                chargingSpeed = 1000.watts,
                initialCharge = 20.kwh,
                policy = DoubleBatteryPolicySpec(lowerThreshold = 100.0, upperThreshold = 300.0),
                embodiedCarbon = 50.0,
                expectedLifetime = 10.0,
            ),
    )

public val sampleTopology: TopologySpec = TopologySpec(listOf(sampleDataCenter))

public val sampleRootTask: TaskSpec =
    TaskSpec(
        id = 0,
        submissionTime = 0.minutes,
        duration = 10.minutes,
        cpuCoreCount = 4,
        cpuCapacity = 2.ghz,
        memory = 8.gib,
        fragments =
            listOf(
                TaskFragmentSpec(duration = 5.minutes, cpuUsage = 2.ghz),
                TaskFragmentSpec(duration = 5.minutes, cpuUsage = 1.ghz, gpuUsage = 1.ghz, gpuMemory = 2.gib),
            ),
    )

public val sampleLeafTask: TaskSpec =
    TaskSpec(
        id = 1,
        submissionTime = 2.minutes,
        duration = 20.minutes,
        cpuCoreCount = 8,
        cpuCapacity = 3.ghz,
        memory = 16.gib,
        fragments = listOf(TaskFragmentSpec(duration = 20.minutes, cpuUsage = 3.ghz)),
        deferrable = true,
        deadline = 60.minutes,
        parents = intArrayOf(0),
    )

public val sampleWorkload: InlineWorkloadSpec = InlineWorkloadSpec(listOf(sampleRootTask, sampleLeafTask), ScalingPolicySpec.Perfect)

public val sampleScenario: ScenarioSpec =
    ScenarioSpec(
        topology = sampleTopology,
        workload = sampleWorkload,
        allocationPolicy = PrefabAllocationPolicySpec(SchedulerPrefabSpec.CoreMem),
        exportModel = ExportSpec(exportInterval = 10.minutes),
        failureModel = NoFailureSpec,
        checkpointModel = StaticCheckpointSpec(),
        maxNumFailures = 5,
        seed = 42,
        id = 0,
        experimentName = "sample",
    )

public val sampleExperiment: ExperimentSpec =
    ExperimentSpec(
        topologies = setOf(sampleTopology),
        workloads = setOf(sampleWorkload),
        allocationPolicies =
            setOf(
                PrefabAllocationPolicySpec(SchedulerPrefabSpec.Mem),
                PrefabAllocationPolicySpec(SchedulerPrefabSpec.CoreMem),
            ),
        failureModels = setOf(NoFailureSpec),
        maxNumFailures = setOf(5, 10),
        runs = 3,
        initialSeed = 1,
        name = "sample-sweep",
    )
