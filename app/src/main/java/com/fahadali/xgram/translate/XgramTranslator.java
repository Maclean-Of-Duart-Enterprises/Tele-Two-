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
package com.fahadali.xgram.translate;

import android.util.LruCache;

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.Client;
import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import tgx.td.ChatId;
import tgx.td.TdConstants;

/**
 * The one place every translation goes through (AyuGram's design): message bubbles, Inline style, the translation
 * popup, the profile bio and the composer's formatting panel all reach it via {@code TranslationsManager}.
 * Telegram is the default. Google Translate and Yandex Translate are opt-in, keyless and plain text; they are never
 * used in secret chats, and when one fails Telegram can translate instead. Telegram is never replaced by a third party.
 */
public final class XgramTranslator {
  private XgramTranslator () { }

  public static final int PROVIDER_TELEGRAM = 0, PROVIDER_GOOGLE = 1, PROVIDER_YANDEX = 2;
  /** XGram: Microsoft Translator (keyless), DeepL, Gemini and any OpenAI-compatible AI with the user's own key (AiTranslate). */
  public static final int PROVIDER_MICROSOFT = 3, PROVIDER_DEEPL = 4, PROVIDER_GEMINI = 5, PROVIDER_AI = 6;
  public static final int[] PROVIDERS = {PROVIDER_TELEGRAM, PROVIDER_GOOGLE, PROVIDER_MICROSOFT, PROVIDER_YANDEX, PROVIDER_DEEPL, PROVIDER_GEMINI, PROVIDER_AI};

  public interface Callback {
    /**
     * @param result {@link TdApi.FormattedText} or {@link TdApi.Error}
     * @param provider the service that produced {@code result}
     * @param providerError when Telegram stepped in, why the chosen service failed (with its name), otherwise null
     */
    void onResult (TdApi.Object result, int provider, @Nullable String providerError);
  }

  static final class TranslateException extends Exception {
    /** HTTP status, or 0 for a network error. */
    final int code;
    /** No answer at all (timed out or refused, e.g. a blocked endpoint): trying again would only keep the spinner up. */
    final boolean unreachable;

    TranslateException (int code, String message) {
      this(code, message, false);
    }

    TranslateException (int code, String message, boolean unreachable) {
      super(message);
      this.code = code;
      this.unreachable = unreachable;
    }
  }

  private static final int MAX_CHUNK = 4500, RETRIES = 2;
  private static final LruCache<String, String> cache = new LruCache<>(300);
  private static final ExecutorService executor = Executors.newFixedThreadPool(2, runnable -> {
    Thread thread = new Thread(runnable, "XgramTranslator");
    thread.setDaemon(true);
    return thread;
  });
  private static volatile OkHttpClient client;

  public static boolean isValidProvider (int provider) {
    return provider >= PROVIDER_TELEGRAM && provider <= PROVIDER_AI;
  }

  public static boolean isThirdParty (int provider) {
    return provider != PROVIDER_TELEGRAM;
  }

  /** A chat id for text whose destination can't be told (e.g. a composer host that doesn't say): it stays on Telegram. */
  public static final long CHAT_UNKNOWN = Long.MIN_VALUE;

  /**
   * The service used for text from {@code chatId}: 0 when there is no chat (e.g. a bio), {@link #CHAT_UNKNOWN} when
   * the destination can't be told. Always Telegram in secret chats and for {@link #CHAT_UNKNOWN}.
   */
  public static int providerFor (long chatId) {
    int provider = XgramSettings.instance().translateProvider();
    return isThirdParty(provider) && (chatId == CHAT_UNKNOWN || (chatId != 0 && ChatId.isSecret(chatId))) ? PROVIDER_TELEGRAM : provider;
  }

  public static String name (int provider) {
    switch (provider) {
      case PROVIDER_GOOGLE: return Lang.getString(R.string.XgramTrGoogle);
      case PROVIDER_YANDEX: return Lang.getString(R.string.XgramTrYandex);
      case PROVIDER_MICROSOFT: return Lang.getString(R.string.XgramTrMicrosoft);
      case PROVIDER_DEEPL: return Lang.getString(R.string.XgramTrDeepl);
      case PROVIDER_GEMINI: return Lang.getString(R.string.XgramTrGemini);
      case PROVIDER_AI: return Lang.getString(R.string.XgramTrAi);
      default: return Lang.getString(R.string.XgramTrTelegram);
    }
  }

