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
package com.fahadali.xgram.chats;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.data.TGMessageFile;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.util.HashSet;

import tgx.td.ChatId;
import tgx.td.Td;

/**
 * XGram: voice messages turned into text in their bubble, like official Telegram's "→A": a button at the end of the
 * waveform opens the transcript above the caption, and closes it again. The first open asks Telegram for it
 * (RecognizeSpeech: Premium, or Telegram's few free tries a week); the text then comes as the message's content update,
 * partial while it's being made. Without Premium and with no free tries left (or when Telegram refuses), Gemini makes
 * it with the user's own key (XgramGeminiSpeech), else the phone itself (XgramLocalSpeech), free and unlimited.
 * Settings › Messages › Voice to text can pin one engine instead.
 */
public final class XgramSpeech {
  private XgramSpeech () { }

  /** Messages whose transcript is open, as "chatId_messageId", for as long as the app runs. */
  private static final java.util.Set<String> opened = java.util.Collections.synchronizedSet(new HashSet<>()); // read while TDLib's thread builds messages

  /** Transcripts the phone made (or is making), by key: Text, Pending (partial) or Error (its message shown). */
  private static final java.util.Map<String, TdApi.SpeechRecognitionResult> local = new java.util.concurrent.ConcurrentHashMap<>();
  /** Open transcripts Telegram is making without Premium: the phone's fallback, should Telegram's answer be an error. */
  private static final java.util.Map<String, Runnable> fallbacks = new java.util.concurrent.ConcurrentHashMap<>();

  private static String key (long chatId, long messageId) {
    return chatId + "_" + messageId;
  }

  /** The button shows on a sent voice message that isn't view-once (with or without Premium). */
  public static boolean isAvailable (Tdlib tdlib, @Nullable TdApi.Message message) {
    return message != null && message.id > 0 && message.chatId != 0 && message.sendingState == null && message.schedulingState == null &&
      message.selfDestructType == null && !ChatId.isSecret(message.chatId);
  }

  /** Telegram's text when it has one, else the phone's, else Telegram's state. */
  private static @Nullable TdApi.SpeechRecognitionResult resultOf (String key, @Nullable TdApi.VoiceNote voice) {
    final TdApi.SpeechRecognitionResult telegram = voice != null ? voice.speechRecognitionResult : null;
    if (telegram instanceof TdApi.SpeechRecognitionResultText) {
      return telegram;
    }
    final TdApi.SpeechRecognitionResult phone = local.get(key);
    return phone != null ? phone : telegram;
  }

  // Live captions (Settings › Voice to text): a playing voice message's text opens and fills in as it's said. Telegram
  // gives no word times, so the words follow the playback's share of the length.

  private static final java.util.Map<String, Float> live = new java.util.concurrent.ConcurrentHashMap<>();

  private static int wordCount (String text) {
    int count = 0;
    boolean inWord = false;
    for (int i = 0; i < text.length(); i++) {
      final boolean space = Character.isWhitespace(text.charAt(i));
      if (!space && !inWord) {
        count++;
      }
      inWord = !space;
    }
    return count;
  }

  private static int shownWords (String text, float progress) {
    final int total = wordCount(text);
    return Math.max(1, Math.min(total, (int) Math.ceil(total * Math.max(0f, Math.min(1f, progress)))));
  }

  private static String liveCut (String text, float progress) {
    final int show = shownWords(text, progress);
    int count = 0;
    boolean inWord = false;
    for (int i = 0; i < text.length(); i++) {
      final boolean space = Character.isWhitespace(text.charAt(i));
      if (!space && !inWord) {
        count++;
        if (count == show + 1) {
          return text.substring(0, i).trim() + " …";
        }
      }
      inWord = !space;
    }
    return text;
  }

  /** The voice message started (true) or stopped (false) playing. */
  public static void onPlayState (TGMessage owner, @Nullable TdApi.Message message, @Nullable TdApi.VoiceNote voice, boolean playing) {
    if (message == null || voice == null) {
      return;
    }
    final String key = key(message.chatId, message.id);
    if (!playing) {
      if (live.remove(key) != null) {
        refresh(owner, message.id); // the whole text again
      }
      return;
    }
    if (!com.fahadali.xgram.XgramSettings.instance().liveCaptions() || !isAvailable(owner.tdlib(), message) || live.containsKey(key)) {
      return;
    }
    live.put(key, 0f);
    if (!isOpen(message.chatId, message.id)) {
      toggle(owner, message, voice); // asks for the text the first time
    } else {
      refresh(owner, message.id);
    }
  }

  public static void onPlayProgress (TGMessage owner, @Nullable TdApi.Message message, @Nullable TdApi.VoiceNote voice, float progress) {
    if (message == null || voice == null) {
      return;
    }
    final String key = key(message.chatId, message.id);
    final Float old = live.get(key);
    if (old == null) {
      return;
    }
    live.put(key, progress);
    final TdApi.SpeechRecognitionResult result = resultOf(key, voice);
    if (result instanceof TdApi.SpeechRecognitionResultText && ((TdApi.SpeechRecognitionResultText) result).text != null) {
      final String text = ((TdApi.SpeechRecognitionResultText) result).text;
      if (shownWords(text, old) != shownWords(text, progress)) {
        refresh(owner, message.id);
      }
    }
  }

