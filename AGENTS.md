# Память проекта xAI Chat

Android-клиент для xAI с текстовыми чатами, генерацией изображений и видео. Один Gradle-модуль `:app`. Стек — Kotlin, Jetpack Compose Material 3, Navigation Compose, Room, Preferences DataStore, Ktor с OkHttp и kotlinx.serialization. Основной пакет — `com.adam.xai_client`.

## Откуда начинать

Пути в таблице указаны относительно `app/src/main/java/com/adam/xai_client/`. Поиск по Kotlin-коду можно ограничить этим каталогом, а по тестам — `app/src/test` и `app/src/androidTest`.

| Задача | Файлы и назначение |
|---|---|
| Запуск и зависимости | `XaiChatApplication.kt` создаёт `AppContainer.kt`, где собираются база, репозитории и API-клиент. `MainActivity.kt` запускает Compose, применяет тему и заполняет стартовый каталог и роли. |
| Экраны и маршруты | `navigation/AppNavigation.kt` связывает маршруты, экраны и фабрики ViewModel. Состояние экранов находится в соседних `*ViewModel.kt`. |
| Список чатов | `ui/chatlist/` — текстовые чаты по датам, поиск по заголовкам, копирование и удаление через меню строки. |
| Текстовый чат | `ui/chat/ChatViewModel.kt` — отправка, вложения, редактирование, повторная генерация и выбор веток. `ui/chat/ChatScreen.kt` — Compose-интерфейс и настройки запроса. `domain/usecase/SendMessageUseCase.kt` — контекст, API-запрос, поточная запись ответа и учёт расходов. `domain/usecase/GenerateChatTitleUseCase.kt` — отдельный запрос для названия чата. |
| История и ветки | `data/repository/ChatRepository.kt` и `data/local/dao/{ChatDao,MessageDao}.kt` — операции с историей. Сообщения связываются через `parentMessageId`. `data/repository/ChatAttachmentStorage.kt` хранит локальные вложения. |
| API xAI | `data/remote/api/XaiApiClient.kt` — контракт и результаты. `data/remote/client/KtorXaiApiClient.kt` — маршруты REST, авторизация, SSE, загрузка файлов и опрос видео. `data/remote/dto/ChatCompletionDto.kt` содержит DTO текстовых запросов и ответов, а также DTO изображений и видео. `ModelsDto.kt` описывает каталог, `ApiChatMessage.kt` — сообщения и вложения для API. |
| Каталог, лимиты и тарифы | `ui/models/` — каталог и включение моделей. `data/repository/ModelRepository.kt` — стартовый список, обновление и локальные флаги. `domain/model/ModelCapabilities.kt` — распознавание возможностей. `domain/model/ModelLimits.kt` — справочные данные и значения по умолчанию. `domain/model/ModelPricing.kt` — оценка стоимости и форматирование, `ui/pricing/` — экран тарифов. |
| Изображения и видео | `ui/images/` и `ui/videos/` — отдельные экраны и ViewModel. `data/repository/ImageRepository.kt` и `VideoRepository.kt` — генерация, история и сохранение файлов. Параметры, доступные в интерфейсе, ищи также в соответствующих `*GenerationScreen.kt`. |
| Настройки и роли | `ui/settings/`, `SettingsRepository.kt` и `data/local/settings/SettingsDataStore.kt` — настройка подключения и предпочтения. `ApiKeyCipher.kt` шифрует ключ через Android Keystore. `ui/roles/` и `data/repository/RoleRepository.kt` — системные роли и промпты. |
| Room | `data/local/database/AppDatabase.kt` — версия базы и миграции. `data/local/{entity,dao}/` — таблицы и запросы, `RoomConverters.kt` — конвертеры Room, `data/repository/Mappers.kt` — отображение сущностей в доменные модели. Миграции регистрируются в `AppContainer.kt`, экспорт схем находится в `app/schemas/` от корня проекта. |
| Резервные копии | `ui/backup/` — экран экспорта и импорта. `data/repository/BackupRepository.kt` — ZIP с `backup.json` и медиа, чтение старых JSON-копий и восстановление. Импорт заменяет существующую историю чатов. |
| Общий интерфейс | `ui/components/MarkdownText.kt` и `MessageBubble.kt` — отображение сообщений, `ErrorMapper.kt` — сообщения об ошибках. `ui/haptics/` — тактильный отклик, `ui/theme/` — темы. |

## Поведение, которое важно учитывать при изменениях

