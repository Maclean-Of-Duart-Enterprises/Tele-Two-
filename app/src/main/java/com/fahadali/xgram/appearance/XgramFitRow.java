/*
 * This file is a part of XGram, a fork of Telegram X
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.fahadali.xgram.appearance;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/**
 * A horizontal row of fixed-width buttons that narrows its buttons and gaps evenly when the screen gives it less
 * room than they need (the photo editor's tool pill between Back and Send on narrow screens), never below 36dp each.
 */
public class XgramFitRow extends LinearLayout {
  private int[] baseWidths, baseLeft, baseRight;

  public XgramFitRow (Context context) {
    super(context);
    setOrientation(HORIZONTAL);
  }

  private void remember () {
    int n = getChildCount();
    if (baseWidths != null && baseWidths.length == n) {
      return;
    }
    baseWidths = new int[n];
    baseLeft = new int[n];
    baseRight = new int[n];
    for (int i = 0; i < n; i++) {
      LayoutParams lp = (LayoutParams) getChildAt(i).getLayoutParams();
      baseWidths[i] = lp.width;
      baseLeft[i] = lp.leftMargin;
      baseRight[i] = lp.rightMargin;
    }
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    remember();
    int natural = getPaddingLeft() + getPaddingRight();
    boolean fixed = true;
    for (int i = 0; i < baseWidths.length; i++) {
      if (getChildAt(i).getVisibility() == View.GONE) continue;
      if (baseWidths[i] <= 0) { fixed = false; break; }
      natural += baseWidths[i] + baseLeft[i] + baseRight[i];
    }
    float scale = 1f;
    if (fixed && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
      int avail = MeasureSpec.getSize(widthMeasureSpec);
      if (natural > avail && natural > 0) {
        scale = (float) avail / natural;
      }
    }
    final float density = getResources().getDisplayMetrics().density;
    for (int i = 0; i < baseWidths.length; i++) {
      LayoutParams lp = (LayoutParams) getChildAt(i).getLayoutParams();
      if (baseWidths[i] > 0) {
        lp.width = Math.max(Math.round(36 * density), (int) (baseWidths[i] * scale));
      }
      lp.leftMargin = (int) (baseLeft[i] * scale);
      lp.rightMargin = (int) (baseRight[i] * scale);
    }
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
  }
}
