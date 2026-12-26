package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test

class EduconAuthTest {
    @Test fun `assignment with OAuth hyperlink remains an assignment`() {
        assertFalse(isEduconLoginPage("<body id='page-mod-assign-view'><a href='/auth/oauth2/login.php'>Ссылка</a></body>", "https://educon2.tyuiu.ru/mod/assign/view.php?id=17"))
    }
    @Test fun `actual Moodle login and SSO redirect are recognized`() {
        assertTrue(isEduconLoginPage("", "https://educon2.tyuiu.ru/login/index.php"))
        assertTrue(isEduconLoginPage("", "https://sso.tyuiu.ru/realms/tiu/login-actions/authenticate"))
        assertTrue(isEduconLoginPage("<body id='page-login-index'></body>", "https://educon2.tyuiu.ru/mod/assign/view.php?id=17"))
    }
    @Test fun `HTTP400 is not wrongly attributed to invalid credentials`() {
        val message = ssoHttpErrorMessage(400)
        assertTrue(message.contains("HTTP 400"))
        assertTrue(message.contains("Попробуйте ещё раз"))
        assertFalse(message.contains("Неверный логин"))
    }
}