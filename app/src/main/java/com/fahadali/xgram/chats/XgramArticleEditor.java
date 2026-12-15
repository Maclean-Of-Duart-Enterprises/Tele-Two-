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
    addFormat(format, editor, "∑", onSurface, () -> wrap(editor, "$", "$"));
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
      final TdApi.InputMessageRichMessage content = new TdApi.InputMessageRichMessage(new TdApi.InputRichMessage(new TdApi.RichMessageSourceMarkdown(text), false, true), true);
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
