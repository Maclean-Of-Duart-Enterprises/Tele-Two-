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
package com.fahadali.xgram.compose.pages

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.navigation.ViewController
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.theme.Theme
import org.thunderdog.challegram.tool.Strings
import org.thunderdog.challegram.tool.UI
import org.thunderdog.challegram.ui.PasswordController
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * XGram: a channel's earnings, like official Telegram's Monetization page: Stars (paid posts, reactions,
 * subscriptions) and TON (ad revenue): earned in all, the balance, what can be taken out, Withdraw (with the two-step
 * verification password, on Fragment), and the Stars transactions. The chat comes in the page's key.
 */
@Composable
fun ChannelRevenuePage() {
  val host = LocalXgramHost.current
  val tdlib = host.tdlib
  val chatId = remember { host.highlightKey?.toLongOrNull() ?: 0L }
  val owner = remember { TdApi.MessageSenderChat(chatId) }
  var stars by remember { mutableStateOf<TdApi.StarRevenueStatistics?>(null) }
  var starsFailed by remember { mutableStateOf(false) }
  var ton by remember { mutableStateOf<TdApi.ChatRevenueStatistics?>(null) }
  var tonFailed by remember { mutableStateOf(false) }
  var transactions by remember { mutableStateOf<Array<TdApi.StarTransaction>?>(null) }

  LaunchedEffect(host.version) {
    val dark = Theme.isDark()
    tdlib.send(TdApi.GetStarRevenueStatistics(owner, dark)) { result, error ->
      UI.post { stars = result; starsFailed = error != null }
    }
    tdlib.send(TdApi.GetChatRevenueStatistics(chatId, dark)) { result, error ->
      UI.post { ton = result; tonFailed = error != null }
    }
    tdlib.send(TdApi.GetStarTransactions(owner, "", null, "", 50)) { result, _ ->
      UI.post { transactions = result?.transactions ?: emptyArray() }
    }
  }

  SettingsPage(title = str(R.string.XgramRevenue)) {
    // Stars
    header(R.string.XgramRevenueStars)
    val starData = stars
    if (starData == null && !starsFailed) {
      loading("stars")
    } else if (starData == null) {
      description(s(R.string.XgramRevenueNone), "stars-none")
    } else {
      val status = starData.status
      group("stars") {
        value(1, s(R.string.XgramRevenueAvailable), "⭐ " + Strings.buildCounter(status.availableAmount.starCount), icon = R.drawable.baseline_star_24) { }
        value(2, s(R.string.XgramRevenueBalance), "⭐ " + Strings.buildCounter(status.currentAmount.starCount)) { }
        value(3, s(R.string.XgramRevenueTotal), "⭐ " + Strings.buildCounter(status.totalAmount.starCount)) { }
        val waiting = status.nextWithdrawalIn > 0
        val canWithdraw = status.withdrawalEnabled && status.availableAmount.starCount > 0 && !waiting
        action(
          4, s(R.string.XgramRevenueWithdraw),
          when {
            waiting -> s(R.string.XgramRevenueWithdrawIn, Lang.getDuration(status.nextWithdrawalIn))
            !status.withdrawalEnabled -> s(R.string.XgramRevenueWithdrawOff)
            else -> s(R.string.XgramRevenueWithdrawInfo)
          },
          icon = R.drawable.baseline_open_in_browser_24, enabled = canWithdraw
        ) {
          withPassword(host.controller) { c, password ->
            tdlib.send(TdApi.GetStarWithdrawalUrl(owner, status.availableAmount.starCount, password)) { url, error ->
              UI.post { openOrFail(tdlib, c, url, error) }
            }
          }
        }
      }
    }

    // TON
    val tonData = ton
    if (tonData != null && tonData.revenueAmount.totalAmount > 0) {
      header(R.string.XgramRevenueTon)
      val amount = tonData.revenueAmount
      group("ton") {
        value(11, s(R.string.XgramRevenueAvailable), tonText(amount.availableAmount, amount.cryptocurrency, tonData.usdRate)) { }
        value(12, s(R.string.XgramRevenueBalance), tonText(amount.balanceAmount, amount.cryptocurrency, tonData.usdRate)) { }
        value(13, s(R.string.XgramRevenueTotal), tonText(amount.totalAmount, amount.cryptocurrency, tonData.usdRate)) { }
        action(14, s(R.string.XgramRevenueWithdraw), if (amount.withdrawalEnabled) s(R.string.XgramRevenueWithdrawInfo) else s(R.string.XgramRevenueWithdrawOff),
          icon = R.drawable.baseline_open_in_browser_24, enabled = amount.withdrawalEnabled && amount.availableAmount > 0) {
          withPassword(host.controller) { c, password ->
            tdlib.send(TdApi.GetChatRevenueWithdrawalUrl(chatId, password)) { url, error ->
              UI.post { openOrFail(tdlib, c, url, error) }
            }
          }
        }
      }
    } else if (tonData == null && !tonFailed) {
      loading("ton")
    }

    // Stars transactions
    val list = transactions
    if (list != null && list.isNotEmpty()) {
      header(R.string.XgramStarsHistory)
      group("history") {
        list.forEachIndexed { index, transaction ->
          val count = transaction.starAmount.starCount
          val sign = if (count > 0) "+" else ""
          val date = Lang.dateYearShortTime(transaction.date.toLong(), TimeUnit.SECONDS)
          value(100 + index, "${describeRevenue(transaction)} · $date", "$sign${Strings.buildCounter(count)} ⭐", key = "t_" + transaction.id) { }
        }
      }
    }
    description(R.string.XgramRevenueInfo)
  }
}

/** Nanotons as "12.34 TON (≈ $56.78)". */
private fun tonText(nano: Long, currency: String, usdRate: Double): String {
  val value = nano / 1_000_000_000.0
  val text = String.format(Locale.US, "%.2f %s", value, currency.ifEmpty { "TON" })
  return if (usdRate > 0) text + String.format(Locale.US, " (≈ $%.2f)", value * usdRate) else text
}

private fun describeRevenue(transaction: TdApi.StarTransaction): String {
  val name = transaction.type?.javaClass?.simpleName?.removePrefix("StarTransactionType") ?: return s(R.string.XgramStars)
  val text = name.replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase().replaceFirstChar { it.uppercase() }
  return if (transaction.isRefund) s(R.string.XgramStarsRefund, text) else text
}

/** Withdrawals need the two-step verification password (Telegram's own password screen asks for it). */
private fun withPassword(context: ViewController<*>, onPassword: (ViewController<*>, String) -> Unit) {
  val tdlib = context.tdlib()
  tdlib.send(TdApi.GetPasswordState()) { state, error ->
    UI.post {
      when {
        state == null -> UI.showError(error)
        !state.hasPassword -> UI.showToast(R.string.XgramRevenueNeedPassword, Toast.LENGTH_LONG)
        else -> {
          val controller = PasswordController(context.context(), tdlib)
          controller.setArguments(PasswordController.Args(PasswordController.MODE_CUSTOM_CONFIRM, state).setConfirmDelegate(object : PasswordController.CustomConfirmDelegate {
            override fun needNext(): Boolean = false
            override fun onPasswordConfirmed(c: ViewController<*>, password: String) {
              c.navigateBack()
              onPassword(context, password)
            }
          }))
          context.navigateTo(controller)
        }
      }
    }
  }
}

private fun openOrFail(tdlib: Tdlib, c: ViewController<*>, url: TdApi.HttpUrl?, error: TdApi.Error?) {
  if (url != null) {
    tdlib.ui().openUrl(c, url.url, null)
  } else {
    UI.showError(error)
  }
}
