package com.example.data

import android.content.Context
import android.net.Uri
import com.example.audio.AudioStudioEngine
import com.example.data.local.ProjectEntity
import com.example.data.local.StudioDatabase
import com.example.model.StoryProject
import com.example.script.ScriptEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ProjectRepository(
    private val context: Context,
    private val audioEngine: AudioStudioEngine
) {
    private val dao = StudioDatabase.getInstance(context).projectDao()
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val projectAdapter = moshi.adapter(StoryProject::class.java).indent("  ")

    val allProjects: Flow<List<StoryProject>> = dao.observeAllProjects().map { entities ->
        entities.mapNotNull { entity ->
            runCatching { projectAdapter.fromJson(entity.projectJson) }.getOrNull()
        }
    }

    suspend fun initializeSampleProjectIfEmpty() = withContext(Dispatchers.IO) {
        val demoAudio = audioEngine.ensureDemoAudioAssets()
        if (dao.getProjectCount() == 0) {
            val rawSample = SampleProjectFactory.createTownSquareShowdown(demoAudio)
            val compiled = ScriptEngine.compile(rawSample.scriptText, rawSample.characters, rawSample.audioAssets)
            saveProject(rawSample.copy(timelineEvents = compiled.events))
        }
    }

    suspend fun saveProject(project: StoryProject): StoryProject = withContext(Dispatchers.IO) {
        val stamped = project.copy(updatedAt = System.currentTimeMillis())
        val json = projectAdapter.toJson(stamped)
        dao.upsertProject(
            ProjectEntity(
                id = stamped.id,
                name = stamped.name,
                description = stamped.description,
                environmentName = stamped.activeEnvironment.displayName,
                durationSec = stamped.totalDurationSec,
                resolutionLabel = stamped.exportSettings.resolution.aspectLabel,
                createdAt = stamped.createdAt,
                updatedAt = stamped.updatedAt,
                projectJson = json
            )
        )
        stamped
    }

    suspend fun getProject(id: String): StoryProject? = withContext(Dispatchers.IO) {
        dao.getProjectById(id)?.let { entity ->
            runCatching { projectAdapter.fromJson(entity.projectJson) }.getOrNull()
        }
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        dao.deleteProjectById(id)
    }

    suspend fun duplicateProject(project: StoryProject): StoryProject = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val copy = project.copy(
            id = UUID.randomUUID().toString(),
            name = "${project.name} (Copy)",
            createdAt = now,
            updatedAt = now
        )
        saveProject(copy)
    }

    suspend fun createFromTemplate(templateId: String): StoryProject = withContext(Dispatchers.IO) {
        val demoAudio = audioEngine.ensureDemoAudioAssets()
        val base = when (templateId) {
            "town_square" -> SampleProjectFactory.createTownSquareShowdown(demoAudio).copy(
                id = UUID.randomUUID().toString(),
                name = "Town Square Story"
            )
            "school" -> SampleProjectFactory.createSchoolStory(demoAudio)
            "police" -> SampleProjectFactory.createPoliceStationStory(demoAudio)
            else -> SampleProjectFactory.createBlankProject("New 3D Story")
        }
        val compiled = ScriptEngine.compile(base.scriptText, base.characters, base.audioAssets)
        saveProject(base.copy(timelineEvents = compiled.events))
    }

    suspend fun exportProjectBackupJson(project: StoryProject): File = withContext(Dispatchers.IO) {
        val backupsDir = File(context.filesDir, "backups").apply { mkdirs() }
        val safeName = project.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "project" }
        val file = File(backupsDir, "${safeName}_backup.story3d.json")
        file.writeText(projectAdapter.toJson(project))
        file
    }

    suspend fun importProjectFromUri(uri: Uri): Result<StoryProject> = withContext(Dispatchers.IO) {
        runCatching {
            val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not read backup file.")
            val parsed = projectAdapter.fromJson(json) ?: error("Invalid 3D Story Studio project JSON.")
            val now = System.currentTimeMillis()
            val imported = parsed.copy(
                id = UUID.randomUUID().toString(),
                name = "${parsed.name} (Imported)",
                updatedAt = now
            )
            saveProject(imported)
        }
    }
}
