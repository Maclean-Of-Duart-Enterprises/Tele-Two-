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

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Keyboard;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;

/**
 * As Telegram's article editor (rich messages): a full-screen editor for a long message with headings, lists, quotes,
 * code, tables and the usual text styles (written as Markdown, which Telegram turns into a rich message), sent as
 * {@link TdApi.InputMessageRichMessage}. Whether rich messages can be sent is Telegram's call: an error comes back
 * as a toast and the text stays.
 */
public final class XgramArticleEditor {
  private XgramArticleEditor () { }

  public static void open (MessagesController m) {
    final Context context = m.context();
    final boolean m3 = XgramExpressive.isEnabled();
    final int surface = m3 ? XgramExpressive.color(XgramExpressive.SURFACE) : Theme.fillingColor();
    final int onSurface = m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.textAccentColor();
    final int onSurfaceVariant = m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.textDecentColor();
    final int container = m3 ? XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.getColor(ColorId.background);
    final int primary = m3 ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.iconActive);

    final Dialog dialog = new Dialog(context, android.R.style.Theme_DeviceDefault_NoActionBar);
    final LinearLayout root = new LinearLayout(context);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(surface);
    root.setFitsSystemWindows(true);

    // Top bar: ✕ · Article · Send
    LinearLayout bar = new LinearLayout(context);
    bar.setOrientation(LinearLayout.HORIZONTAL);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    ImageView close = icon(context, R.drawable.baseline_close_24, onSurfaceVariant);
    close.setContentDescription(Lang.getString(R.string.Cancel));
    bar.addView(close);
    TextView title = new TextView(context);
    title.setText(Lang.getString(R.string.XgramArticle));
    title.setTextColor(onSurface);
    if (m3) {
      XgramExpressive.applyText(title, XgramExpressive.TS_TITLE_L, false);
    } else {
      title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19f);
      title.setTypeface(Fonts.getRobotoMedium());
    }
    bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    ImageView send = icon(context, R.drawable.deproko_baseline_send_24, primary);
    send.setContentDescription(Lang.getString(R.string.Send));
    bar.addView(send);
    root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(56f)));

    // The text
    final EditText editor = new EditText(context);
    editor.setBackground(null);
    editor.setGravity(Gravity.TOP | Gravity.START);
    editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    editor.setTextColor(onSurface);
    editor.setHintTextColor(onSurfaceVariant);
    editor.setHint(Lang.getString(R.string.XgramArticleHint));
    editor.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17f);
    editor.setPadding(Screen.dp(18f), Screen.dp(8f), Screen.dp(18f), Screen.dp(8f));
    final TdApi.FormattedText current = m.xgramInputView() != null ? m.xgramInputView().getOutputText(false) : null;
    if (current != null && current.text != null) {
      editor.setText(current.text);
    }
    root.addView(editor, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

    // The formatting row: what each button writes around the selection, or at the start of the line
    HorizontalScrollView formatScroll = new HorizontalScrollView(context);
    formatScroll.setHorizontalScrollBarEnabled(false);
    GradientDrawable formatBg = new GradientDrawable();
    formatBg.setColor(container);
    formatScroll.setBackground(formatBg);
    LinearLayout format = new LinearLayout(context);
    format.setOrientation(LinearLayout.HORIZONTAL);
    format.setPadding(Screen.dp(6f), 0, Screen.dp(6f), 0);
    formatScroll.addView(format);
    addFormat(format, editor, "H1", onSurface, () -> linePrefix(editor, "# "));
    addFormat(format, editor, "H2", onSurface, () -> linePrefix(editor, "## "));
    addFormat(format, editor, "B", onSurface, () -> wrap(editor, "**", "**"));
    addFormat(format, editor, "I", onSurface, () -> wrap(editor, "_", "_"));
    addFormat(format, editor, "S", onSurface, () -> wrap(editor, "~~", "~~"));
    addFormat(format, editor, "</>", onSurface, () -> wrap(editor, "`", "`"));
    addFormat(format, editor, "•", onSurface, () -> linePrefix(editor, "- "));
    addFormat(format, editor, "1.", onSurface, () -> linePrefix(editor, "1. "));
    addFormat(format, editor, "❝", onSurface, () -> linePrefix(editor, "> "));
    addFormat(format, editor, "{ }", onSurface, () -> wrap(editor, "```\n", "\n```"));
    addFormat(format, editor, "▦", onSurface, () -> insert(editor, "\n| | |\n|---|---|\n| | |\n"));
    addFormat(format, editor, "∑", onSurface, () -> wrap(editor, "$$", "$$"));
    addFormat(format, editor, "—", onSurface, () -> insert(editor, "\n---\n"));
    root.addView(formatScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(48f)));

    close.setOnClickListener(v -> {
      Keyboard.hide(editor);
      dialog.dismiss();
    });
    send.setOnClickListener(v -> {
      final String text = editor.getText().toString().trim();
      if (text.isEmpty()) {
        return;
      }
      // Users send blocks (Markdown and HTML sources are for bots): the editor's lines become Telegram's page blocks
      final TdApi.InputMessageRichMessage content = new TdApi.InputMessageRichMessage(new TdApi.InputRichMessage(new TdApi.RichMessageSourceBlocks(toBlocks(text)), false, true), true);
      if (m.isDestroyed()) {
        dialog.dismiss();
        return;
      }
      m.send(content, true, tgx.td.Td.newSendOptions(), sent -> UI.post(() -> {
        if (m.xgramInputView() != null) {
          m.xgramInputView().setInput("", false, true);
        }
      }));
      Keyboard.hide(editor);
      dialog.dismiss();
    });

    dialog.setContentView(root);
    final Window window = dialog.getWindow();
    if (window != null) {
      window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
      window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
      window.setStatusBarColor(surface);
      window.setNavigationBarColor(container);
    }
    dialog.show();
    editor.requestFocus();
    editor.setSelection(editor.length());
  }

  /**
   * The editor's text as page blocks: "# " / "## " / "### " headings, "- " and "1. " lists, "> " quotes, ``` code
   * blocks, "$$...$$" formulas, "---" dividers, "| a | b |" tables, and paragraphs (lines together until an empty
   * line); inside them **bold**, _italic_, ~~strikethrough~~ and `code`.
   */
  static TdApi.InputPageBlock[] toBlocks (String text) {
    final java.util.ArrayList<TdApi.InputPageBlock> blocks = new java.util.ArrayList<>();
    final String[] lines = text.split("\n", -1);
    final StringBuilder paragraph = new StringBuilder();
    java.util.ArrayList<TdApi.InputPageBlockListItem> list = null;
    boolean listOrdered = false;
    java.util.ArrayList<String> quote = null;
    java.util.ArrayList<String[]> table = null;
    int i = 0;
    while (i < lines.length) {
      final String raw = lines[i];
      final String line = raw.trim();
      final boolean isListItem = line.startsWith("- ") || line.startsWith("* ") || line.matches("^\\d+[.)] .*");
      final boolean isQuote = line.startsWith(">");
      final boolean isTableRow = line.startsWith("|") && line.endsWith("|") && line.length() > 1;
      // close what this line doesn't continue
      if (paragraph.length() > 0 && (line.isEmpty() || isListItem || isQuote || isTableRow || line.matches("^#{1,6} .*") || line.startsWith("```") || line.equals("---") || line.startsWith("$$"))) {
        blocks.add(new TdApi.InputPageBlockParagraph(inline(paragraph.toString())));
        paragraph.setLength(0);
      }
      if (list != null && !isListItem) {
        blocks.add(new TdApi.InputPageBlockList(list.toArray(new TdApi.InputPageBlockListItem[0])));
        list = null;
      }
      if (quote != null && !isQuote) {
        final java.util.ArrayList<TdApi.InputPageBlock> inner = new java.util.ArrayList<>();
        inner.add(new TdApi.InputPageBlockParagraph(inline(android.text.TextUtils.join("\n", quote))));
        blocks.add(new TdApi.InputPageBlockBlockQuote(inner.toArray(new TdApi.InputPageBlock[0]), new TdApi.RichTextPlain("")));
        quote = null;
      }
      if (table != null && !isTableRow) {
        blocks.add(tableBlock(table));
        table = null;
      }
      if (line.startsWith("```")) {
        final String language = line.substring(3).trim();
        final StringBuilder code = new StringBuilder();
        i++;
        while (i < lines.length && !lines[i].trim().startsWith("```")) {
          if (code.length() > 0) {
            code.append('\n');
          }
          code.append(lines[i]);
          i++;
        }
        blocks.add(new TdApi.InputPageBlockPreformatted(new TdApi.RichTextPlain(code.toString()), language));
        i++;
        continue;
      }
      if (line.startsWith("$$")) {
        String expression = line.substring(2);
        if (expression.endsWith("$$")) {
          expression = expression.substring(0, expression.length() - 2);
        } else {
          final StringBuilder more = new StringBuilder(expression);
          i++;
          while (i < lines.length && !lines[i].trim().endsWith("$$")) {
            more.append('\n').append(lines[i]);
            i++;
          }
          if (i < lines.length) {
            final String last = lines[i].trim();
            more.append('\n').append(last, 0, last.length() - 2);
          }
          expression = more.toString();
        }
        if (!expression.trim().isEmpty()) {
          blocks.add(new TdApi.InputPageBlockMathematicalExpression(expression.trim()));
        }
        i++;
        continue;
      }
      if (line.equals("---")) {
        blocks.add(new TdApi.InputPageBlockDivider());
      } else if (line.matches("^#{1,6} .*")) {
        int level = 0;
        while (level < line.length() && line.charAt(level) == '#') {
          level++;
        }
        final String heading = line.substring(level).trim();
        if (!heading.isEmpty()) {
          blocks.add(new TdApi.InputPageBlockSectionHeading(inline(heading), Math.max(1, Math.min(6, level))));
        }
      } else if (isListItem) {
        final boolean ordered = Character.isDigit(line.charAt(0));
        if (list != null && ordered != listOrdered) {
          blocks.add(new TdApi.InputPageBlockList(list.toArray(new TdApi.InputPageBlockListItem[0])));
          list = null;
        }
        if (list == null) {
          list = new java.util.ArrayList<>();
          listOrdered = ordered;
        }
        final String item = line.substring(line.indexOf(' ') + 1).trim();
        list.add(new TdApi.InputPageBlockListItem(new TdApi.InputPageBlock[] {new TdApi.InputPageBlockParagraph(inline(item))}, false, false, ordered ? list.size() + 1 : 0, ordered ? "1" : ""));
      } else if (isQuote) {
        if (quote == null) {
          quote = new java.util.ArrayList<>();
        }
        quote.add(line.substring(1).trim());
      } else if (isTableRow) {
        if (!line.matches("^\\|[\\s:|-]+\\|$")) { // the |---|---| line under the head
          if (table == null) {
            table = new java.util.ArrayList<>();
          }
          final String[] cells = line.substring(1, line.length() - 1).split("\\|", -1);
          for (int c = 0; c < cells.length; c++) {
            cells[c] = cells[c].trim();
          }
          table.add(cells);
        }
      } else if (!line.isEmpty()) {
        if (paragraph.length() > 0) {
          paragraph.append('\n');
        }
        paragraph.append(raw);
      }
      i++;
    }
    if (paragraph.length() > 0) {
      blocks.add(new TdApi.InputPageBlockParagraph(inline(paragraph.toString())));
    }
    if (list != null) {
      blocks.add(new TdApi.InputPageBlockList(list.toArray(new TdApi.InputPageBlockListItem[0])));
    }
    if (quote != null) {
      blocks.add(new TdApi.InputPageBlockBlockQuote(new TdApi.InputPageBlock[] {new TdApi.InputPageBlockParagraph(inline(android.text.TextUtils.join("\n", quote)))}, new TdApi.RichTextPlain("")));
    }
    if (table != null) {
      blocks.add(tableBlock(table));
    }
    return blocks.toArray(new TdApi.InputPageBlock[0]);
  }

  private static TdApi.InputPageBlock tableBlock (java.util.List<String[]> rows) {
    int columns = 0;
    for (String[] row : rows) {
      columns = Math.max(columns, row.length);
    }
    final TdApi.PageBlockTableCell[][] cells = new TdApi.PageBlockTableCell[rows.size()][];
    for (int r = 0; r < rows.size(); r++) {
      cells[r] = new TdApi.PageBlockTableCell[columns];
      for (int c = 0; c < columns; c++) {
        final String value = c < rows.get(r).length ? rows.get(r)[c] : "";
        cells[r][c] = new TdApi.PageBlockTableCell(inline(value), r == 0, 1, 1, new TdApi.PageBlockHorizontalAlignmentLeft(), new TdApi.PageBlockVerticalAlignmentMiddle());
      }
    }
    return new TdApi.InputPageBlockTable(new TdApi.RichTextPlain(""), cells, true, false, false);
  }

  /** **bold**, _italic_, ~~strikethrough~~ and `code` in a line, as rich text. */
  private static TdApi.RichText inline (String text) {
    final java.util.ArrayList<TdApi.RichText> parts = new java.util.ArrayList<>();
    final StringBuilder plain = new StringBuilder();
    int i = 0;
    while (i < text.length()) {
      String marker = null;
      if (text.startsWith("**", i)) {
        marker = "**";
      } else if (text.startsWith("~~", i)) {
        marker = "~~";
      } else if (text.charAt(i) == '_' || text.charAt(i) == '`') {
        marker = String.valueOf(text.charAt(i));
      }
      if (marker != null) {
        final int end = text.indexOf(marker, i + marker.length());
        if (end > i + marker.length()) {
          if (plain.length() > 0) {
            parts.add(new TdApi.RichTextPlain(plain.toString()));
            plain.setLength(0);
          }
          final String inner = text.substring(i + marker.length(), end);
          final TdApi.RichText innerText = marker.equals("`") ? new TdApi.RichTextPlain(inner) : inline(inner);
          switch (marker) {
            case "**": parts.add(new TdApi.RichTextBold(innerText)); break;
            case "~~": parts.add(new TdApi.RichTextStrikethrough(innerText)); break;
            case "_": parts.add(new TdApi.RichTextItalic(innerText)); break;
            default: parts.add(new TdApi.RichTextFixed(innerText)); break;
          }
          i = end + marker.length();
          continue;
        }
      }
      plain.append(text.charAt(i));
      i++;
    }
    if (plain.length() > 0) {
      parts.add(new TdApi.RichTextPlain(plain.toString()));
    }
    if (parts.size() == 1) {
      return parts.get(0);
    }
    return new TdApi.RichTexts(parts.toArray(new TdApi.RichText[0]));
  }

  private static ImageView icon (Context context, int res, int color) {
    ImageView view = new ImageView(context);
    view.setImageResource(res);
    view.setColorFilter(color);
    view.setScaleType(ImageView.ScaleType.CENTER);
    view.setBackgroundResource(R.drawable.bg_btn_header);
    view.setLayoutParams(new LinearLayout.LayoutParams(Screen.dp(56f), Screen.dp(56f)));
    return view;
  }

  private static void addFormat (LinearLayout row, EditText editor, String label, int color, Runnable action) {
    TextView button = new TextView(row.getContext());
    button.setText(label);
    button.setTextColor(color);
    button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f);
    button.setTypeface(Fonts.getRobotoMedium());
    button.setGravity(Gravity.CENTER);
    button.setBackgroundResource(R.drawable.bg_btn_header);
    button.setOnClickListener(v -> action.run());
    row.addView(button, new LinearLayout.LayoutParams(Screen.dp(48f), ViewGroup.LayoutParams.MATCH_PARENT));
  }

  private static void wrap (EditText editor, String before, String after) {
    final Editable text = editor.getText();
    final int start = Math.max(0, Math.min(editor.getSelectionStart(), editor.getSelectionEnd()));
    final int end = Math.max(0, Math.max(editor.getSelectionStart(), editor.getSelectionEnd()));
    text.insert(end, after);
    text.insert(start, before);
    if (start == end) {
      editor.setSelection(start + before.length());
    } else {
      editor.setSelection(start + before.length(), end + before.length());
    }
  }

  private static void linePrefix (EditText editor, String prefix) {
    final Editable text = editor.getText();
    final int cursor = Math.max(0, editor.getSelectionStart());
    int lineStart = cursor;
    while (lineStart > 0 && text.charAt(lineStart - 1) != '\n') {
      lineStart--;
    }
    text.insert(lineStart, prefix);
    editor.setSelection(cursor + prefix.length());
  }

  private static void insert (EditText editor, String what) {
    final int cursor = Math.max(0, editor.getSelectionStart());
    editor.getText().insert(cursor, what);
    editor.setSelection(cursor + what.length());
  }

  /** The editor's button in the message box shows for this chat (not secret, can write). */
  public static boolean canOpen (@Nullable MessagesController m) {
    return m != null && !m.isSecretChat() && m.getChatId() != 0;
  }

  static void toast (int res) {
    UI.showToast(res, Toast.LENGTH_SHORT);
  }
}
