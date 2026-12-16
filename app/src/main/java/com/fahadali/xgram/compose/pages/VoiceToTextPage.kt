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
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.Intents

/** Voice to text: the engine that turns voice messages into text, and Gemini's key and model. */
@Composable
fun VoiceToTextPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramSpeechTitle)) {
    val settings = XgramSettings.instance()
    val engine = settings.speechEngine()
    val key = settings.geminiKey()
    val model = settings.speechGeminiModel()

    header(R.string.XgramSpeechHeaderEngine)
    group {
      value(R.id.btn_xgramSpeechEngine, s(R.string.XgramSpeechEngine), speechEngineName(engine)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramSpeechEngine),
            options = ENGINES.map { speechEngineName(it) to it },
            subtitles = ENGINES.map { s(speechEngineInfo(it)) },
            selected = engine
          ) { picked ->
            settings.setSpeechEngine(picked)
          }
        )
      }
      switch(R.id.btn_xgramLiveCaptions, s(R.string.XgramLiveCaptions), s(R.string.XgramLiveCaptionsSub), checked = settings.liveCaptions()) {
        settings.setLiveCaptions(it)
      }
    }
    description(s(speechEngineInfo(engine)) + if (engine == XgramSettings.SPEECH_GEMINI && key.isEmpty()) "\n\n" + s(R.string.XgramSpeechGeminiNoKey) else "", "engineInfo")

    header(R.string.XgramSpeechGemini)
    group {
      value(R.id.btn_xgramSpeechGeminiKey, s(R.string.XgramSpeechGeminiKey), if (key.isEmpty()) s(R.string.XgramSpeechGeminiKeyNone) else speechKeyMasked(key)) {
        host.prompt(PromptSpec(title = s(R.string.XgramSpeechGeminiKey), hint = s(R.string.XgramSpeechGeminiKeyHint), initial = key) { text ->
          settings.setGeminiKey(text)
        })
      }
      value(R.id.btn_xgramSpeechGeminiModel, s(R.string.XgramSpeechGeminiModel), speechModelName(model)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramSpeechGeminiModel),
            options = MODELS.map { speechModelName(it) to it },
            subtitles = MODELS.map { s(modelInfo(it)) },
            selected = model
          ) { picked ->
            settings.setSpeechGeminiModel(picked)
          }
        )
      }
      link(R.id.btn_xgramSpeechGeminiGetKey, s(R.string.XgramSpeechGeminiGetKey), "aistudio.google.com/apikey") {
        Intents.openLink("https://aistudio.google.com/apikey")
      }
      if (key.isNotEmpty()) {
        action(R.id.btn_xgramSpeechGeminiRemove, s(R.string.XgramSpeechGeminiRemove), destructive = true) {
          host.confirm(ConfirmSpec(text = s(R.string.XgramSpeechGeminiRemoveInfo), confirm = s(R.string.XgramSpeechGeminiRemove), destructive = true) {
            settings.setGeminiKey("")
          })
        }
      }
    }
    description(R.string.XgramSpeechGeminiInfo)
  }
}

private val ENGINES = listOf(XgramSettings.SPEECH_AUTO, XgramSettings.SPEECH_TELEGRAM, XgramSettings.SPEECH_PHONE, XgramSettings.SPEECH_GEMINI)
private val MODELS = listOf(XgramSettings.GEMINI_FLASH_LITE, XgramSettings.GEMINI_FLASH, XgramSettings.GEMINI_PRO)

fun speechEngineName(engine: Int): String = s(
  when (engine) {
    XgramSettings.SPEECH_TELEGRAM -> R.string.XgramSpeechTelegram
    XgramSettings.SPEECH_PHONE -> R.string.XgramSpeechPhone
    XgramSettings.SPEECH_GEMINI -> R.string.XgramSpeechGemini
    else -> R.string.XgramSpeechAuto
  }
)

fun speechEngineInfo(engine: Int): Int = when (engine) {
  XgramSettings.SPEECH_TELEGRAM -> R.string.XgramSpeechTelegramInfo
  XgramSettings.SPEECH_PHONE -> R.string.XgramSpeechPhoneInfo
  XgramSettings.SPEECH_GEMINI -> R.string.XgramSpeechGeminiEngineInfo
  else -> R.string.XgramSpeechAutoInfo
}

fun speechModelName(model: String): String = when (model) {
  XgramSettings.GEMINI_FLASH_LITE -> s(R.string.XgramSpeechModelLite)
  XgramSettings.GEMINI_FLASH -> s(R.string.XgramSpeechModelFlash)
  XgramSettings.GEMINI_PRO -> s(R.string.XgramSpeechModelPro)
  else -> model
}

private fun modelInfo(model: String): Int = when (model) {
  XgramSettings.GEMINI_FLASH_LITE -> R.string.XgramSpeechModelLiteInfo
  XgramSettings.GEMINI_PRO -> R.string.XgramSpeechModelProInfo
  else -> R.string.XgramSpeechModelFlashInfo
}

/** The key's start and end only, so it can be recognized without showing it. */
fun speechKeyMasked(key: String): String = if (key.length <= 10) "••••" else key.take(4) + "••••" + key.takeLast(4)
