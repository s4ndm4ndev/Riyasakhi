package com.rhythmcoders.riyasakhi.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class DocStatus { VALID, EXPIRING, EXPIRED }

object DocumentStatusCalculator {
    /** Same as the earliest reminder (30 days before expiry). */
    val EXPIRING_DAYS: Int = ReminderDefaults.DOC_THRESHOLDS.max()

    /** Negative once the document has expired. */
    fun daysLeft(expiry: LocalDate, today: LocalDate): Int = ChronoUnit.DAYS.between(today, expiry).toInt()

    fun of(daysLeft: Int): DocStatus = when {
        daysLeft < 0 -> DocStatus.EXPIRED
        daysLeft <= EXPIRING_DAYS -> DocStatus.EXPIRING
        else -> DocStatus.VALID
    }
}

object PhotoScaling {
    /** Photos are saved no larger than this on the long edge, to keep backups small. */
    const val MAX_EDGE = 1600

    /** Largest power-of-two sample size that still leaves the image at least [maxEdge] on its long edge. */
    fun sampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        val longEdge = maxOf(width, height)
        while (longEdge / (sample * 2) >= maxEdge) sample *= 2
        return sample
    }

    /** Final size: unchanged if already small enough, else scaled so the long edge equals [maxEdge]. */
    fun scaledSize(width: Int, height: Int, maxEdge: Int): Pair<Int, Int> {
        val longEdge = maxOf(width, height)
        if (longEdge <= maxEdge) return width to height
        val factor = maxEdge.toDouble() / longEdge
        return maxOf(1, Math.round(width * factor).toInt()) to maxOf(1, Math.round(height * factor).toInt())
    }
}

object PhotoLimits {
    const val FREE_PER_DOCUMENT = 1

    fun canAddMore(currentCount: Int, isPro: Boolean): Boolean = isPro || currentCount < FREE_PER_DOCUMENT
}
