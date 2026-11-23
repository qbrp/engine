local context = ...
for _, kind in ipairs({ "chat_pipeline", "chat_pipelines", "progression_animations", "phase", "custom_kind" }) do
    context.reports:report {
        severity = "error",
        phase = "compilation",
        message = "Diagnostic " .. kind,
        target = { kind = kind, local_id = kind },
    }
end
return { namespaces = {} }
