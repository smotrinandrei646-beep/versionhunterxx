package com.versionhunterx.core

/** Человеческие описания рискованных разрешений. level: 1 — внимание, 2 — важно, 3 — очень чувствительно. */
object PermissionExplainer {
    private val map = mapOf(
        "READ_SMS" to ("Читает твои SMS (коды из банков и сервисов)" to 3),
        "RECEIVE_SMS" to ("Перехватывает входящие SMS" to 3),
        "SEND_SMS" to ("Отправляет SMS (может быть платным)" to 3),
        "BIND_ACCESSIBILITY_SERVICE" to ("Спецвозможности: видит экран и может нажимать за тебя" to 3),
        "BIND_DEVICE_ADMIN" to ("Права администратора устройства (трудно удалить)" to 3),
        "REQUEST_INSTALL_PACKAGES" to ("Может устанавливать другие приложения" to 3),
        "MANAGE_EXTERNAL_STORAGE" to ("Полный доступ ко всем файлам" to 2),
        "SYSTEM_ALERT_WINDOW" to ("Рисует поверх других приложений (риск фишинга)" to 2),
        "READ_CALL_LOG" to ("Читает журнал звонков" to 2),
        "RECORD_AUDIO" to ("Записывает звук с микрофона" to 2),
        "READ_CONTACTS" to ("Читает контакты" to 2),
        "ACCESS_FINE_LOCATION" to ("Точное местоположение" to 2),
        "ACCESS_BACKGROUND_LOCATION" to ("Местоположение в фоне" to 2),
        "CAMERA" to ("Доступ к камере" to 1),
        "READ_PHONE_STATE" to ("Данные о телефоне и номере" to 1),
        "QUERY_ALL_PACKAGES" to ("Видит список всех установленных приложений" to 1),
        "READ_EXTERNAL_STORAGE" to ("Читает файлы на накопителе" to 1),
        "POST_NOTIFICATIONS" to ("Показывает уведомления" to 0)
    )

    fun explain(permission: String): PermInfo? {
        val key = permission.substringAfterLast('.')
        val (text, level) = map[key] ?: return null
        return if (level == 0) null else PermInfo(permission, text, level)
    }
}