  public static boolean isOpen (long chatId, long messageId) {
    return opened.contains(key(chatId, messageId));
  }

  /** Telegram is still making the text (the button shows dots). */
  public static boolean isWorking (long chatId, long messageId, @Nullable TdApi.VoiceNote voice) {
    if (!isOpen(chatId, messageId) || voice == null) {
      return false;
    }
    final TdApi.SpeechRecognitionResult result = resultOf(key(chatId, messageId), voice);
    return result == null || result instanceof TdApi.SpeechRecognitionResultPending;
  }

  /** The caption a voice message shows: its transcript while open, then its own caption. */
  public static @Nullable TdApi.FormattedText withTranscript (long chatId, long messageId, @Nullable TdApi.VoiceNote voice, @Nullable TdApi.FormattedText caption) {
    if (voice == null || !isOpen(chatId, messageId)) {
      return caption;
    }
    final String key = key(chatId, messageId);
    final TdApi.SpeechRecognitionResult telegram = voice.speechRecognitionResult;
    if (telegram instanceof TdApi.SpeechRecognitionResultError && !local.containsKey(key)) {
      final Runnable fallback = fallbacks.remove(key);
      if (fallback != null) {
        UI.post(fallback); // Telegram said no (free tries used up, too long): the phone makes it
      }
    }
    final TdApi.SpeechRecognitionResult result = resultOf(key, voice);
    final String text;
    if (result instanceof TdApi.SpeechRecognitionResultText) {
      final String found = ((TdApi.SpeechRecognitionResultText) result).text;
      final Float progress = live.get(key);
      text = found != null && !found.trim().isEmpty() ? (progress != null ? liveCut(found, progress) : found) : Lang.getString(R.string.XgramTranscriptEmpty);
    } else if (result instanceof TdApi.SpeechRecognitionResultPending) {
      final String partial = ((TdApi.SpeechRecognitionResultPending) result).partialText;
      text = (partial != null && !partial.isEmpty() ? partial + " " : "") + "…";
    } else if (result instanceof TdApi.SpeechRecognitionResultError) {
      final TdApi.Error error = ((TdApi.SpeechRecognitionResultError) result).error;
      text = result == local.get(key) && error != null && error.message != null ? error.message :
        fallbacks.containsKey(key) || local.containsKey(key) ? "…" : Lang.getString(R.string.XgramTranscriptFailed);
    } else {
      text = "…"; // asked for, not started yet
    }
    if (Td.isEmpty(caption)) {
      return new TdApi.FormattedText(text, new TdApi.TextEntity[0]);
    }
    final String separator = "\n\n";
    final int shift = text.length() + separator.length();
    final TdApi.TextEntity[] entities = new TdApi.TextEntity[caption.entities != null ? caption.entities.length : 0];
    for (int i = 0; i < entities.length; i++) {
      final TdApi.TextEntity entity = caption.entities[i];
      entities[i] = new TdApi.TextEntity(entity.offset + shift, entity.length, entity.type);
    }
    return new TdApi.FormattedText(text + separator + caption.text, entities);
  }

  /** The button: opens the transcript (asking Telegram for it the first time) or closes it. */
  public static void toggle (TGMessage owner, TdApi.Message message, @Nullable TdApi.VoiceNote voice) {
    final String key = key(message.chatId, message.id);
    if (opened.remove(key)) {
      refresh(owner, message.id);
      return;
    }
    opened.add(key);
    final TdApi.SpeechRecognitionResult result = resultOf(key, voice);
    if (!(result instanceof TdApi.SpeechRecognitionResultText) && !(result instanceof TdApi.SpeechRecognitionResultPending)) {
      final Tdlib tdlib = owner.tdlib();
      final com.fahadali.xgram.XgramSettings settings = com.fahadali.xgram.XgramSettings.instance();
      final int engine = settings.speechEngine();
      final Runnable onGemini = voice != null && !settings.geminiKey().isEmpty() ? () -> transcribeWithGemini(owner, message, voice) : null;
      final Runnable onPhone = voice != null && XgramLocalSpeech.isSupported() ? () -> transcribeOnPhone(owner, message, voice) : null;
      local.remove(key); // an earlier failure: try again
      fallbacks.remove(key);
      // Voice to text's engine: Gemini or the phone alone; Telegram alone; or Auto: Telegram, then Gemini (with a key) or the phone
      final Runnable own = engine == com.fahadali.xgram.XgramSettings.SPEECH_GEMINI ? onGemini :
        engine == com.fahadali.xgram.XgramSettings.SPEECH_PHONE ? onPhone :
        engine == com.fahadali.xgram.XgramSettings.SPEECH_TELEGRAM ? null :
        onGemini != null ? onGemini : onPhone;
      if (engine == com.fahadali.xgram.XgramSettings.SPEECH_GEMINI || engine == com.fahadali.xgram.XgramSettings.SPEECH_PHONE) {
        if (own != null) {
          own.run();
        } else {
          local.put(key, new TdApi.SpeechRecognitionResultError(new TdApi.Error(400, Lang.getString(
            engine == com.fahadali.xgram.XgramSettings.SPEECH_GEMINI ? R.string.XgramSpeechGeminiNoKey : R.string.XgramLocalSpeechUnsupported))));
        }
      } else if (own != null && !tdlib.hasPremium() && !hasFreeTry(tdlib, voice)) {
        own.run();
      } else {
        if (own != null && !tdlib.hasPremium()) {
          fallbacks.put(key, own);
        }
        tdlib.send(new TdApi.RecognizeSpeech(message.chatId, message.id), (ok, error) -> {
          if (error != null) {
            UI.post(() -> {
              final Runnable fallback = fallbacks.remove(key);
              if (fallback != null) {
                fallback.run();
              } else {
                opened.remove(key);
                UI.showError(error);
                refresh(owner, message.id);
              }
            });
          }
        });
      }
    }
    refresh(owner, message.id);
  }

