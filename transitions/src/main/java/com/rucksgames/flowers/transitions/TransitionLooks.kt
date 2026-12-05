package com.rucksgames.flowers.transitions

import com.rucksgames.flowers.core.anim.FrameEval
import com.rucksgames.flowers.core.anim.FrameMod
import com.rucksgames.flowers.core.model.TransitionType
import com.rucksgames.flowers.core.timeline.TransitionState

/** Catálogo de transições (a aparência de cada uma está em FrameEval.applyTransition). */
object TransitionLooks {
    val all: List<TransitionType> = TransitionType.entries

    fun modFor(state: TransitionState?): FrameMod = FrameMod().also { FrameEval.applyTransition(state, it) }
}
