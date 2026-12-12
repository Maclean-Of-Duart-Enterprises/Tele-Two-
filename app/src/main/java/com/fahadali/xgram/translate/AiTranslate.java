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

import com.fahadali.xgram.XgramSettings;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The AI and keyed translation services (as in NagramX and exteraGram): Gemini with the app's Gemini key, any
 * OpenAI-compatible service (OpenAI, DeepSeek, Groq, OpenRouter, xAI or a local server), DeepL with the user's key, and
 * Microsoft Translator (keyless, the token Edge uses). All plain text, like Google and Yandex: XgramTranslator finds
 * links, mentions and hashtags again afterwards.
 */
final class AiTranslate {
  private AiTranslate () { }

  private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

  /** AI answers take longer than a translation service's. */
  private static volatile OkHttpClient slowClient;

  private static OkHttpClient slowClient () {
    if (slowClient == null) {
      synchronized (AiTranslate.class) {
        if (slowClient == null) {
          slowClient = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(75, TimeUnit.SECONDS)
            .build();
        }
      }
    }
    return slowClient;
  }

  // Languages

  /** The language's English name for an AI prompt ("Brazilian Portuguese" stays "Portuguese (Brazil)"). */
  static String languageName (String code) {
    String normalized = XgramTranslator.normalize(code);
    Locale locale = Locale.forLanguageTag(normalized);
    String name = locale.getDisplayName(Locale.ENGLISH);
    return name == null || name.isEmpty() || name.equalsIgnoreCase(normalized) ? code : name;
  }

  /** DeepL's target code: upper case, English and Portuguese with their variant, Chinese by script. */
  static String deeplCode (String language) {
    String code = XgramTranslator.normalize(language);
    if (code.startsWith("zh")) {
      return code.equals("zh-tw") || code.equals("zh-hant") || code.equals("zh-hk") || code.equals("zh-mo") ? "ZH-HANT" : "ZH-HANS";
    }
    switch (code) {
      case "en-gb": return "EN-GB";
      case "pt-pt": return "PT-PT";
    }
    String base = XgramTranslator.base(code);
    switch (base) {
      case "en": return "EN-US";
      case "pt": return "PT-BR";
      case "nn": case "no": return "NB";
      case "in": return "ID";
    }
    return base.toUpperCase(Locale.ROOT);
  }

  /** Microsoft Translator's code. */
  static String microsoftCode (String language) {
    String code = XgramTranslator.normalize(language);
    if (code.startsWith("zh")) {
      return code.equals("zh-tw") || code.equals("zh-hant") || code.equals("zh-hk") || code.equals("zh-mo") ? "zh-Hant" : "zh-Hans";
    }
    if (code.equals("pt-pt")) {
      return "pt-pt";
    }
    String base = XgramTranslator.base(code);
    switch (base) {
      case "no": case "nn": return "nb";
      case "in": return "id";
      case "iw": return "he";
      case "tl": return "fil";
    }
    return base;
  }

  // AI

  private static String prompt (String target) {
    String name = languageName(target);
    return "You are a translator. Translate the user's message into " + name + " (" + target + ").\n" +
      "Keep the meaning, tone and style. Keep line breaks, emoji, links, @mentions, #hashtags, numbers, code and names exactly as they are. " +
      "Leave parts that are already in " + name + " as they are.\n" +
      "Reply with the translation only: no notes, no quotes, no explanations.";
  }

