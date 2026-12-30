package com.myselfmanager.app.migration

/*
 * Portuguese text the workout code wrote before December 2026, when the app was in Portuguese:
 * your plan's name in workout-plans.json, kept only so that what older versions saved still reads.
 */

/** The name older versions gave your plan in workout-plans.json (Portuguese, before December 2026). */
private const val OLD_PLAN_NAME = "O meu plano"

/** Your plan's name as the app writes it now: the old Portuguese default becomes [current]. */
fun englishPlanName(name: String, current: String): String = if (name.trim() == OLD_PLAN_NAME) current else name
