package com.example.script

import com.example.model.CameraPreset
import com.example.model.CameraTransitionType
import com.example.model.StoryProject
import com.example.model.TimelineEvent
import com.example.model.TrackType

data class MultiShotCue(
    val startTimeSec: Float,
    val endTimeSec: Float,
    val cameraPreset: CameraPreset,
    val targetCharacterName: String?,
    val transition: CameraTransitionType,
    val isReactionCutaway: Boolean = false,
    val label: String
)

/**
 * 100% Offline Multi-Shot Auto-Director:
 * Generates automatic cinematic camera pacing between dialogue lines:
 * - Wide establishing shot on scene start / entrances
 * - Speaker-tracking close-up on the active speaker
 * - Over-the-shoulder alternate framing on back-to-back replies
 * - Preset reaction cutaways on long lines (> 3.2s) so listening actors visibly react
 * - Smooth Cut, Cross-Fade, or Whip-Pan transition tags
 */
object MultiShotDirector {

    const val LONG_LINE_CUTAWAY_THRESHOLD_SEC = 3.2f

    fun generateCameraPlan(
        project: StoryProject,
        preferredTransition: CameraTransitionType = CameraTransitionType.CROSS_FADE,
        includeReactionCutaways: Boolean = true
    ): List<MultiShotCue> {
        val dialogueLines = project.timelineEvents
            .filter { it.trackType == TrackType.DIALOGUE || it.trackType == TrackType.SUBTITLE }
            .sortedBy { it.startTimeSec }
            .distinctBy { "${it.startTimeSec}_${it.characterName}" }

        if (dialogueLines.isEmpty()) {
            return listOf(
                MultiShotCue(
                    startTimeSec = 0f,
                    endTimeSec = project.totalDurationSec.coerceAtLeast(3f),
                    cameraPreset = CameraPreset.WIDE,
                    targetCharacterName = project.characters.firstOrNull()?.name,
                    transition = CameraTransitionType.CUT,
                    label = "Wide Establishing"
                )
            )
        }

        val cues = mutableListOf<MultiShotCue>()
        val firstStart = dialogueLines.first().startTimeSec
        if (firstStart > 0.35f) {
            cues += MultiShotCue(
                startTimeSec = 0f,
                endTimeSec = firstStart,
                cameraPreset = CameraPreset.WIDE,
                targetCharacterName = dialogueLines.first().characterName,
                transition = CameraTransitionType.CUT,
                label = "Establishing Wide"
            )
        }

        var prevSpeaker: String? = null
        val allNames = project.characters.map { it.name }.filter { it.isNotBlank() }

        for ((index, line) in dialogueLines.withIndex()) {
            val speaker = line.characterName?.takeIf { it.isNotBlank() }
            val duration = (line.endTimeSec - line.startTimeSec).coerceAtLeast(0.4f)
            val isReply = prevSpeaker != null && speaker != null && !speaker.equals(prevSpeaker, ignoreCase = true)

            val mainPreset = when {
                index == 0 -> CameraPreset.WIDE
                isReply -> CameraPreset.OVER_THE_SHOULDER
                else -> CameraPreset.CLOSE_UP
            }
            val transition = when {
                index == 0 -> CameraTransitionType.CUT
                isReply && preferredTransition == CameraTransitionType.WHIP_PAN -> CameraTransitionType.WHIP_PAN
                else -> preferredTransition
            }

            if (includeReactionCutaways && duration >= LONG_LINE_CUTAWAY_THRESHOLD_SEC && allNames.size >= 2) {
                val listener = allNames.firstOrNull { !it.equals(speaker, ignoreCase = true) }
                val midStart = line.startTimeSec + duration * 0.55f
                val midEnd = (line.startTimeSec + duration * 0.80f).coerceAtMost(line.endTimeSec)
                cues += MultiShotCue(
                    startTimeSec = line.startTimeSec,
                    endTimeSec = midStart,
                    cameraPreset = mainPreset,
                    targetCharacterName = speaker,
                    transition = transition,
                    label = "${mainPreset.displayName}: ${speaker ?: "Scene"}"
                )
                cues += MultiShotCue(
                    startTimeSec = midStart,
                    endTimeSec = midEnd,
                    cameraPreset = CameraPreset.CLOSE_UP,
                    targetCharacterName = listener,
                    transition = CameraTransitionType.CUT,
                    isReactionCutaway = true,
                    label = "Reaction: ${listener ?: "Listener"}"
                )
                if (midEnd < line.endTimeSec - 0.1f) {
                    cues += MultiShotCue(
                        startTimeSec = midEnd,
                        endTimeSec = line.endTimeSec,
                        cameraPreset = CameraPreset.CLOSE_UP,
                        targetCharacterName = speaker,
                        transition = CameraTransitionType.CUT,
                        label = "Back to ${speaker ?: "Speaker"}"
                    )
                }
            } else {
                cues += MultiShotCue(
                    startTimeSec = line.startTimeSec,
                    endTimeSec = line.endTimeSec,
                    cameraPreset = mainPreset,
                    targetCharacterName = speaker,
                    transition = transition,
                    label = "${mainPreset.displayName}: ${speaker ?: "Scene"}"
                )
            }
            prevSpeaker = speaker
        }
        return cues
    }

    /**
     * Converts generated [MultiShotCue]s into camera [TimelineEvent]s ready to insert into a project.
     */
    fun toCameraTimelineEvents(cues: List<MultiShotCue>): List<TimelineEvent> {
        return cues.map { cue ->
            TimelineEvent(
                trackType = TrackType.CAMERA,
                label = cue.label,
                startTimeSec = cue.startTimeSec,
                durationSec = (cue.endTimeSec - cue.startTimeSec).coerceAtLeast(0.25f),
                characterName = cue.targetCharacterName,
                cameraPreset = cue.cameraPreset
            )
        }
    }

    /**
     * Evaluates visual transition progress (0f..1f) at [timeSec] for smooth
     * cross-fade opacity dips or whip-pan horizontal smear.
     */
    fun transitionAlpha(transition: CameraTransitionType, localShotTimeSec: Float): Float {
        return when (transition) {
            CameraTransitionType.CUT -> 1f
            CameraTransitionType.CROSS_FADE -> (localShotTimeSec / 0.28f).coerceIn(0f, 1f)
            CameraTransitionType.WHIP_PAN -> (localShotTimeSec / 0.16f).coerceIn(0f, 1f)
        }
    }
}
