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

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.tool.Screen;

import me.vkryl.android.AnimatorUtils;

/**
 * As Telegram (ChatSelectionReactionMenuOverlay): while exactly one message is selected, the reactions pill floats
 * just above it and follows it as the chat scrolls; a reaction there reacts and ends the selection. The overlay takes
 * no touches outside the pill.
 */
public final class XgramSelectionReactions {
  public interface Host {
    /** The pill for {@code msg}, or null when it takes no reactions. */
    @Nullable View newPill (TGMessage msg);
  }

  private final ViewGroup parent;
  private final Host host;
  private @Nullable FrameLayout overlay;
  private @Nullable View pill;
  private @Nullable TGMessage message;
  private final int[] tmp = new int[2], tmp2 = new int[2];
  private final ViewTreeObserver.OnPreDrawListener follow = () -> {
    place();
    return true;
  };
  private boolean following;

  public XgramSelectionReactions (ViewGroup parent, Host host) {
    this.parent = parent;
    this.host = host;
  }

  /** The one selected message, or null (none, or more than one). */
  public void setMessage (@Nullable TGMessage msg) {
    if (msg != null && msg.isDestroyed()) {
      msg = null;
    }
    if (this.message == msg) {
      return;
    }
    this.message = msg;
    final View oldPill = pill;
    pill = null;
    if (oldPill != null) {
      oldPill.animate().cancel();
      oldPill.animate().alpha(0f).scaleX(.8f).scaleY(.8f).setDuration(120L).withEndAction(() -> {
        if (overlay != null) {
          overlay.removeView(oldPill);
        }
      }).start();
    }
    View newPill = msg != null ? host.newPill(msg) : null;
    if (newPill == null) {
      setFollowing(false);
      return;
    }
    if (overlay == null) {
      overlay = new FrameLayout(parent.getContext());
      overlay.setClipChildren(false);
      overlay.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      parent.addView(overlay);
    }
    pill = newPill;
    newPill.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    newPill.setAlpha(0f);
    newPill.setScaleX(.8f);
    newPill.setScaleY(.8f);
    overlay.addView(newPill);
    setFollowing(true);
    newPill.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180L).setInterpolator(AnimatorUtils.OVERSHOOT_INTERPOLATOR).start();
  }

  public void destroy () {
    setMessage(null);
    setFollowing(false);
  }

  private void setFollowing (boolean following) {
    if (this.following == following) {
      return;
    }
    this.following = following;
    if (following) {
      parent.getViewTreeObserver().addOnPreDrawListener(follow);
    } else {
      parent.getViewTreeObserver().removeOnPreDrawListener(follow);
    }
  }

  /** Above the message, at its side (the bubble's), inside the chat; hidden while the message is off screen. */
  private void place () {
    final View pill = this.pill;
    final TGMessage msg = this.message;
    if (pill == null || msg == null || overlay == null) {
      return;
    }
    final View view = msg.findCurrentView();
    if (view == null || !view.isShown() || view.getWindowToken() == null || pill.getWidth() == 0) {
      if (pill.getVisibility() != View.INVISIBLE) {
        pill.setVisibility(View.INVISIBLE);
      }
      return;
    }
    overlay.getLocationInWindow(tmp);
    view.getLocationInWindow(tmp2);
    final int margin = Screen.dp(12f);
    final int viewLeft = tmp2[0] - tmp[0], viewTop = tmp2[1] - tmp[1];
    final boolean right = msg.useBubbles() && msg.isOutgoingBubble() != org.thunderdog.challegram.core.Lang.rtl();
    float x = right ? viewLeft + view.getWidth() - margin - pill.getWidth() : viewLeft + margin;
    x = Math.max(margin, Math.min(x, overlay.getWidth() - margin - pill.getWidth()));
    float y = viewTop - pill.getHeight() - Screen.dp(4f);
    if (y < margin) {
      y = Math.min(viewTop + view.getHeight() + Screen.dp(4f), overlay.getHeight() - pill.getHeight() - margin); // no room above: under it
    }
    final boolean visible = viewTop + view.getHeight() > 0 && viewTop < overlay.getHeight();
    pill.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
    pill.setPivotX(right ? pill.getWidth() : 0);
    pill.setPivotY(pill.getHeight());
    if (pill.getTranslationX() != x || pill.getTranslationY() != y) {
      pill.setTranslationX(x);
      pill.setTranslationY(y);
    }
  }
}
