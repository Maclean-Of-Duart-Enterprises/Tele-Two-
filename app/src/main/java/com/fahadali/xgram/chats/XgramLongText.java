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
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.unsorted.AppContext;

import me.vkryl.core.lambda.RunnableData;

import java.io.File;

import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * A message longer than Telegram allows in one: send it in parts (each keeps its formatting) or as one file, named
 * after the code block's language (code.py, code.sh...) so code arrives whole.
 */
public final class XgramLongText {
  private XgramLongText () { }

  public static void ask (@NonNull ViewController<?> c, @NonNull TdApi.FormattedText text, int parts, @NonNull Runnable split, @NonNull RunnableData<String> asFile) {
    String name = fileName(text);
    c.showOptions(
      Lang.getString(R.string.XgramLongTextTitle),
      new int[] {R.id.btn_xgramLongTextSplit, R.id.btn_xgramLongTextFile},
      new String[] {Lang.getString(R.string.XgramLongTextSplit, parts), Lang.getString(R.string.XgramLongTextFile, name)},
      new int[] {ViewController.OptionColor.NORMAL, ViewController.OptionColor.NORMAL},
      new int[] {R.drawable.baseline_forum_24, R.drawable.baseline_insert_drive_file_24},
      (itemView, id) -> {
        if (id == R.id.btn_xgramLongTextSplit) {
          split.run();
        } else if (id == R.id.btn_xgramLongTextFile) {
          // The name decides the type (code.py, notes.md...); the suggestion follows the code block's language
          c.openInputAlert(Lang.getString(R.string.XgramLongTextFileName), Lang.getString(R.string.XgramLongTextFileNameHint), R.string.Send, R.string.Cancel, name, (inputView, result) -> {
            String picked = cleanName(result, name);
            if (picked == null) {
              return false;
            }
            asFile.runWithData(picked);
            return true;
          }, true);
        }
        return true;
      }
    );
  }

  /** The longest code block's language, if it has one. */
  @Nullable
  private static String language (@NonNull TdApi.FormattedText text) {
    String language = null;
    int longest = 0;
    if (text.entities != null) {
      for (TdApi.TextEntity entity : text.entities) {
        if (entity.length > longest && (entity.type.getConstructor() == TdApi.TextEntityTypePreCode.CONSTRUCTOR || entity.type.getConstructor() == TdApi.TextEntityTypePre.CONSTRUCTOR)) {
          longest = entity.length;
          language = entity.type.getConstructor() == TdApi.TextEntityTypePreCode.CONSTRUCTOR ? ((TdApi.TextEntityTypePreCode) entity.type).language : "";
        }
      }
    }
    return language;
  }

  public static String fileName (@NonNull TdApi.FormattedText text) {
    String language = language(text);
    if (language == null) {
      return "message.txt";
    }
    return "code." + extension(language.toLowerCase(Locale.ROOT));
  }

  private static String extension (String language) {
    switch (language) {
      case "python": case "py": return "py";
      case "javascript": case "js": return "js";
      case "typescript": case "ts": return "ts";
      case "kotlin": case "kt": return "kt";
      case "java": return "java";
      case "c": return "c";
      case "cpp": case "c++": return "cpp";
      case "csharp": case "c#": case "cs": return "cs";
      case "go": case "golang": return "go";
      case "rust": case "rs": return "rs";
      case "swift": return "swift";
      case "php": return "php";
      case "ruby": case "rb": return "rb";
      case "bash": case "sh": case "shell": case "zsh": return "sh";
      case "sql": return "sql";
      case "json": return "json";
      case "html": return "html";
      case "css": return "css";
      case "yaml": case "yml": return "yaml";
      case "xml": return "xml";
      case "markdown": case "md": return "md";
      default:
        return language.matches("[a-z0-9]{1,8}") ? language : "txt";
    }
  }

  /** What was typed as a file name, made safe; a name without a type gets the suggested one's. */
  @Nullable
  private static String cleanName (@Nullable String typed, @NonNull String suggested) {
    if (typed == null) {
      return null;
    }
    String name = typed.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").trim();
    while (name.startsWith(".")) {
      name = name.substring(1);
    }
    if (name.isEmpty()) {
      return null;
    }
    if (name.lastIndexOf('.') <= 0) {
      name = name + suggested.substring(suggested.lastIndexOf('.'));
    }
    return name.length() > 120 ? name.substring(name.length() - 120) : name;
  }

  /** The text as a document to send, or null when the file couldn't be written. */
  @Nullable
  public static TdApi.InputMessageContent asFile (@NonNull TdApi.FormattedText text, @NonNull String fileName) {
    try {
      File dir = new File(AppContext.get().getFilesDir(), "xgram_long_text/" + System.currentTimeMillis());
      if (!dir.isDirectory() && !dir.mkdirs()) {
        return null;
      }
      File file = new File(dir, fileName);
      try (FileOutputStream out = new FileOutputStream(file)) {
        out.write(text.text.getBytes(StandardCharsets.UTF_8));
      }
      return new TdApi.InputMessageDocument(new TdApi.InputDocument(new TdApi.InputFileLocal(file.getAbsolutePath()), null, true), null);
    } catch (Throwable t) {
      return null;
    }
  }
}