  static String gemini (String text, String target) throws XgramTranslator.TranslateException {
    final XgramSettings settings = XgramSettings.instance();
    final String key = settings.geminiKey();
    final String model = settings.translateGeminiModel();
    if (key.isEmpty()) {
      throw new XgramTranslator.TranslateException(401, Lang.getString(R.string.XgramTrNeedsKey));
    }
    try {
      JSONObject config = new JSONObject().put("temperature", 0.2);
      if (!model.contains("pro")) {
        config.put("thinkingConfig", new JSONObject().put("thinkingBudget", 0)); // a translation needs no thinking: faster
      }
      JSONObject body = new JSONObject()
        .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", prompt(target)))))
        .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", text)))))
        .put("generationConfig", config);
      HttpUrl url = HttpUrl.parse("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent");
      if (url == null || !sendable(key)) {
        throw new XgramTranslator.TranslateException(400, Lang.getString(R.string.XgramTrBadSetup));
      }
      Request request = new Request.Builder().url(url).header("x-goog-api-key", key).post(RequestBody.create(body.toString(), JSON)).build();
      JSONObject answer = new JSONObject(call(request));
      JSONArray parts = answer.optJSONArray("candidates") != null && answer.getJSONArray("candidates").length() > 0 ?
        answer.getJSONArray("candidates").getJSONObject(0).optJSONObject("content") != null ?
          answer.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").optJSONArray("parts") : null : null;
      StringBuilder b = new StringBuilder();
      for (int i = 0; parts != null && i < parts.length(); i++) {
        JSONObject part = parts.optJSONObject(i);
        if (part != null && !part.optBoolean("thought", false)) {
          b.append(part.optString("text"));
        }
      }
      return nonEmpty(b.toString());
    } catch (JSONException e) {
      throw XgramTranslator.badAnswer();
    }
  }

  static String openAi (String text, String target) throws XgramTranslator.TranslateException {
    final XgramSettings settings = XgramSettings.instance();
    final String key = settings.translateAiKey();
    final String model = settings.translateAiModel();
    final String base = settings.translateAiUrl().replaceAll("/+$", "");
    HttpUrl url = HttpUrl.parse(base + "/chat/completions");
    if (url == null || model.isEmpty() || !sendable(key)) {
      throw new XgramTranslator.TranslateException(400, Lang.getString(R.string.XgramTrBadSetup));
    }
    try {
      JSONObject body = new JSONObject()
        .put("model", model)
        .put("temperature", 0.2)
        .put("messages", new JSONArray()
          .put(new JSONObject().put("role", "system").put("content", prompt(target)))
          .put(new JSONObject().put("role", "user").put("content", text)));
      Request.Builder request = new Request.Builder().url(url).post(RequestBody.create(body.toString(), JSON));
      if (!key.isEmpty()) {
        request.header("Authorization", "Bearer " + key); // a local server may need none
      }
      JSONObject answer = new JSONObject(call(request.build()));
      JSONObject message = answer.getJSONArray("choices").getJSONObject(0).getJSONObject("message");
      String content = message.optString("content");
      // Reasoning models may wrap their thinking in <think>…</think> before the answer
      content = content.replaceAll("(?s)^\\s*<think>.*?</think>\\s*", "");
      return nonEmpty(content);
    } catch (JSONException e) {
      throw XgramTranslator.badAnswer();
    }
  }

  // DeepL

  static String deepl (String text, String target) throws XgramTranslator.TranslateException {
    final String key = XgramSettings.instance().translateDeeplKey();
    if (key.isEmpty()) {
      throw new XgramTranslator.TranslateException(401, Lang.getString(R.string.XgramTrNeedsKey));
    }
    if (!sendable(key)) {
      throw new XgramTranslator.TranslateException(400, Lang.getString(R.string.XgramTrBadSetup));
    }
    String host = key.endsWith(":fx") ? "https://api-free.deepl.com" : "https://api.deepl.com"; // free keys end in :fx
    Request request = new Request.Builder()
      .url(host + "/v2/translate")
      .header("Authorization", "DeepL-Auth-Key " + key)
      .post(new FormBody.Builder().add("text", text).add("target_lang", target).add("preserve_formatting", "1").build())
      .build();
    try {
      JSONArray translations = new JSONObject(call(request)).getJSONArray("translations");
      StringBuilder b = new StringBuilder();
      for (int i = 0; i < translations.length(); i++) {
        b.append(translations.getJSONObject(i).optString("text"));
      }
      return nonEmpty(b.toString());
    } catch (JSONException e) {
      throw XgramTranslator.badAnswer();
    }
  }

