# Безопасность ZGlz

Проверка сборки 0.1.14 от 2026-12-06. Это аудит исходников, манифеста и APK, без динамического пентеста и без базы CVE для зависимостей.

## Что проверено

- манифест: разрешения, exported-компоненты, backup, debuggable, cleartext;
- подпись APK и сертификат;
- исходники на секреты, токены, ключи и сторонние адреса;
- сеть: куда ходит приложение и что делает с ответом;
- хранение: галерея, кэш замороженного кадра;
- Android Lint (`lintDebug`).

## Разрешения

| Разрешение | Зачем |
|---|---|
| `CAMERA` | живое превью и съёмка кадра |
| `INTERNET` | проверка обновлений на GitHub |
| `VIBRATE` | тактильный отклик зума |
| `WRITE_EXTERNAL_STORAGE` (≤ API 28) | сохранение в галерею на старых Android |
| `ACCESS_NETWORK_STATE` | приходит с библиотеками, приложением не используется напрямую |

Лишних разрешений нет: нет доступа к контактам, геолокации, микрофону, фоновому запуску и аналитике.

## Компоненты

- `MainActivity` — exported, только launcher-интент, без опасных extras.
- `LoupeTileService` — exported, защищён системным `BIND_QUICK_SETTINGS_TILE`.
- `androidx.camera.core.impl.MetadataHolderService` — не exported.
- `androidx.startup.InitializationProvider` — не exported.
- `androidx.profileinstaller.ProfileInstallReceiver` — exported, но защищён `DUMP` (только shell/система).
- `androidx.compose.ui.tooling.PreviewActivity` — exported, появляется только в debug-сборке из `debugImplementation(compose.ui.tooling)`. В release-сборке его не будет.
- `androidx.core.content.FileProvider` — не exported, отдаёт только кэш-файл кадра по временному разрешению для «Поделиться».

## Найдено и исправлено в 0.1.14

1. `android:allowBackup="true"` — данные приложения могли попасть в Auto Backup. Исправлено на `false`.
2. Ссылка на релиз из ответа GitHub API открывалась без проверки. Теперь принимается только `https://github.com/Ersh44/ZGLZ/releases/…`, а `openUrl` пропускает только `https://`.
3. Замороженный JPEG оставался в `cacheDir` после выхода из кадра. Теперь файл удаляется при возврате к камере, при новой заморозке и при уничтожении экрана; сохранённая копия в `Pictures/ZGlz` не затрагивается.

## Открытые рекомендации

- **Release-сборка для публикации.** Текущий APK — debug: `android:debuggable="true"`, подпись `CN=Android Debug`, внутри экспортированный `PreviewActivity`. Для публичного распространения нужен release-билд с приватным keystore, `debuggable=false` и без `compose.ui.tooling`.
- **Плитка в шторке.** `LoupeTileService` использует `startActivityAndCollapse(Intent)`, который на Android 14+ бросает `UnsupportedOperationException`. Это функциональная ошибка, не уязвимость; чинится перегрузкой с `PendingIntent`.
- **Зависимости.** Lint предупреждает, что доступны более новые Kotlin/Compose; перед публичным релизом стоит обновить и прогнать регрессию.
- **Проверка обновлений** ходит в публичный GitHub API без токена. Лимит — 60 запросов в час на IP; при частых проверках возможен временный отказ. Персональные данные не отправляются, только User-Agent `ZGlz`.

## Сеть и хранение

- Единственный внешний адрес — `https://api.github.com/repos/Ersh44/ZGLZ/releases`; открывается только `https://github.com/Ersh44/ZGLZ/...`.
- Cleartext HTTP не включён; сетевой security config не требуется.
- Снимки сохраняются через MediaStore в `Pictures/ZGlz`; доступ к чужим файлам приложение не запрашивает.
- Секретов, ключей и токенов в исходниках и APK нет.

## Ограничения

Проверка не включает динамический анализ на устройстве, фаззинг, аудит нативных библиотек и сверку зависимостей с базой CVE. Debug-подпись и `debuggable` — ожидаемые для тестовой сборки, но не для публичного релиза.
