package io.github.domenicogaudioso.mychat.chat

import kotlin.math.sqrt

data class Vec2(val x: Double, val y: Double) {
    operator fun plus(other: Vec2) = Vec2(x + other.x, y + other.y)
    operator fun minus(other: Vec2) = Vec2(x - other.x, y - other.y)
    operator fun times(scale: Double) = Vec2(x * scale, y * scale)
    fun length() = sqrt(x * x + y * y)
}

data class ThreeBody(var position: Vec2, var velocity: Vec2, val mass: Double = 1.0)

class ThreeBodySimulation(
    private val masses: DoubleArray,
    initialPositions: DoubleArray,
    initialVelocities: DoubleArray,
) {
    private val positions = initialPositions.copyOf()
    private val velocities = initialVelocities.copyOf()

    val bodies: List<ThreeBody>
        get() = masses.indices.map {
            ThreeBody(Vec2(positions[it * 2], positions[it * 2 + 1]), Vec2(velocities[it * 2], velocities[it * 2 + 1]), masses[it])
        }

    fun advance(seconds: Double) {
        var remaining = seconds.coerceAtLeast(0.0)
        while (remaining > 0.0) {
            val step = minOf(remaining, MAX_INTERNAL_STEP)
            rk4Step(step)
            remaining -= step
        }
    }

    fun centerOfMass(): Vec2 {
        val totalMass = masses.sum()
        var x = 0.0
        var y = 0.0
        masses.indices.forEach {
            x += masses[it] * positions[it * 2]
            y += masses[it] * positions[it * 2 + 1]
        }
        return Vec2(x / totalMass, y / totalMass)
    }

    fun totalEnergy(): Double {
        var kinetic = 0.0
        for (i in masses.indices) {
            kinetic += 0.5 * masses[i] * (velocities[i * 2].let { it * it } + velocities[i * 2 + 1].let { it * it })
        }
        var potential = 0.0
        for (i in masses.indices) {
            for (j in i + 1 until masses.size) {
                val dx = positions[i * 2] - positions[j * 2]
                val dy = positions[i * 2 + 1] - positions[j * 2 + 1]
                potential -= G * masses[i] * masses[j] / sqrt(dx * dx + dy * dy + SOFTENING)
            }
        }
        return kinetic + potential
    }

    private fun rk4Step(step: Double) {
        val p0 = positions.copyOf()
        val v0 = velocities.copyOf()
        val k1 = derivatives(p0, v0)

        val p2 = combine(p0, k1.first, step / 2)
        val v2 = combine(v0, k1.second, step / 2)
        val k2 = derivatives(p2, v2)

        val p3 = combine(p0, k2.first, step / 2)
        val v3 = combine(v0, k2.second, step / 2)
        val k3 = derivatives(p3, v3)

        val p4 = combine(p0, k3.first, step)
        val v4 = combine(v0, k3.second, step)
        val k4 = derivatives(p4, v4)

        for (i in positions.indices) {
            positions[i] = p0[i] + step / 6 * (k1.first[i] + 2 * k2.first[i] + 2 * k3.first[i] + k4.first[i])
            velocities[i] = v0[i] + step / 6 * (k1.second[i] + 2 * k2.second[i] + 2 * k3.second[i] + k4.second[i])
        }
    }

    private fun derivatives(p: DoubleArray, v: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val accelerations = DoubleArray(p.size)
        for (i in masses.indices) {
            for (j in i + 1 until masses.size) {
                val dx = p[j * 2] - p[i * 2]
                val dy = p[j * 2 + 1] - p[i * 2 + 1]
                val inverseCube = 1.0 / ((dx * dx + dy * dy + SOFTENING) * sqrt(dx * dx + dy * dy + SOFTENING))
                val ax = G * dx * inverseCube
                val ay = G * dy * inverseCube
                accelerations[i * 2] += ax * masses[j]
                accelerations[i * 2 + 1] += ay * masses[j]
                accelerations[j * 2] -= ax * masses[i]
                accelerations[j * 2 + 1] -= ay * masses[i]
            }
        }
        return v.copyOf() to accelerations
    }

    private fun combine(base: DoubleArray, derivative: DoubleArray, scale: Double) =
        DoubleArray(base.size) { base[it] + derivative[it] * scale }

    companion object {
        private const val G = 1.0
        private const val SOFTENING = 1e-10
        private const val MAX_INTERNAL_STEP = 0.001

        fun figureEight(): ThreeBodySimulation {
            val positions = doubleArrayOf(
                -0.97000436, 0.24308753,
                0.97000436, -0.24308753,
                0.0, 0.0,
            )
            val velocities = doubleArrayOf(
                0.466203685, 0.43236573,
                0.466203685, 0.43236573,
                -0.93240737, -0.86473146,
            )
            return ThreeBodySimulation(doubleArrayOf(1.0, 1.0, 1.0), positions, velocities)
        }
    }
}