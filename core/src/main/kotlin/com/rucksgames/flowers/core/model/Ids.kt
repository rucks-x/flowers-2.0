package com.rucksgames.flowers.core.model

import java.util.UUID

object Ids {
    fun new(): String = UUID.randomUUID().toString()
}
