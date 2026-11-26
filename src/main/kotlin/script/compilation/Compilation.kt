package org.lain.engine.script.compilation

import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.ComponentType
import org.lain.engine.script.*
import org.lain.engine.util.Timestamp
import org.slf4j.event.Level
import java.io.File

data class CompilationContext(
    val settings: BuildCompilationSettings,
    val exceptions: CompilationReportBuilder = CompilationReportBuilder(),
)

class CompilationFailedException(
    val report: CompilationReport,
    override val message: String = "При компиляции ресурсов возникло ${report.errors.size} ошибок"
) : Exception() {
    fun log() {
        val level = when(report.hasErrors) {
            true -> Level.ERROR
            false -> Level.WARN
        }
        ScriptEngine.LOGGER.atLevel(level).log(
            "Во время компиляции возникло {} ошибок и {} предупреждений",
            report.errors.size,
            report.warnings.size
        )
        report.logTo(ScriptEngine.LOGGER)
    }
}

data class BuildCompilationSettings(
    val scriptEngine: ScriptEngine,
    val moduleManager: ModuleManager,
    val compilationManifestFile: File,
    val writeCompilationManifest: Boolean,
    val callbackTypes: List<CallbackType<*, *>> = CallbackType.typeList,
)

fun <T : Component> ComponentType(engineId: EngineId): ComponentType<T> =
    ComponentType(engineId.full)

fun compileBuild(settings: BuildCompilationSettings) = with(CompilationContext(settings)) {
    val start = Timestamp()
    val scriptEngine = settings.scriptEngine
    var manifestBuildDraft: BuildDraft? = null
    var manifestLinkedNamespaces: Map<NamespaceId, Namespace> = emptyMap()

    val outcome = try {
        val buildDraft = scriptEngine.compileBuildDraft()
            .also {
                manifestBuildDraft = it
                it.validateNamespaces()
            }

        val linkedNamespaces = buildDraft.linkedNamespaces()
            .also { manifestLinkedNamespaces = it }

        val phases = buildDraft.phases.link(linkedNamespaces)

        val report = exceptions.build()
        if (report.hasErrors) {
            CompilationOutcome.Failure(report)
        } else {
            CompilationOutcome.Success(
                Build(
                    namespaces = CompiledNamespaces(linkedNamespaces),
                    callbacks = Callbacks(buildDraft.callbacks),
                    phases = phases,
                    inventoryTab = buildDraft.inventoryTab,
                    time = start.timeElapsed(),
                ),
                report
            )
        }
    } catch (_: CompilationAbortException) {
        CompilationOutcome.Failure(exceptions.build())
    }

    if (settings.writeCompilationManifest) {
        writeCompilationManifest(
            outcome,
            settings,
            manifestBuildDraft,
            manifestLinkedNamespaces,
        )
    }

    outcome
}

private fun writeCompilationManifest(
    outcome: CompilationOutcome,
    settings: BuildCompilationSettings,
    buildDraft: BuildDraft?,
    linkedNamespaces: Map<NamespaceId, Namespace>,
) {
    val file = settings.compilationManifestFile
    runCatching {
        compilationManifestOf(
            outcome,
            buildDraft,
            settings.moduleManager.modules,
            linkedNamespaces,
        ).writeTo(file)
    }.onSuccess {
        ScriptEngine.LOGGER.info("Манифест компиляции сохранен в {}", file.path)
    }.onFailure { exception ->
        ScriptEngine.LOGGER.warn(
            "Не удалось сохранить манифест компиляции в ${file.path}",
            exception,
        )
    }
}