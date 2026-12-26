package com.example.tyuiuclient

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup

/** An ordinary OAuth hyperlink inside course content does not mean the session expired. */
internal fun isEduconLoginPage(html: String, finalUrl: String): Boolean {
    val url = finalUrl.toHttpUrlOrNull()
    if (url?.host == "sso.tyuiu.ru") return true
    if (url?.host == "educon2.tyuiu.ru" && url.encodedPath == "/login/index.php") return true
    val doc = Jsoup.parse(html)
    return doc.selectFirst("body#page-login-index, form#login input[name=password], form[action*=login-actions/authenticate]") != null
}

internal fun ssoHttpErrorMessage(code: Int): String = when (code) {
    400 -> "Сервер входа ТИУ отклонил запрос (HTTP 400). Попробуйте ещё раз. Если ошибка повторится, проверьте вход на сайте Educon."
    429 -> "Слишком много попыток входа (HTTP 429). Подождите и повторите позже."
    in 500..599 -> "Сервер входа ТИУ временно недоступен (HTTP $code). Попробуйте позже."
    else -> "Ошибка авторизации: HTTP $code. Попробуйте ещё раз."
}