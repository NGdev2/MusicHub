<div align="center">
  <img src="docs/logo.svg" width="128" height="128" alt="MusicHub">
  <h1>MusicHub</h1>
  <p><strong>Музыка онлайн и офлайн. Лаконичный аудиоплеер для Android.</strong></p>
  <p>Поиск, воспроизведение аудиопотока YouTube и локальная медиатека — в одном приложении.</p>
  <p>
    <img src="https://img.shields.io/badge/version-0.2.11-75E6B5?style=flat-square" alt="Version 0.2.11">
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+">
    <img src="https://img.shields.io/badge/Kotlin-2.3.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin">
    <img src="https://img.shields.io/badge/Jetpack-Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  </p>
  <p><a href="#галерея">Галерея</a> · <a href="#установка">Установка</a> · <a href="#сборка">Сборка</a> · <a href="#релиз-для-rustore">Релиз для RuStore</a> · <a href="#архитектура">Архитектура</a> · <a href="CHANGELOG.md">Что нового</a></p>
</div>

---

## Галерея

<p align="center">
  <img src="docs/images/search.webp" width="240" alt="Быстрый поиск музыки в MusicHub">
  <img src="docs/images/player.webp" width="240" alt="Удобный аудиоплеер MusicHub">
  <img src="docs/images/library.webp" width="240" alt="Офлайн-медиатека MusicHub">
</p>

<p align="center"><sub>Промоматериалы, подготовленные для RuStore на основе экранов MusicHub. Внешний вид отдельных элементов в актуальной сборке может отличаться.</sub></p>

## Возможности

| | |
| --- | --- |
| **Поиск** | Обложки, исполнители и каналы, длительность, сортировка и страницы по 10, 20, 30 или 50 треков. |
| **Плеер** | Перемотка, очередь, повтор, перемешивание, мини-плеер и анимированный индикатор воспроизведения. |
| **Офлайн-медиатека** | Сохранение аудио и обложек на устройстве, сортировка, размер файлов и воспроизведение без интернета. |
| **Фоновое аудио** | Воспроизведение при выключенном экране, управление из уведомлений, с экрана блокировки и гарнитуры. |
| **Интерфейс** | Material 3, тёмная, светлая и системная темы. Фон высокого качества адаптируется к размеру окна. |
| **Настройки** | Опциональное автосохранение, восстановление очереди и позиции, экспорт диагностических логов. |

MusicHub извлекает аудио на устройстве: собственный сервер и регистрация в приложении не требуются. Видеопоток не воспроизводится и не скачивается.

## Установка

### Из готового APK

Подписанный установочный APK версии 0.2.11 подготовлен. После публикации его можно будет получить в разделе [Releases](../../releases). Сведения о проверенном файле: [описание релиза](docs/RELEASE_NOTES.md) и [SHA-256](docs/releases/v0.2.11.sha256). До появления файла в Releases используйте предоставленный разработчиком APK либо соберите его по инструкции ниже.

1. Передайте APK на Android-устройство (Android 8.0 или новее).
2. Откройте файл и разрешите установку из используемого источника, если Android запросит это.
3. Установите и запустите MusicHub.

Для установки через USB включите параметры разработчика и отладку по USB, подключите телефон и подтвердите запрос авторизации.

### Из исходников — быстрый старт

На macOS или Linux:

```bash
git clone https://github.com/Trelamid/MusicHub.git
cd MusicHub
make plan
make run
```

Для закрытого репозитория требуется доступ к GitHub. Если копия уже есть, выполните `git pull --ff-only` и `make run`.

`make run` подготавливает инструменты, запускает JVM-тесты, собирает debug APK, устанавливает его на подключённый телефон и открывает MusicHub.

Если всё необходимое уже скачано:

```bash
make run OFFLINE=1
```

## Сборка

### Требования

| Компонент | Версия |
| --- | --- |
| JDK | 17 |
| Gradle | 8.13 |
| Android Gradle Plugin | 8.13.2 |
| Kotlin / KSP | 2.3.21 / 2.3.15 |
| Android SDK | compile SDK 36.1, target SDK 36 |
| SDK Build Tools | 35.0.0 |
| Минимальный Android | 8.0 (API 26) |

Для автоматической настройки нужны Make, Bash, Python 3, curl, unzip и tar. Поддерживаются macOS Intel/Apple Silicon и Linux x86-64; для Linux ARM требуется совместимый установленный SDK. Скрипт использует существующие компоненты Android Studio, Unity Android Build Support и локальные кэши. Android Studio, NDK, эмулятор и образы системы устанавливать не требуется.

### Debug APK

```bash
make build
```

Результат: `app/build/outputs/apk/debug/app-debug.apk`. Файл подписан отладочным ключом и подходит для локального тестирования и передачи на другое устройство.

```bash
make install APK=app/build/outputs/apk/debug/app-debug.apk
```

На macOS открыть папку с APK: `open app/build/outputs/apk/debug`.

### Команды разработчика

| Команда | Назначение |
| --- | --- |
| `make plan` | Проверка JDK, SDK, Gradle и наличия кэшей без скачивания |
| `make setup` | Подготовка инструментов и проверка версии Gradle |
| `make build` | Сборка debug APK |
| `make release` | Тесты, release-сборка, подпись постоянным ключом и проверка APK |
| `make run` | Тесты, сборка, установка и запуск |
| `make install APK=/path/to/app.apk` | Установка готового APK и запуск через ADB без сборки |
| `make test` | JVM-тесты |
| `make check` | JVM-тесты, Android Lint и debug-сборка |
| `make tools-test` | Тесты скрипта установки и сборки |
| `make device-test` | Инструментальные тесты на подключённом устройстве |
| `make live-test MUSICHUB_LIVE_QUERY="test query"` | Проверка реального поиска и метаданных аудио с доступом к сети |

