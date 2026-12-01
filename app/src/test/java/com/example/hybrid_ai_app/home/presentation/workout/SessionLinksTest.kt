package com.example.hybrid_ai_app.home.presentation.workout

import com.example.hybrid_ai_app.testing.activeRun
import com.example.hybrid_ai_app.testing.workoutSession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionLinksTest {

    @After
    fun tearDown() = SessionLinks.consume()

    @Test
    fun `every route the notifications build is allowed`() {
        // Arrange
        val routes = listOf(
            SessionLinks.routeFor(workoutSession()),
            SessionLinks.routeFor(workoutSession().copy(isExtra = true)),
            SessionLinks.routeFor(activeRun(weekNumber = 12, dayIndex = 6)),
            SessionLinks.routeFor(activeRun(isExtra = true)),
        )

        // Act & Assert
        routes.forEach { assertTrue(it, SessionLinks.isAllowedRoute(it)) }
    }

    @Test
    fun `any other route is rejected`() {
        // Arrange
        val routes = listOf(
            "settings",
            "workout_edit/1",
            "workout_execution/1/9",
            "workout_execution/1000/1",
            "extra_workout/x",
            "",
            "workout_execution/1/2?x=1",
        )

        // Act & Assert
        routes.forEach { assertFalse(it, SessionLinks.isAllowedRoute(it)) }
    }

    @Test
    fun `opening a rejected route leaves nothing pending`() {
        // Arrange, Act
        SessionLinks.open("settings")

        // Assert
        assertNull(SessionLinks.pending.value)
    }

    @Test
    fun `opening an allowed route records it until it is consumed`() {
        // Arrange
        val route = SessionLinks.routeFor(activeRun())

        // Act
        SessionLinks.open(route)

        // Assert
        assertEquals(route, SessionLinks.pending.value)
    }
}
