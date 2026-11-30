package io.legado.app.help.ai

import io.legado.app.help.translate.LocalHyMtModelManager
import io.legado.app.help.translate.LocalHyMtTranslator

class LocalGgufAiProvider : AiProvider {

    override suspend fun listModels(setting: AiProviderSetting): List<AiModel> {
        return LocalHyMtModelManager.installedModels().map { spec ->
            val abilities = buildList {
                if (spec.effectiveSupportsTools()) add(AiModelAbility.TOOL)
                if (spec.effectiveSupportsReasoning()) add(AiModelAbility.REASONING)
            }
            AiModel(
                id = spec.id,
                name = spec.name,
                type = AiModelType.CHAT,
                inputModalities = listOf(AiModelModality.TEXT),
                outputModalities = listOf(AiModelModality.TEXT),
                abilities = abilities,
            )
        }
    }

    override suspend fun generateText(
        setting: AiProviderSetting,
        messages: List<AiMessage>,
        params: AiTextParams,
    ): AiTextResult {
        val modelId = setting.model.trim()
        val turnMessages = messages.map { msg ->
            LocalHyMtTranslator.LocalChatTurnMessage(
                role = when (msg.role) {
                    AiMessage.Role.SYSTEM -> "system"
                    AiMessage.Role.ASSISTANT -> "assistant"
                    AiMessage.Role.USER -> "user"
                },
                content = msg.content,
            )
        }
        val out = LocalHyMtTranslator.generateStructuredChat(
            modelId = modelId,
            messages = turnMessages,
            toolsSystemAppendix = "",
            params = params,
            defaultEnableThinking = false,
        )
        return AiTextResult(
            content = out.content,
            reasoning = out.reasoning,
            model = modelId,
            finishReason = "stop",
        )
    }
}
