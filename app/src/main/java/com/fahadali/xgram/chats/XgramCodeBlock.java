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

import androidx.annotation.NonNull;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;

import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.RunnableData;

/**
 * Code block with a language (NagramX): the selected text becomes a code block; the language picked here is the one
 * the block's header shows and its colours follow (Telegram X already draws both for received code).
 */
public final class XgramCodeBlock {
  private XgramCodeBlock () { }

  /** Shown name, then the code Telegram uses (what ```name in Markdown gives). */
  private static final String[][] LANGUAGES = {
    {"Python", "python"},
    {"JavaScript", "javascript"},
    {"TypeScript", "typescript"},
    {"Kotlin", "kotlin"},
    {"Java", "java"},
    {"C", "c"},
    {"C++", "cpp"},
    {"C#", "csharp"},
    {"Go", "go"},
    {"Rust", "rust"},
    {"Swift", "swift"},
    {"PHP", "php"},
    {"Ruby", "ruby"},
    {"Shell", "bash"},
    {"SQL", "sql"},
    {"JSON", "json"},
    {"HTML", "html"},
    {"CSS", "css"},
    {"YAML", "yaml"},
    {"XML", "xml"},
  };

  private static final int ID_NONE = 1000, ID_OTHER = 1001;

  private static String lastLanguage = "";

  /** Asks for the language: {@code ""} is a code block without one. */
  public static void pick (@NonNull ViewController<?> c, @NonNull RunnableData<String> onPicked) {
    final int count = LANGUAGES.length + 2;
    final int[] ids = new int[count];
    final String[] titles = new String[count];
    int i = 0;
    // The last one used comes first: code is often sent in one language
    int last = -1;
    for (int k = 0; k < LANGUAGES.length; k++) {
      if (LANGUAGES[k][1].equals(lastLanguage)) {
        last = k;
      }
    }
    if (last != -1) {
      ids[i] = last + 1;
      titles[i] = LANGUAGES[last][0];
      i++;
    }
    for (int k = 0; k < LANGUAGES.length; k++) {
      if (k == last) {
        continue;
      }
      ids[i] = k + 1;
      titles[i] = LANGUAGES[k][0];
      i++;
    }
    ids[i] = ID_OTHER;
    titles[i] = Lang.getString(R.string.XgramCodeBlockOther);
    i++;
    ids[i] = ID_NONE;
    titles[i] = Lang.getString(R.string.XgramCodeBlockNone);
    c.showOptions(Lang.getString(R.string.XgramCodeBlockLanguage), ids, titles, null, null, (itemView, id) -> {
      if (id == ID_NONE) {
        onPicked.runWithData("");
      } else if (id == ID_OTHER) {
        c.openInputAlert(Lang.getString(R.string.XgramCodeBlockLanguage), Lang.getString(R.string.XgramCodeBlockOtherHint), R.string.Done, R.string.Cancel, null, (inputView, result) -> {
          String language = result.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9#+_.-]", "");
          if (StringUtils.isEmpty(language)) {
            return false;
          }
          lastLanguage = language;
          onPicked.runWithData(language);
          return true;
        }, true);
      } else if (id >= 1 && id <= LANGUAGES.length) {
        lastLanguage = LANGUAGES[id - 1][1];
        onPicked.runWithData(lastLanguage);
      }
      return true;
    });
  }
}
