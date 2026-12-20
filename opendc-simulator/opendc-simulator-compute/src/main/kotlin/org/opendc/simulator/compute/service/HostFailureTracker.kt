package org.opendc.simulator.compute.service

import org.opendc.common.units.TimeDelta
import org.opendc.simulator.compute.infrastructure.SimHost
import java.util.ArrayDeque

public class HostFailureTracker(
    private val maxWindowSize: Long = TimeDelta.ofDays(7).toMsLong(),
) {
    private data class Slice(val start: Long, val end: Long, val activeHosts: Int)

    private val failureTimestamps = ArrayDeque<Long>()
    private val slices = ArrayDeque<Slice>()
    private val activeHostIds = HashSet<Int>()
    private var lastUpdate: Long? = null

    public fun recordHostActive(now: Long, host: SimHost) {
        flushSliceUpTo(now)
        activeHostIds.add(host.id)
        lastUpdate = now
        evictExpired(now)
    }

    public fun recordHostFail(now: Long, host: SimHost) {
        flushSliceUpTo(now)
        activeHostIds.remove(host.id)
        failureTimestamps.addLast(now)
        lastUpdate = now
        evictExpired(now)
    }

    private fun flushSliceUpTo(now: Long) {
        val prev = lastUpdate ?: return
        if (now > prev && activeHostIds.isNotEmpty()) {
            val n = activeHostIds.size
            val last = slices.peekLast()
            if (last != null && last.end == prev && last.activeHosts == n) {
                slices.removeLast()
                slices.addLast(Slice(last.start, now, n))
            } else {
                slices.addLast(Slice(prev, now, n))
            }
        }
    }

    public fun estimatedMtbf(now: Long, windowSize: Long, priorMtbf: Long): Double {
        flushSliceUpTo(now)
        if (lastUpdate == null || now > lastUpdate!!) {
            lastUpdate = now
        }

        val ws = windowSize.coerceIn(1L, maxWindowSize)
        val cutoff = now - ws

        var failures = 0
        val ft = failureTimestamps.descendingIterator()
        while (ft.hasNext() && ft.next() > cutoff) failures++

        var hostUpTime = 0.0
        val it = slices.descendingIterator()
        while (it.hasNext()) {
            val (start, end, n) = it.next()
            if (end <= cutoff) break
            val s = maxOf(start, cutoff)
            val e = minOf(end, now)
            if (e > s) hostUpTime += (e - s).toDouble() * n
        }

        val lambdaPerHost = (failures.toDouble() + 1.0) / maxOf(1.0, hostUpTime + priorMtbf)
        return 1.0 / maxOf(1e-15, lambdaPerHost)
    }

    private fun evictExpired(now: Long) {
        val cutoff = now - maxWindowSize

        while (failureTimestamps.isNotEmpty() && failureTimestamps.first() <= cutoff) {
            failureTimestamps.removeFirst()
        }
        while (slices.isNotEmpty() && slices.first().end <= cutoff) {
            slices.removeFirst()
        }

        if (slices.isNotEmpty() && slices.first().start < cutoff) {
            val head = slices.removeFirst()
            if (head.end > cutoff) {
                slices.addFirst(Slice(cutoff, head.end, head.activeHosts))
            }
        }
    }
}
