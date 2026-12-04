package com.cpuYteam.cpuycheapdeviceedition.system

import androidx.annotation.StringRes

/**
 * How much weight a verdict deserves.
 *
 * Both detectors in this package reason from circumstantial evidence rather than from a single
 * authoritative flag, so every verdict they return carries one of these alongside it.
 */
enum class Confidence { HIGH, MEDIUM, LOW }

/**
 * One property reading and what it tells us.
 *
 * The explanation is a string resource rather than a literal so the detectors can stay **pure
 * functions of a property map**: no Context, no Android framework, unit-testable against recorded
 * `getprop` output — and still translated. Assembling the text happens at the UI layer.
 */
data class Evidence(
    /** The property name, or a short description of the cross-check that produced this row. */
    val key: String,
    /** The value observed. */
    val value: String,
    @param:StringRes val explanation: Int,
)
