package org.inputweave.core

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

sealed interface Resource {
    val id: String
    val dependencies: List<String>
    data class Style(val value: StyleCard) : Resource { override val id get() = value.id; override val dependencies get() = value.dependencies }
    data class Rules(val value: RulePack) : Resource { override val id get() = value.id; override val dependencies get() = value.dependencies }
    data class Trigger(val value: TriggerConfig) : Resource { override val id get() = value.id; override val dependencies get() = value.dependencies }
    data class Flow(val value: Workflow) : Resource { override val id get() = value.id; override val dependencies get() = value.dependencies }
}

fun Resource.references(): List<String> = dependencies + when (this) {
    is Resource.Flow -> value.steps.map { it.resourceId } + listOfNotNull(value.triggerId)
    else -> emptyList()
}

object ResourceCodec {
    val json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = false; isLenient = false }
    fun decode(text: String): Resource {
        require(text.toByteArray().size <= 1_048_576) { "Resource exceeds 1 MiB" }
        val obj = json.parseToJsonElement(text).jsonObject
        require(obj["schemaVersion"]?.jsonPrimitive?.int == SCHEMA_VERSION) { "Unsupported schemaVersion" }
        val resource = when (obj["kind"]?.jsonPrimitive?.content) {
            "style" -> Resource.Style(json.decodeFromJsonElement<StyleCard>(obj))
            "rule" -> Resource.Rules(json.decodeFromJsonElement<RulePack>(obj))
            "trigger" -> Resource.Trigger(json.decodeFromJsonElement<TriggerConfig>(obj))
            "workflow" -> Resource.Flow(json.decodeFromJsonElement<Workflow>(obj))
            else -> error("Unknown resource kind")
        }
        require(resource.id.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9_.-]{0,79}"))) { "Invalid resource ID" }
        require(resource.dependencies.size <= 32 && resource.id !in resource.dependencies)
        when (resource) {
            is Resource.Rules -> { require(resource.value.rules.map { it.id }.distinct().size == resource.value.rules.size); RuleEngine(resource.value) }
            is Resource.Style -> {
                require(resource.value.name.isNotBlank() && resource.value.systemPrompt.length in 1..32_768)
                require(resource.value.examples.size <= 32)
                require(resource.value.examples.sumOf { it.input.length + it.output.length } <= 32_768) { "Examples exceed 32K characters" }
                validate(resource.value.generation)
            }
            is Resource.Trigger -> require(resource.value.debounceMs in 200..10_000 && resource.value.conditions.size in 1..16)
            is Resource.Flow -> require(resource.value.steps.size in 1..12)
        }
        return resource
    }
    fun encode(resource: Resource): String = when (resource) {
        is Resource.Style -> json.encodeToString(resource.value)
        is Resource.Rules -> json.encodeToString(resource.value)
        is Resource.Trigger -> json.encodeToString(resource.value)
        is Resource.Flow -> json.encodeToString(resource.value)
    }
    fun validate(g: Generation) { require(g.temperature in 0.0..2.0 && g.topP > 0.0 && g.topP <= 1.0 && g.maxTokens in 1..32_768) }
    fun validateDependencies(resources: Collection<Resource>, roots: Collection<String> = resources.map { it.id }) {
        val all = resources.associateBy { it.id }
        val visiting = mutableSetOf<String>(); val visited = mutableSetOf<String>()
        fun visit(id: String) {
            if (id in visited) return
            require(visiting.add(id)) { "Cyclic resource dependency: $id" }
            val resource = requireNotNull(all[id]) { "Missing dependency: $id" }
            if (resource is Resource.Flow) {
                resource.value.steps.forEach { step ->
                    val target = all[step.resourceId]
                    require((step.type == StepType.RULE && target is Resource.Rules) || (step.type == StepType.AI && target is Resource.Style)) { "Missing or incompatible workflow step: ${step.resourceId}" }
                }
                resource.value.triggerId?.let { require(all[it] is Resource.Trigger) { "Missing or incompatible trigger: $it" } }
            }
            resource.references().forEach(::visit)
            visiting.remove(id); visited.add(id)
        }
        roots.forEach(::visit)
    }
}
