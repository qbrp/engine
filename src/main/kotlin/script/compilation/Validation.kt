package org.lain.engine.script.compilation

import org.lain.engine.script.ContentType
import org.lain.engine.script.EngineId
import org.lain.engine.script.NamespaceId

fun CompilationReportBuilder.reportInvalidNamespace(
    namespaceId: NamespaceId,
    id: EngineId,
    kind: ContentType<*, *>?,
    kindName: String = kind?.alias ?: "other",
) {
    val invalidNamespace = id.namespace
    report(
        CompilationDiagnostic(
            CompilationDiagnosticSeverity.ERROR,
            "Указано неправильное пространство имён $invalidNamespace идентификатора $id",
            CompilationPhase.VALIDATION,
            target = CompilationDiagnosticTarget(
                kind,
                id.local,
                kindName,
            ),
            namespace = namespaceId
        )
    )
}

context(context: CompilationContext)
fun BuildDraft.validateNamespaces() {
    namespaces.forEach { (namespaceId, namespace) ->
        namespace.holders.forEach { holder ->
            holder.entries.keys
                .filterNot { it.engineId.namespace == namespaceId.value || it.engineId.namespace == "core" }
                .forEach { id ->
                    context.exceptions.reportInvalidNamespace(namespaceId, id.engineId, holder.type)
                }
        }
    }
}
