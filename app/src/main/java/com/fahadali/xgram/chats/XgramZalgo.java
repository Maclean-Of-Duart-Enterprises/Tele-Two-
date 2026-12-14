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

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;

/**
 * "Clean up glitchy text" (AyuGram's Zalgo filter): text whose letters carry piles of stacked marks, drawn far above
 * and below the line, keeps only the first two marks of each letter. Accents and vowel marks of real languages stay.
 * Entities (bold, links...) are moved with the text.
 */
public final class XgramZalgo {
  private XgramZalgo () { }

  private static final int KEEP = 2;

  public static void clean (@Nullable TdApi.MessageContent content) {
    if (content == null || !XgramSettings.instance().zalgoFilter()) {
      return;
    }
    switch (content.getConstructor()) {
      case TdApi.MessageText.CONSTRUCTOR:
        clean(((TdApi.MessageText) content).text);
        break;
      case TdApi.MessagePhoto.CONSTRUCTOR:
        clean(((TdApi.MessagePhoto) content).caption);
        break;
      case TdApi.MessageVideo.CONSTRUCTOR:
        clean(((TdApi.MessageVideo) content).caption);
        break;
      case TdApi.MessageAnimation.CONSTRUCTOR:
        clean(((TdApi.MessageAnimation) content).caption);
        break;
      case TdApi.MessageDocument.CONSTRUCTOR:
        clean(((TdApi.MessageDocument) content).caption);
        break;
      case TdApi.MessageAudio.CONSTRUCTOR:
        clean(((TdApi.MessageAudio) content).caption);
        break;
      case TdApi.MessageVoiceNote.CONSTRUCTOR:
        clean(((TdApi.MessageVoiceNote) content).caption);
        break;
    }
  }

  private static boolean isMark (char c) {
    int type = Character.getType(c);
    return type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK || type == Character.COMBINING_SPACING_MARK;
  }

  public static void clean (@Nullable TdApi.FormattedText text) {
    if (text == null || text.text == null || text.text.isEmpty()) {
      return;
    }
    final String s = text.text;
    final int length = s.length();
    // Fast path: nothing to drop
    int run = 0;
    boolean any = false;
    for (int i = 0; i < length; i++) {
      if (isMark(s.charAt(i))) {
        if (++run > KEEP) {
          any = true;
          break;
        }
      } else {
        run = 0;
      }
    }
    if (!any) {
      return;
    }
    StringBuilder b = new StringBuilder(length);
    int[] newIndex = new int[length + 1];
    run = 0;
    for (int i = 0; i < length; i++) {
      newIndex[i] = b.length();
      char c = s.charAt(i);
      if (isMark(c)) {
        if (++run > KEEP) {
          continue;
        }
      } else {
        run = 0;
      }
      b.append(c);
    }
    newIndex[length] = b.length();
    if (text.entities != null) {
      for (TdApi.TextEntity entity : text.entities) {
        int start = Math.max(0, Math.min(length, entity.offset));
        int end = Math.max(start, Math.min(length, entity.offset + entity.length));
        entity.offset = newIndex[start];
        entity.length = newIndex[end] - newIndex[start];
      }
    }
    text.text = b.toString();
  }
}
