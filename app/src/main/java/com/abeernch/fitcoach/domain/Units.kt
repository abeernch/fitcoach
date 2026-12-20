package com.abeernch.fitcoach.domain

import java.util.Locale
import kotlin.math.roundToInt

/** Everything is stored in kg and cm. These convert only for showing and typing. */
object Units {
    const val LB_PER_KG = 2.2046226218
    const val CM_PER_IN = 2.54

    fun kgToDisplay(kg: Double, metric: Boolean) = if (metric) kg else kg * LB_PER_KG
    fun displayToKg(v: Double, metric: Boolean) = if (metric) v else v / LB_PER_KG
    fun cmToDisplay(cm: Double, metric: Boolean) = if (metric) cm else cm / CM_PER_IN
    fun displayToCm(v: Double, metric: Boolean) = if (metric) v else v * CM_PER_IN

    fun weightUnit(metric: Boolean) = if (metric) "kg" else "lb"
    fun lengthUnit(metric: Boolean) = if (metric) "cm" else "in"

    fun weight(kg: Double, metric: Boolean, decimals: Int = 1): String =
        "%.${decimals}f %s".format(Locale.US, kgToDisplay(kg, metric), weightUnit(metric))

    fun length(cm: Double, metric: Boolean): String =
        "%.1f %s".format(Locale.US, cmToDisplay(cm, metric), lengthUnit(metric))

    /** Reads a number typed by a person: accepts a comma as the decimal mark, ignores spaces. */
    fun parse(text: String): Double? = text.trim().replace(",", ".").replace(" ", "").toDoubleOrNull()

    fun thousands(n: Int): String = "%,d".format(Locale.US, n)

    fun round1(v: Double): String = "%.1f".format(Locale.US, v)

    fun heightLabel(cm: Double, metric: Boolean): String {
        if (metric) return "${cm.roundToInt()} cm"
        val totalIn = (cm / CM_PER_IN).roundToInt()
        return "${totalIn / 12}′ ${totalIn % 12}″"
    }
}