  /** Whether Telegram will make this one for free (unknown counts as yes: Telegram then answers). */
  private static boolean hasFreeTry (Tdlib tdlib, TdApi.VoiceNote voice) {
    final TdApi.UpdateSpeechRecognitionTrial trial = tdlib.xgramSpeechTrial();
    return trial == null || (trial.leftCount > 0 && (trial.maxMediaDuration <= 0 || voice.duration <= trial.maxMediaDuration));
  }

  /** Gemini with the user's key: the voice file goes from the phone straight to Google, the text comes back whole. */
  private static void transcribeWithGemini (TGMessage owner, TdApi.Message message, TdApi.VoiceNote voice) {
    final String key = key(message.chatId, message.id);
    fallbacks.remove(key);
    local.put(key, new TdApi.SpeechRecognitionResultPending(""));
    refresh(owner, message.id);
    final com.fahadali.xgram.XgramSettings settings = com.fahadali.xgram.XgramSettings.instance();
    final String apiKey = settings.geminiKey(), model = settings.speechGeminiModel();
    final XgramGeminiSpeech.Result onResult = (text, error) -> UI.post(() -> {
      local.put(key, text != null ? new TdApi.SpeechRecognitionResultText(text) :
        new TdApi.SpeechRecognitionResultError(new TdApi.Error(400, error != null ? error : Lang.getString(R.string.XgramTranscriptFailed))));
      refresh(owner, message.id);
    });
    final TdApi.File file = voice.voice;
    if (file.local != null && file.local.isDownloadingCompleted) {
      XgramGeminiSpeech.transcribe(file.local.path, voice.mimeType, apiKey, model, onResult);
      return;
    }
    owner.tdlib().send(new TdApi.DownloadFile(file.id, 32, 0, 0, true), (downloaded, error) -> {
      if (downloaded != null && downloaded.local != null && downloaded.local.isDownloadingCompleted) {
        XgramGeminiSpeech.transcribe(downloaded.local.path, voice.mimeType, apiKey, model, onResult);
      } else {
        onResult.onResult(null, error != null ? error.message : Lang.getString(R.string.XgramTranscriptFailed));
      }
    });
  }

  private static void transcribeOnPhone (TGMessage owner, TdApi.Message message, TdApi.VoiceNote voice) {
    final String key = key(message.chatId, message.id);
    fallbacks.remove(key);
    final org.thunderdog.challegram.BaseActivity activity = owner.context();
    if (activity != null && activity.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
      // Android's speech recognition only serves apps allowed to use the microphone (nothing is recorded)
      local.put(key, new TdApi.SpeechRecognitionResultPending(""));
      refresh(owner, message.id);
      activity.requestCustomPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, (code, permissions, grantResults, grantCount) -> {
        if (grantCount == permissions.length) {
          startOnPhone(owner, message, voice, key);
        } else {
          local.put(key, new TdApi.SpeechRecognitionResultError(new TdApi.Error(400, Lang.getString(R.string.XgramLocalSpeechMic))));
          refresh(owner, message.id);
        }
      });
      return;
    }
    startOnPhone(owner, message, voice, key);
  }

  private static void startOnPhone (TGMessage owner, TdApi.Message message, TdApi.VoiceNote voice, String key) {
    local.put(key, new TdApi.SpeechRecognitionResultPending(""));
    refresh(owner, message.id);
    XgramLocalSpeech.transcribe(owner.tdlib(), voice.voice, new XgramLocalSpeech.Listener() {
      @Override
      public void onText (String text, boolean done) {
        local.put(key, done ? new TdApi.SpeechRecognitionResultText(text) : new TdApi.SpeechRecognitionResultPending(text));
        refresh(owner, message.id);
      }

      @Override
      public void onError (String error) {
        local.put(key, new TdApi.SpeechRecognitionResultError(new TdApi.Error(400, error)));
        refresh(owner, message.id);
      }
    });
  }

  private static void refresh (TGMessage owner, long messageId) {
    if (owner instanceof TGMessageFile) {
      ((TGMessageFile) owner).xgramUpdateTranscript(messageId);
    }
  }
}
