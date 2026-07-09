# SshHub

SSH-клиент для Android с современным Material Design 3 интерфейсом. Управляй своими серверами прямо с телефона.

## Возможности

- **Подключение по SSH** — пароль или приватный ключ
- **Панель управления** — real-time мониторинг CPU, RAM, диска, температуры, uptime
- **Интерактивный терминал** — полноценная shell-сессия с поддержкой ANSI-цветов
- **Диск** — просмотр крупнейших директорий по кнопке (не нагружает авто-рефреш)
- **Копирование текста** — выделение и копирование из терминала
- **Несколько серверов** — сохраняй и переключайся между серверами
- **Material Design 3** — Dynamic Color на Android 12+, фиолетовая тема на старых версиях

## Технологии

- **Kotlin** + **Jetpack Compose** — современный UI без XML
- **Material Design 3** — Material You на Android 12+
- **JSch** — SSH-клиент (чистый Java, без нативных библиотек)
- **DataStore Preferences** — хранение конфигов серверов
- **MVVM** — разделение логики и UI через ViewModel + StateFlow

## Сборка

```bash
export JAVA_HOME=/path/to/jdk
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleRelease
```

Готовый APK: `app/build/outputs/apk/release/app-release.apk`

## Требования

- Android 8.0 (API 26) и выше

## Лицензия

MIT