  /** What the settings say about a service. */
  public static String info (int provider) {
    switch (provider) {
      case PROVIDER_GOOGLE: return Lang.getString(R.string.XgramTrThirdPartyInfo, "Google");
      case PROVIDER_YANDEX: return Lang.getString(R.string.XgramTrThirdPartyInfo, "Yandex");
      case PROVIDER_MICROSOFT: return Lang.getString(R.string.XgramTrThirdPartyInfo, "Microsoft");
      case PROVIDER_DEEPL: return Lang.getString(R.string.XgramTrDeeplInfo);
      case PROVIDER_GEMINI: return Lang.getString(R.string.XgramTrGeminiInfo);
      case PROVIDER_AI: return Lang.getString(R.string.XgramTrAiInfo);
      default: return Lang.getString(R.string.XgramTrTelegramInfo);
    }
  }

  /** XGram: a service that needs the user's key, model or address (rows under the service in Translation settings). */
  public static boolean needsSetup (int provider) {
    return provider == PROVIDER_DEEPL || provider == PROVIDER_GEMINI || provider == PROVIDER_AI;
  }

  /** XGram: an AI answers more slowly and costs the user's quota: no automatic retries. */
  private static boolean isAi (int provider) {
    return provider == PROVIDER_GEMINI || provider == PROVIDER_AI;
  }

  /** The service's code for a Telegram X language code; null when it has none. */
  private static @Nullable String languageCode (int provider, String toLanguage) {
    switch (provider) {
      case PROVIDER_GOOGLE: return GoogleTranslate.languageCode(toLanguage);
      case PROVIDER_YANDEX: return YandexTranslate.languageCode(toLanguage);
      case PROVIDER_MICROSOFT: return AiTranslate.microsoftCode(toLanguage);
      case PROVIDER_DEEPL: return AiTranslate.deeplCode(toLanguage);
      default: return normalize(toLanguage);
    }
  }

  public static void translate (Tdlib tdlib, TdApi.FormattedText text, @Nullable String fromLanguage, String toLanguage, long chatId, Callback callback) {
    final int provider = providerFor(chatId);
    if (!isThirdParty(provider) || text == null || text.text == null) {
      telegram(tdlib, text, toLanguage, callback, null);
      return;
    }
    executor.execute(() -> {
      TdApi.Object result;
      try {
        result = toFormattedText(translateText(provider, text.text, toLanguage));
      } catch (TranslateException e) {
        String error = Lang.getString(R.string.XgramTrError, name(provider), e.getMessage());
        if (XgramSettings.instance().translateFallback()) {
          telegram(tdlib, text, toLanguage, callback, Lang.getString(R.string.XgramTrFellBack, error));
          return;
        }
        // code 0 for a network error, so auto-translate tries again later
        result = new TdApi.Error(e.code, error);
      } catch (Throwable t) {
        result = new TdApi.Error(400, Lang.getString(R.string.XgramTrError, name(provider), Lang.getString(R.string.XgramTrErrorAnswer)));
      }
      callback.onResult(result, provider, null);
    });
  }

  private static void telegram (Tdlib tdlib, TdApi.FormattedText text, String toLanguage, Callback callback, @Nullable String providerError) {
    tdlib.client().send(new TdApi.TranslateText(text, toLanguage, TdConstants.TEXT_FORMAT_NEUTRAL), result -> callback.onResult(result, PROVIDER_TELEGRAM, providerError));
  }

  /** Third-party results are plain text: links, mentions and hashtags are found again so they stay clickable. */
  private static TdApi.FormattedText toFormattedText (String text) {
    TdApi.TextEntity[] entities = new TdApi.TextEntity[0];
    try {
      TdApi.TextEntities result = Client.execute(new TdApi.GetTextEntities(text));
      if (result != null && result.entities != null) {
        entities = result.entities;
      }
    } catch (Throwable ignored) { }
    return new TdApi.FormattedText(text, entities);
  }

