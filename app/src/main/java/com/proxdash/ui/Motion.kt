package com.proxdash.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.proxdash.data.AnimationChoice
import com.proxdash.data.EffectsTier

data class MotionPolicy(val durationMs: Int)

fun motionPolicy(choice: AnimationChoice, tier: EffectsTier, systemEnabled: Boolean): MotionPolicy =
    MotionPolicy(when {
        !systemEnabled || choice == AnimationChoice.OFF || tier == EffectsTier.MINIMAL -> 0
        choice == AnimationChoice.REDUCED || tier == EffectsTier.REDUCED -> 120
        else -> 210
    })

val LocalMotionPolicy = staticCompositionLocalOf { MotionPolicy(0) }
