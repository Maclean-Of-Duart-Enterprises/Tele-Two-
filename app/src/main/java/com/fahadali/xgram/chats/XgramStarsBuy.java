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

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.UI;

import java.util.Currency;

/**
 * Buying Stars: Telegram's packages (Stars and their price), then Telegram's payment page for the one picked. When
 * Telegram only offers an in-app card form (which XGram doesn't have), Fragment (pay with TON) is offered instead.
 */
public final class XgramStarsBuy {
  private XgramStarsBuy () { }

  public static final String FRAGMENT_URL = "https://fragment.com/stars/buy";

  /** "$1.99" from Telegram's amount (in the currency's smallest units). */
  public static String price (@NonNull TdApi.StarPaymentOption option) {
    try {
      Currency currency = Currency.getInstance(option.currency);
      int digits = Math.max(0, currency.getDefaultFractionDigits());
      double value = option.amount / Math.pow(10, digits);
      java.text.NumberFormat format = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.getDefault());
      format.setCurrency(currency);
      format.setMaximumFractionDigits(digits);
      format.setMinimumFractionDigits(digits);
      return format.format(value);
    } catch (Throwable t) {
      return option.amount + " " + option.currency;
    }
  }

  /** Telegram's payment for this package: its page when it has one, Fragment otherwise. */
  public static void buy (@NonNull ViewController<?> c, @NonNull TdApi.StarPaymentOption option) {
    TdApi.InputInvoice invoice = new TdApi.InputInvoiceTelegram(new TdApi.TelegramPaymentPurposeStars(option.currency, option.amount, option.starCount, 0));
    c.tdlib().send(new TdApi.GetPaymentForm(invoice, null), (form, error) -> UI.post(() -> {
      if (c.isDestroyed()) {
        return;
      }
      if (error != null) {
        Log.w(Log.TAG_ACCOUNTS, "Stars: payment form error: %s", error.message);
        offerFragment(c, Lang.getString(R.string.XgramStarsBuyNoForm));
        return;
      }
      if (!(form.type instanceof TdApi.PaymentFormTypeRegular)) {
        Log.w(Log.TAG_ACCOUNTS, "Stars: payment form type %s", form.type != null ? form.type.getClass().getSimpleName() : "none");
        offerFragment(c, Lang.getString(R.string.XgramStarsBuyNoForm));
        return;
      }
      TdApi.PaymentFormTypeRegular regular = (TdApi.PaymentFormTypeRegular) form.type;
      Log.w(Log.TAG_ACCOUNTS, "Stars: provider %s, %d other ways", regular.paymentProvider != null ? regular.paymentProvider.getClass().getSimpleName() : "none", regular.additionalPaymentOptions != null ? regular.additionalPaymentOptions.length : 0);
      if (regular.paymentProvider instanceof TdApi.PaymentProviderOther) {
        open(c, ((TdApi.PaymentProviderOther) regular.paymentProvider).url);
        return;
      }
      if (regular.additionalPaymentOptions != null && regular.additionalPaymentOptions.length > 0) {
        // Telegram's other ways to pay (web pages), and Fragment
        int count = regular.additionalPaymentOptions.length;
        int[] ids = new int[count + 1];
        String[] titles = new String[count + 1];
        for (int i = 0; i < count; i++) {
          ids[i] = i + 1;
          titles[i] = regular.additionalPaymentOptions[i].title;
        }
        ids[count] = R.id.btn_xgramStarsFragment;
        titles[count] = Lang.getString(R.string.XgramStarsBuyFragment);
        c.showOptions(Lang.getString(R.string.XgramStarsBuyHow, option.starCount), ids, titles, null, null, (v, id) -> {
          if (id == R.id.btn_xgramStarsFragment) {
            open(c, FRAGMENT_URL);
          } else if (id >= 1 && id <= count) {
            open(c, regular.additionalPaymentOptions[id - 1].url);
          }
          return true;
        });
        return;
      }
      // Stripe or Smart Glocal: a card form in the app, which XGram doesn't have
      offerFragment(c, Lang.getString(R.string.XgramStarsBuyCardOnly));
    }));
  }

  /**
   * Pays an invoice (a bot's, a mini app's, a t.me/$ link): Stars right here after asking, anything else on Telegram's
   * payment page. [onClosed] gets paid, pending (on the page), cancelled or failed.
   */
  public static void payInvoice (@NonNull ViewController<?> c, @NonNull TdApi.InputInvoice invoice, @androidx.annotation.Nullable me.vkryl.core.lambda.RunnableData<String> onClosed) {
    final me.vkryl.core.lambda.RunnableData<String> closed = status -> {
      if (onClosed != null) {
        onClosed.runWithData(status);
      }
    };
    c.tdlib().send(new TdApi.GetPaymentForm(invoice, null), (form, error) -> UI.post(() -> {
      if (c.isDestroyed()) {
        return;
      }
      if (error != null || form == null) {
        if (error != null) {
          UI.showError(error);
        }
        closed.runWithData("failed");
        return;
      }
      if (form.type instanceof TdApi.PaymentFormTypeStars) {
        long stars = ((TdApi.PaymentFormTypeStars) form.type).starCount;
        String title = form.productInfo != null ? form.productInfo.title : "";
        c.showOptions(Lang.getString(R.string.XgramMiniAppPayStars, title, stars),
          new int[] {R.id.btn_xgramMiniPay, R.id.btn_cancel},
          new String[] {Lang.getString(R.string.XgramMiniAppPayStarsYes, stars), Lang.getString(R.string.Cancel)},
          new int[] {ViewController.OptionColor.BLUE, ViewController.OptionColor.NORMAL},
          new int[] {R.drawable.baseline_premium_star_24, R.drawable.baseline_cancel_24}, (v, id) -> {
            if (id == R.id.btn_xgramMiniPay) {
              c.tdlib().send(new TdApi.SendPaymentForm(invoice, form.id, "", "", null, 0), (result, payError) -> UI.post(() -> {
                if (payError != null) {
                  UI.showError(payError);
                  closed.runWithData("failed");
                } else {
                  UI.showToast(R.string.XgramPaid, android.widget.Toast.LENGTH_SHORT);
                  closed.runWithData(result != null && result.success ? "paid" : "pending");
                }
              }));
            } else {
              closed.runWithData("cancelled");
            }
            return true;
          });
      } else if (form.type instanceof TdApi.PaymentFormTypeRegular && ((TdApi.PaymentFormTypeRegular) form.type).paymentProvider instanceof TdApi.PaymentProviderOther) {
        open(c, ((TdApi.PaymentProviderOther) ((TdApi.PaymentFormTypeRegular) form.type).paymentProvider).url);
        closed.runWithData("pending");
      } else {
        UI.showToast(R.string.XgramMiniAppNoPayments, android.widget.Toast.LENGTH_SHORT);
        closed.runWithData("failed");
      }
    }));
  }

  public static void offerFragment (@NonNull ViewController<?> c, @NonNull String why) {
    c.showOptions(why,
      new int[] {R.id.btn_xgramStarsFragment, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramStarsBuyFragment), Lang.getString(R.string.Cancel)},
      null, new int[] {R.drawable.baseline_open_in_browser_24, R.drawable.baseline_cancel_24}, (v, id) -> {
        if (id == R.id.btn_xgramStarsFragment) {
          open(c, FRAGMENT_URL);
        }
        return true;
      });
  }

  private static void open (ViewController<?> c, String url) {
    c.tdlib().ui().openUrl(c, url, null);
  }
}