  private static String translateText (int provider, String text, String toLanguage) throws TranslateException {
    String target = languageCode(provider, toLanguage);
    if (target == null) {
      throw new TranslateException(400, Lang.getString(R.string.XgramTrErrorLanguage));
    }
    String key = provider + "\u0001" + target + "\u0001" + text;
    String cached = cache.get(key);
    if (cached != null) {
      return cached;
    }
    List<String> parts = new ArrayList<>(), separators = new ArrayList<>();
    split(text, parts, separators);
    StringBuilder b = new StringBuilder(text.length());
    for (int i = 0; i < parts.size(); i++) {
      String part = parts.get(i);
      b.append(part.trim().isEmpty() ? part : request(provider, part, target));
      b.append(separators.get(i));
    }
    String result = b.toString();
    cache.put(key, result);
    return result;
  }

  /** Long text goes in pieces of at most {@link #MAX_CHUNK} characters, cut at a paragraph, a line or a space. */
  private static void split (String text, List<String> parts, List<String> separators) {
    int start = 0;
    while (text.length() - start > MAX_CHUNK) {
      int end = start + MAX_CHUNK;
      String separator = "\n\n";
      int cut = text.lastIndexOf(separator, end - separator.length());
      if (cut <= start) {
        separator = "\n";
        cut = text.lastIndexOf('\n', end - 1);
      }
      if (cut <= start) {
        separator = " ";
        cut = text.lastIndexOf(' ', end - 1);
      }
      if (cut <= start) {
        separator = "";
        cut = end;
        if (Character.isHighSurrogate(text.charAt(cut - 1))) {
          cut--;
        }
      }
      parts.add(text.substring(start, cut));
      separators.add(separator);
      start = cut + separator.length();
    }
    parts.add(text.substring(start));
    separators.add("");
  }

  /** One piece, retried twice with backoff after a quick network error or a server error (not after a timeout). */
  private static String request (int provider, String text, String target) throws TranslateException {
    TranslateException last = null;
    for (int attempt = 0; attempt <= RETRIES; attempt++) {
      if (attempt > 0) {
        try {
          Thread.sleep(attempt * 1000L);
        } catch (InterruptedException e) {
          break;
        }
      }
      try {
        switch (provider) {
          case PROVIDER_GOOGLE: return GoogleTranslate.translate(text, target);
          case PROVIDER_YANDEX: return YandexTranslate.translate(text, target);
          case PROVIDER_MICROSOFT: return AiTranslate.microsoft(text, target);
          case PROVIDER_DEEPL: return AiTranslate.deepl(text, target);
          case PROVIDER_GEMINI: return AiTranslate.gemini(text, target);
          case PROVIDER_AI: return AiTranslate.openAi(text, target);
        }
        throw badAnswer();
      } catch (TranslateException e) {
        last = e;
        if (e.unreachable || (e.code != 0 && e.code < 500) || isAi(provider)) {
          break; // timed out, too many requests or a refused request: trying again right away won't help
        }
      }
    }
    throw last != null ? last : new TranslateException(0, Lang.getString(R.string.XgramTrErrorNetwork));
  }

  private static OkHttpClient client () {
    if (client == null) {
      synchronized (XgramTranslator.class) {
        if (client == null) {
          client = new OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build();
        }
      }
    }
    return client;
  }

  static String execute (Request request) throws TranslateException {
    try (Response response = client().newCall(request).execute()) {
      int code = response.code();
      if (code == 429) {
        throw new TranslateException(429, Lang.getString(R.string.XgramTrErrorLimit));
      }
      if (!response.isSuccessful()) {
        throw new TranslateException(code, Lang.getString(R.string.XgramTrErrorHttp, code));
      }
      ResponseBody body = response.body();
      return body != null ? body.string() : "";
    } catch (InterruptedIOException | ConnectException e) {
      // a connect, read or whole-call timeout, or a refused connection: Telegram can step in right away
      throw new TranslateException(0, Lang.getString(R.string.XgramTrErrorNetwork), true);
    } catch (IOException e) {
      throw new TranslateException(0, Lang.getString(R.string.XgramTrErrorNetwork));
    }
  }

  static TranslateException badAnswer () {
    return new TranslateException(502, Lang.getString(R.string.XgramTrErrorAnswer));
  }

  /** Lower case with dashes: Telegram X uses both {@code pt_BR}-like pack codes and {@code zh-CN}-like ones. */
  static String normalize (String language) {
    return language.trim().replace('_', '-').toLowerCase(Locale.ROOT);
  }

  static String base (String code) {
    int dash = code.indexOf('-');
    return dash > 0 ? code.substring(0, dash) : code;
  }
}
