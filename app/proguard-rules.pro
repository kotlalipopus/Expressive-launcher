# Служба вызывается системой по имени из манифеста, R8 сам сохранит её через манифест.
# Метод скрытого API вызывается через рефлексию — его нужно оставить:
-keep class android.app.StatusBarManager { *; }
-dontwarn android.app.StatusBarManager

# Изолированная обёртка RuntimeShader (Android 13+): не даём R8 встраивать её в вызывающие классы, чтобы Android 8–12 не падали с VerifyError.
-keep class com.example.expressivelauncher.ui.settings.SupportAgslApi33 { *; }