- Базовый URL задаётся в `domain/model/ApiSettings.kt` и может быть переопределён в настройках. Текущий клиент использует Responses API для моделей `grok-4*`, веб-поиска и документов, а для остальных текстовых запросов — Chat Completions. `SendMessageUseCase.kt` отправляет локальную историю текущей ветки без `previous_response_id`, если сохранённому ответу 30 дней или больше. Если запрос с ID возвращает HTTP 404 до начала ответа, клиент один раз повторяет его с локальной историей ветки. Для Grok 4.20 Multi-Agent продолжение по ID отключено.
- Каталог объединяет списки языковых, графических и видеомоделей. `/models` служит резервным источником при сбое `/language-models`. Частичный результат дополняет кэш, а удаление отсутствующих записей допускается только при полном непустом результате. Флаг включения модели сохраняется при обновлении метаданных.
- Новые модели стартового каталога добавляются в существующую базу один раз на версию набора в `ModelRepository.kt`. Настройки Grok 4.7, Image 2.0 и Video 1.5 ограничиваются возможностями выбранной модели в `ModelCapabilities.kt`.
- Редактирование Image 2.0 принимает до пяти исходников. `ImageGenerationViewModel.kt` готовит их в порядке выбора, а API-клиент отправляет один исходник в `image`, несколько — в массиве `images` одного запроса `/images/edits`. Фото с устройства относятся к текущему черновику.
- Общий интерфейс «Студии» находится в `ui/components/MediaStudio.kt`. Экраны картинок и видео передают туда состояние панели запроса и свои обработчики. История открывается внутри режима, а переключение режимов через `AppNavigation.kt` сохраняет состояние предыдущего экрана.
- Нижняя панель в `navigation/AppNavigation.kt` переключает «Чаты», «Студию» и «Настройки». Вложенные экраны открываются на всю высоту. В `ui/settings/SettingsMenu.kt` собраны модели, роли, тарифы, резервные копии и переход к настройкам приложения.
- Системная кнопка «Назад» возвращает на предыдущий экран. В «Студии» она сначала закрывает открытую историю, а в «Чатах» закрывает активный поиск. Для выхода с главного экрана «Чаты» нажми «Назад» дважды в течение двух секунд. Первое нажатие показывает подсказку. Обработчик выхода находится в `navigation/AppNavigation.kt`.
- Используй общую серо-синюю тему приложения через `MaterialTheme.colorScheme`. В `ui/theme/Theme.kt` заданы постоянные светлая и тёмная палитры без подмены системными цветами обоев. По просьбе пользователя избегай зелёных акцентов.
- Стоимость текстового запроса учитывается один раз по итогам потока. Оба формата ответа читают `usage.cost_in_usd_ticks`. Ноль — допустимая сумма, отсутствующее поле включает оценку по токенам. xAI задаёт 10 млрд тиков на доллар, а Room хранит миллионные доли доллара. Оценка следующего запроса остаётся локальной и использует `domain/token/TokenCounter.kt`.
- Для устаревших текстовых моделей из `ModelCapabilities.kt` история и HTTP-запрос сохраняют исходный ID. Экран чата показывает перенаправление xAI на Grok 4.3. Локальные оценки используют его тариф, включая порог длинного контекста в 200 тыс. токенов.
- Ручной экспорт сохраняет ZIP в `Downloads/xAI Chat Backups`. Google Диск может появляться в системном выборе файла при импорте. Android Auto Backup настраивается отдельно через `app/src/main/AndroidManifest.xml` и `app/src/main/res/xml/{backup_rules,data_extraction_rules}.xml`. Файл DataStore с ключом исключён из системной копии. При изменениях формата экспорта проверяй чтение старых копий и восстановление вложений.
- При изменениях на уровне API сверяй текущие контракты с [официальной справкой Grok API](https://docs.grok.com/developers/rest-api-reference/inference) и [журналом изменений](https://docs.grok.com/developers/release-notes). Список моделей и тарифы в коде содержат справочные значения, которые могут устареть.

## Сборка и быстрые проверки

- Версии плагинов и библиотек находятся в `gradle/libs.versions.toml`, Android SDK и конфигурация модуля — в `app/build.gradle.kts`, версия Gradle — в `gradle/wrapper/gradle-wrapper.properties`. Для Gradle Daemon проект запрашивает JDK 21 через `gradle/gradle-daemon-jvm.properties`. Android SDK задаётся локально через `local.properties`.
- Из корня проекта в PowerShell запускай `.\gradlew.bat :app:testDebugUnitTest --console=plain`. При заполненном кэше проверен запуск с `--offline`. Для debug APK есть задача `:app:assembleDebug`.
- Целевые JVM-тесты лежат в `app/src/test/java/com/adam/xai_client/`. `KtorXaiApiClientTest` проверяет полный и частичный каталог на тестовых HTTP-ответах. `ChatCompletionDtoTest` проверяет формы запросов и разбор суммы. `ModelPricingTest` покрывает расчёт, `ChatMessageLoadingTest` — загрузку истории. Для инструментальных тестов из `app/src/androidTest/` нужен эмулятор или устройство.
- API-ключ для сборки и юнит-тестов не требуется. Проверка соединения с выбранной моделью в настройках отправляет реальный запрос. Ключи и значения из локальных настроек не включай в логи, тестовые данные и документацию.