  // Microsoft Translator, keyless: the short-lived token Microsoft Edge's translator gets

  private static volatile String msToken;
  private static volatile long msTokenTime;

  private static String msToken (boolean renew) throws XgramTranslator.TranslateException {
    if (!renew && msToken != null && System.currentTimeMillis() - msTokenTime < TimeUnit.MINUTES.toMillis(8)) {
      return msToken;
    }
    String token = XgramTranslator.execute(new Request.Builder().url("https://edge.microsoft.com/translate/auth").get().build()).trim();
    if (token.isEmpty()) {
      throw XgramTranslator.badAnswer();
    }
    msToken = token;
    msTokenTime = System.currentTimeMillis();
    return token;
  }

  static String microsoft (String text, String target) throws XgramTranslator.TranslateException {
    for (int attempt = 0; ; attempt++) {
      String token = msToken(attempt > 0);
      try {
        JSONArray body = new JSONArray().put(new JSONObject().put("Text", text));
        Request request = new Request.Builder()
          .url("https://api-edge.cognitive.microsofttranslator.com/translate?api-version=3.0&to=" + target)
          .header("Authorization", "Bearer " + token)
          .post(RequestBody.create(body.toString(), JSON))
          .build();
        JSONArray answer = new JSONArray(XgramTranslator.execute(request));
        JSONArray translations = answer.getJSONObject(0).getJSONArray("translations");
        return nonEmpty(translations.getJSONObject(0).optString("text"));
      } catch (XgramTranslator.TranslateException e) {
        if (e.code == 401 && attempt == 0) {
          continue; // the token ran out: one more with a new one
        }
        throw e;
      } catch (JSONException e) {
        throw XgramTranslator.badAnswer();
      }
    }
  }

  // Shared

  private static boolean sendable (String key) {
    for (int i = 0; i < key.length(); i++) {
      char ch = key.charAt(i);
      if (ch != '\t' && (ch < ' ' || ch > '~')) {
        return false; // OkHttp refuses a header with other characters (a pasted letter or symbol)
      }
    }
    return true;
  }

  private static String nonEmpty (String text) throws XgramTranslator.TranslateException {
    String result = text != null ? text.trim() : "";
    if (result.isEmpty()) {
      throw XgramTranslator.badAnswer();
    }
    return result;
  }

  /** Like XgramTranslator.execute, with the AI timeouts and the service's own words when it refuses. */
  private static String call (Request request) throws XgramTranslator.TranslateException {
    try (Response response = slowClient().newCall(request).execute()) {
      int code = response.code();
      ResponseBody body = response.body();
      String text = body != null ? body.string() : "";
      if (code == 429) {
        throw new XgramTranslator.TranslateException(429, Lang.getString(R.string.XgramTrErrorLimit));
      }
      if (code < 200 || code > 299) {
        String message = null;
        try {
          Object error = new JSONObject(text).opt("error");
          message = error instanceof JSONObject ? ((JSONObject) error).optString("message") : error instanceof String ? (String) error : new JSONObject(text).optString("message");
        } catch (JSONException ignored) { }
        if (message == null || message.isEmpty()) {
          message = Lang.getString(R.string.XgramTrErrorHttp, code);
        } else if (message.length() > 200) {
          message = message.substring(0, 200) + "…";
        }
        throw new XgramTranslator.TranslateException(code, message);
      }
      return text;
    } catch (InterruptedIOException | ConnectException e) {
      throw new XgramTranslator.TranslateException(0, Lang.getString(R.string.XgramTrErrorNetwork), true);
    } catch (IOException e) {
      throw new XgramTranslator.TranslateException(0, Lang.getString(R.string.XgramTrErrorNetwork));
    }
  }
}
