/*
 * This file is a part of XGram, a fork of Telegram X
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.fahadali.xgram.compose.pages

import androidx.compose.runtime.Composable
import com.fahadali.xgram.XgramComposeBridge
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramTranslateTargetController
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.translate.XgramTranslator
import org.thunderdog.challegram.R
import org.thunderdog.challegram.ui.SettingsLanguageTranslateController

/**
 * Translation: the service (and Telegram X's page for the style and languages), auto-translate and its language,
 * Translate in the message menu.
 */
@Composable
fun TranslationPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramTranslation)) {
    val settings = XgramSettings.instance()
    val provider = settings.translateProvider()
    // Worked out once per build of the page, not while rows are drawn.
    val styleName = s(XgramComposeBridge.translateStyleName())

    header(R.string.XgramHeaderService)
    group {
      value(R.id.btn_xgramTrProvider, s(R.string.XgramTrProvider), XgramTranslator.name(provider)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramTrProvider),
            options = XgramTranslator.PROVIDERS.map { XgramTranslator.name(it) to it },
            selected = provider
          ) { picked ->
            pickProvider(host, settings, picked)
          }
        )
      }
      // Only a third-party service can fail over to Telegram.
      val fallbackReason = XgramSettingDeps.translateFallbackReason()
      switch(
        R.id.btn_xgramTrFallback, s(R.string.XgramTrFallback),
        s(if (fallbackReason != 0) fallbackReason else R.string.XgramTrFallbackSub),
        checked = settings.translateFallback(), enabled = fallbackReason == 0
      ) {
        settings.setTranslateFallback(it)
      }
      // The chosen AI or keyed service's key, model and address (the same rows as the classic page)
      when (provider) {
        XgramTranslator.PROVIDER_GEMINI -> {
          val key = settings.geminiKey()
          value(R.id.btn_xgramTrKey, s(R.string.XgramTrKey), if (key.isEmpty()) s(R.string.XgramTrKeyNone) else speechKeyMasked(key)) {
            host.prompt(PromptSpec(title = s(R.string.XgramSpeechGeminiKey), hint = s(R.string.XgramSpeechGeminiKeyHint), initial = key) { text ->
              settings.setGeminiKey(text)
            })
          }
          value(R.id.btn_xgramTrModel, s(R.string.XgramTrModel), speechModelName(settings.translateGeminiModel())) {
            host.choose(
              ChoiceSpec(
                title = s(R.string.XgramTrModel),
                options = TRANSLATE_GEMINI_MODELS.map { speechModelName(it) to it },
                subtitles = TRANSLATE_GEMINI_MODELS.map { s(translateGeminiModelInfo(it)) },
                selected = settings.translateGeminiModel()
              ) { settings.setTranslateGeminiModel(it) }
            )
          }
        }
        XgramTranslator.PROVIDER_AI -> {
          val url = settings.translateAiUrl()
          val key = settings.translateAiKey()
          val model = settings.translateAiModel()
          value(R.id.btn_xgramTrAiUrl, s(R.string.XgramTrAiUrl), url) {
            host.prompt(PromptSpec(title = s(R.string.XgramTrAiUrl), hint = s(R.string.XgramTrAiUrlHint), initial = url) { text ->
              settings.setTranslateAiUrl(text)
            })
          }
          value(R.id.btn_xgramTrKey, s(R.string.XgramTrKey), if (key.isEmpty()) s(R.string.XgramTrKeyNone) else speechKeyMasked(key)) {
            host.prompt(PromptSpec(title = s(R.string.XgramTrKey), hint = s(R.string.XgramTrAiKeyHint), initial = key) { text ->
              settings.setTranslateAiKey(text)
            })
          }
          value(R.id.btn_xgramTrModel, s(R.string.XgramTrModel), model) {
            host.prompt(PromptSpec(title = s(R.string.XgramTrModel), hint = s(R.string.XgramTrAiModelHint), initial = model) { text ->
              settings.setTranslateAiModel(text)
            })
          }
        }
        XgramTranslator.PROVIDER_DEEPL -> {
          val key = settings.translateDeeplKey()
          value(R.id.btn_xgramTrKey, s(R.string.XgramTrKey), if (key.isEmpty()) s(R.string.XgramTrKeyNone) else speechKeyMasked(key)) {
            host.prompt(PromptSpec(title = s(R.string.XgramTrKey), hint = s(R.string.XgramTrDeeplKeyHint), initial = key) { text ->
              settings.setTranslateDeeplKey(text)
            })
          }
        }
      }
    }
    // Who translates: changes with the service.
    description(XgramTranslator.info(provider), "trProviderInfo")
    group {
      // Telegram X's translation page: the style (popup, inline, off) and Do not translate
      value(R.id.btn_xgramTrStyle, s(R.string.XgramTrStyle), styleName) {
        host.open(SettingsLanguageTranslateController(host.activity, host.tdlib))
      }
    }

    header(R.string.XgramHeaderAutoTranslate)
    group {
      value(R.id.btn_xgramTrTarget, s(R.string.XgramTrTarget), XgramTranslateTargetController.currentName()) {
        host.openPage(XgramPage.TRANSLATE_TARGET)
      }
      switch(R.id.btn_xgramTrAutoAll, s(R.string.XgramTrAutoAll), checked = settings.translateAutoAll()) {
        settings.setTranslateAutoAll(it)
      }
      switch(R.id.btn_xgramTrSuggest, s(R.string.XgramTrSuggest), s(R.string.XgramTrSuggestSub), checked = settings.translateSuggest()) {
        settings.setTranslateSuggest(it)
      }
    }
    description(R.string.XgramTrAutoAllInfo)

    header(R.string.XgramHeaderInMessageMenu)
    group {
      switch(R.id.btn_xgramTrAlways, s(R.string.XgramTrAlways), s(R.string.XgramTrAlwaysSub), checked = settings.translateAlways()) {
        settings.setTranslateAlways(it)
      }
    }
    description(R.string.XgramTrAlwaysInfo)
  }
}

/**
 * The same flow as XgramTranslateProviderPicker: a third-party service asks once, saying the text goes to it.
 * The sheet passes only a service other than the current one.
 */
private fun pickProvider(host: XgramComposeHost, settings: XgramSettings, provider: Int) {
  if (XgramTranslator.isThirdParty(provider) && !settings.translateNoticeShown(provider)) {
    host.confirm(
      ConfirmSpec(
        text = XgramTranslator.info(provider),
        confirm = s(R.string.XgramTrUse, XgramTranslator.name(provider))
      ) {
        settings.setTranslateNoticeShown(provider)
        settings.setTranslateProvider(provider)
      }
    )
  } else {
    settings.setTranslateProvider(provider)
  }
}

/** The Gemini models a translation can use: Flash Lite is quick and has the most free requests. */
val TRANSLATE_GEMINI_MODELS = listOf(XgramSettings.GEMINI_FLASH_LITE, XgramSettings.GEMINI_FLASH, XgramSettings.GEMINI_PRO)

fun translateGeminiModelInfo(model: String): Int = when (model) {
  XgramSettings.GEMINI_FLASH_LITE -> R.string.XgramSpeechModelLiteInfo
  XgramSettings.GEMINI_PRO -> R.string.XgramSpeechModelProInfo
  else -> R.string.XgramSpeechModelFlashInfo
}
