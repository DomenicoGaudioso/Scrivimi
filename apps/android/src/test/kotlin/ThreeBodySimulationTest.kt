package io.github.domenicogaudioso.mychat.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ThreeBodySimulationTest {
    @Test
    fun figureEightReturnsNearItsStartingConfigurationAfterOnePeriod() {
        val simulation = ThreeBodySimulation.figureEight()
        val initial = simulation.bodies.map { it.position }

        simulation.advance(6.32591398)

        simulation.bodies.forEachIndexed { index, body ->
            assertEquals(initial[index].x, body.position.x, 0.03)
            assertEquals(initial[index].y, body.position.y, 0.03)
        }
    }

    @Test
    fun totalEnergyRemainsStableDuringTheChoreography() {
        val simulation = ThreeBodySimulation.figureEight()
        val initialEnergy = simulation.totalEnergy()

        simulation.advance(6.32591398)

        val energyDrift = abs(simulation.totalEnergy() - initialEnergy) / abs(initialEnergy)
        assertTrue("Energy drift was $energyDrift", energyDrift < 0.001)
    }

    @Test
    fun centerOfMassStaysAtTheOrigin() {
        val simulation = ThreeBodySimulation.figureEight()
        simulation.advance(3.0)

        val center = simulation.centerOfMass()
        assertTrue(abs(center.x) < 1e-6)
        assertTrue(abs(center.y) < 1e-6)
    }
}