<details>
<summary><strong>Настройка инструментов и офлайн-режима</strong></summary>

- `OFFLINE=1` использует только доступные SDK, JDK, Gradle и зависимости; при отсутствии компонентов завершает работу с ошибкой. Это не сетевой sandbox для сторонних скриптов.
- Если компонентов не хватает, выполните сборку с интернетом. Точный объём недостающих Maven-зависимостей заранее не определяется.
- `ANDROID_HOME`, `JAVA_HOME`, `GRADLE_HOME`, `UNITY_EDITOR_ROOT`, `UNITY_ANDROID_PLAYER`, `ANDROID_STUDIO_HOME` позволяют указать существующие инструменты.
- Путь SDK в `local.properties` должен совпадать с явно заданным `ANDROID_HOME`.
- Если лицензии Android SDK уже прочитаны и приняты, можно использовать `make run ACCEPT_ANDROID_LICENSES=1`.
- Выбор телефона: `make run ANDROID_SERIAL=SERIAL`. Для установки готового APK можно указать `ADB=/path/to/adb` без полного SDK.
- При использовании Gradle напрямую укажите JDK 17 и Android SDK из вывода `make plan`. В Windows с настроенными JDK/SDK можно использовать `gradlew.bat :app:assembleDebug`; Make-скрипт рассчитан на macOS/Linux.

</details>

## Релиз для RuStore

Для публикации нужен APK, подписанный постоянным релизным ключом. Текущая версия: **0.2.11**, `versionCode = 16`, пакет `com.musichub`.

```bash
make release
```

При наличии ключа `~/MusicHub-release.jks` (alias `musichub`) команда автоматически собирает и проверяет подписанный APK. Результат: `app/build/outputs/signed/MusicHub-v0.2.11.apk`. Если ключ ещё не создан, сначала выполните шаг создания ключа из инструкции. Для сборки из локального кэша используйте `make release OFFLINE=1`.

**[Полная инструкция: ключ, сборка, подпись APK и публикация в RuStore →](docs/RELEASE.md)**

> Не публикуйте debug APK вместо релизного. Для обновлений используйте прежний ключ подписи и увеличивайте `versionCode`. Удаление debug-версии перед установкой APK с другим сертификатом удалит локальную медиатеку и настройки.

## Архитектура

```mermaid
flowchart TD
    UI["Jetpack Compose · Material 3"] --> VM["ViewModel / MediaController"]
    VM --> PS["Media3 · PlaybackService"]
    VM --> DL["WorkManager · Downloads"]
    VM --> EX["Extractor · YouTube"]
    PS --> LIB["Room · Local audio"]
    PS --> EX
    DL --> EX
    DL --> LIB
    EX --> HTTP["OkHttp · HTTPS audio"]
    VM --> DS["DataStore · Settings / playback state"]
```

| Модуль | Ответственность |
| --- | --- |
| [app](app/) | Compose, Media3, сервис воспроизведения, Room, WorkManager, DataStore, диагностика |
| [core](core/) | Kotlin-модели, очередь, сортировка, пагинация, расчёты и передача аудио |
| [extractor](extractor/) | NewPipeExtractor v0.27.1, выбор аудиопотока и проверяемое резервное извлечение публичного аудио |
| [scripts](scripts/) | Подготовка окружения, сборка и установка на устройство |

Загрузка поддерживает адаптивные HTTP Range-запросы и повторное использование проверенных блоков. До четырёх запросов на один трек, одна активная загрузка трека. Кэш воспроизведения ограничен 96 МиБ; постоянные сохранения хранятся отдельно. Скачивание защищённых или недоступных потоков не гарантируется.

## Диагностика и тестирование

При ошибке откройте **Настройки → Экспортировать логи**, сохраните TXT и приложите его к сообщению разработчику. Логи хранятся локально, до 5 МБ, и не отправляются автоматически. В них исключены названия треков, запросы поиска, cookies, подписанные URL и тексты исключений.

```bash
make check
make tools-test
make device-test
```

Инструментальные тесты используют сгенерированные WAV-файлы, временно меняют очередь и восстанавливают её в приостановленном состоянии. Запускайте их на тестовом устройстве.

Для проверки памяти и батареи:

```bash
adb shell dumpsys meminfo com.musichub
adb shell dumpsys batterystats --charged com.musichub
```

Результаты проверок и ограничения текущей версии: [RELEASE_READINESS.md](RELEASE_READINESS.md). GitHub Actions не настроены. Полная сборка и приёмка на Android должны быть выполнены перед публикацией.

## Документация

- [История изменений](CHANGELOG.md)
- [Техническое задание и согласованные дополнения](REQUIREMENTS.md)
- [Готовность релиза и проверенные сценарии](RELEASE_READINESS.md)
- [Сборка и подпись релиза для RuStore](docs/RELEASE.md)

## Распространение

Используйте только контент, который разрешено воспроизводить и сохранять. Перед распространением проверьте применимые условия YouTube, авторские права, требования магазина и обязательства по лицензии [NewPipeExtractor (GPL-3.0)](https://github.com/TeamNewPipe/NewPipeExtractor). Доступность приложения в RuStore и прохождение модерации не заявляются.

<div align="center">
  <sub>MusicHub · Android · Kotlin · Jetpack Compose</sub>
</div>
