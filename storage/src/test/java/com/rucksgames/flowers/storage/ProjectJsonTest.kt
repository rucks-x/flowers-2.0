package com.rucksgames.flowers.storage

import com.rucksgames.flowers.core.model.AspectRatio
import com.rucksgames.flowers.core.model.AudioClip
import com.rucksgames.flowers.core.model.FilterType
import com.rucksgames.flowers.core.model.Keyframe
import com.rucksgames.flowers.core.model.MediaType
import com.rucksgames.flowers.core.model.Project
import com.rucksgames.flowers.core.model.TextItem
import com.rucksgames.flowers.core.model.Transform
import com.rucksgames.flowers.core.model.Transition
import com.rucksgames.flowers.core.model.TransitionType
import com.rucksgames.flowers.core.model.VideoClip
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectJsonTest {
    @Test
    fun roundTrip() {
        val p = Project(
            id = "p1", name = "Meu vídeo", aspect = AspectRatio.R9_16, createdAt = 1, updatedAt = 2,
            clips = listOf(
                VideoClip(
                    id = "c1", uri = "content://x", type = MediaType.VIDEO, name = "x.mp4",
                    sourceDurationUs = 5_000_000L, width = 1920, height = 1080, trimStartUs = 1_000_000L,
                    speed = 1.5f, filter = FilterType.SEPIA,
                    keyframes = listOf(Keyframe(0, Transform(scale = 1.2f, rotation = 10f))),
                    transitionOut = Transition(TransitionType.ZOOM, 800_000L), proxyPath = "/cache/p.mp4",
                ),
            ),
            music = listOf(AudioClip("m1", "content://m", "musica", 9_000_000L, volume = 0.5f)),
            musicLoop = true,
            texts = listOf(TextItem("t1", "Olá", 0, 2_000_000L, color = 0xFFFF0000.toInt(), isSubtitle = true)),
        )
        assertEquals(p, ProjectJson.decode(ProjectJson.encode(p)))
    }
}
