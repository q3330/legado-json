package io.legado.app.ui.config

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.help.pet.PetChoice
import io.legado.app.R
import io.legado.app.help.ai.AiChatEntryStyle
import io.legado.app.ui.design.components.compose.NgSettingsGroup
import io.legado.app.ui.design.components.compose.NgSettingsIcon
import io.legado.app.ui.design.components.compose.NgSettingsItem

internal data class AiConfigMenuScreenState(
    val providerSummary: String = "",
    val localModelSummary: String = "",
    val skillSummary: String = "",
    val chatEntryStyle: AiChatEntryStyle = AiChatEntryStyle.NONE,
    val installedPets: List<PetChoice> = emptyList(),
    val purifySummary: String = "",
    val assistantSummary: String = "",
    val readAloudSummary: String = "",
    val translateSummary: String = "",
)

@Composable
internal fun AiConfigMenuScreen(
    state: AiConfigMenuScreenState,
    onOpenPage: (String) -> Unit,
    onManagePets: () -> Unit,
) {
    val selectedPet = state.installedPets.firstOrNull { it.id == state.chatEntryStyle.id }
    val builtinTitle = stringResource(
        if (state.chatEntryStyle == AiChatEntryStyle.NONE) R.string.ai_chat_entry_none else R.string.ai_chat_entry_button
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp)
    ) {
        NgSettingsGroup {
            AiConfigMenuEntry(
                title = stringResource(R.string.ai_provider_menu),
                summary = state.providerSummary,
                iconRes = R.drawable.ic_cfg_web,
                onClick = { onOpenPage(AiConfigFragment.PAGE_PROVIDERS) }
            )
            AiConfigMenuEntry(
                title = "本地模型",
                summary = state.localModelSummary,
                iconRes = R.drawable.ic_ai,
                onClick = { onOpenPage(AiConfigFragment.PAGE_LOCAL_MODELS) }
            )
            AiConfigMenuEntry(
                title = stringResource(R.string.ai_prompt_menu),
                summary = state.skillSummary,
                iconRes = R.drawable.ic_ai_skill_puzzle,
                onClick = { onOpenPage(AiConfigFragment.PAGE_PROMPTS) }
            )
            AiConfigMenuEntry(
                title = stringResource(R.string.ai_chat_entry_menu),
                summary = selectedPet?.name ?: builtinTitle,
                iconRes = R.drawable.ic_ai_setting,
                onClick = onManagePets
            )
            AiConfigMenuEntry(
                title = stringResource(R.string.ai_purify),
                summary = state.purifySummary,
                iconRes = R.drawable.ic_ai_purify,
                onClick = { onOpenPage(AiConfigFragment.PAGE_PURIFY) }
            )
            AiConfigMenuEntry(
                title = stringResource(R.string.ai_assistant),
                summary = state.assistantSummary,
                iconRes = R.drawable.ic_ai_chat_suggestion,
                onClick = { onOpenPage(AiConfigFragment.PAGE_ASSISTANT) }
            )
            AiConfigMenuEntry(
                title = stringResource(R.string.ai_read_aloud),
                summary = state.readAloudSummary,
                iconRes = R.drawable.ic_ai_capability_tts,
                onClick = { onOpenPage(AiConfigFragment.PAGE_READ_ALOUD) }
            )
            AiConfigMenuEntry(
                title = "AI翻译",
                summary = state.translateSummary,
                iconRes = R.drawable.ic_translate,
                onClick = { onOpenPage(AiConfigFragment.PAGE_TRANSLATE) }
            )
        }
    }
}

@Composable
private fun AiConfigMenuEntry(
    title: String,
    summary: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit
) {
    NgSettingsItem(
        title = title,
        summary = summary,
        onClick = onClick,
        trailingSpacing = 0.dp,
        leading = {
            NgSettingsIcon(
                painter = painterResource(iconRes),
                contentDescription = null
            )
        }
    )
}
