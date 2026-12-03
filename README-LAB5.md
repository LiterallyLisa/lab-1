# Лабораторная работа № 5 — Spring Boot и REST API

## Архитектура

Приложение запускает JavaFX и Spring Boot в одном процессе JVM. JavaFX обращается к `ProductService` напрямую, не используя HTTP. REST-контроллеры обращаются к тому же сервису. `ProductService` работает с одним Spring Bean `SynchronizedBTreeStore<Integer, Product>`.

```text
JavaFX MainView ─────┐
                     ├──> ProductService ───> SynchronizedBTreeStore ───> BTreeStore (порядок 4)
REST Controllers ───┘
```

Изменения сервиса публикуются слушателям. `MainView` получает уведомление и обновляет таблицу и окно визуализации на JavaFX Application Thread.

## Запуск

Требуется JDK 21 и Gradle Wrapper.

Windows PowerShell:

```powershell
.\gradlew.bat test
.\gradlew.bat bootRun
```

При запуске открывается JavaFX GUI и поднимается REST API на `http://127.0.0.1:8080`.

Проверка:

```powershell
Invoke-RestMethod http://127.0.0.1:8080/api/health
Invoke-RestMethod http://127.0.0.1:8080/api/products
```

## REST API

### Товары

| Метод | URL | Назначение |
|---|---|---|
| GET | `/api/products` | Список и фильтры |
| GET | `/api/products/{article}` | Товар по артикулу |
| POST | `/api/products` | Создать товар; ответ 201 и Location |
| PUT | `/api/products/{article}` | Изменить только `Editable`-товар |
| DELETE | `/api/products/{article}` | Удалить товар; ответ 204 |
| GET | `/api/products/range?from=100&to=500` | Диапазонный скан B-дерева |
| GET | `/api/products/stats` | Статистика заполненности B-дерева |

Фильтры `GET /api/products`: `article`, `name`, `category`, `type`, `minPrice`, `maxPrice`, `minStock`, `maxStock`, `minRating`, `maxRating`, `minWarrantyMonths`, `maxWarrantyMonths`, `discontinuedAfter`, `discontinuedBefore`.

Пример создания:

```powershell
$body = @{
  type = 'WARRANTY'
  article = 1001
  name = 'Ноутбук'
  category = 'Электроника'
  price = 79999.99
  stock = 15
  warrantyMonths = 24
  rating = 4.8
  note = 'Гарантия производителя'
} | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://127.0.0.1:8080/api/products -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($body))
```

### Импорт и экспорт

- `POST /api/export?format=json&version=3` — скачать JSON-файл.
- `POST /api/export?format=bin&version=1` — бинарный экспорт в старую схему; новые поля будут отброшены согласно миграциям.
- `POST /api/import` — `multipart/form-data`, поле файла называется `file`; расширение `.json` или `.bin` определяет формат. Старая схема автоматически мигрирует до текущей v3.

Импорт заменяет каталог атомарно: если файл повреждён, содержит неподдерживаемую версию, некорректные данные или повторяющиеся артикулы, существующий каталог остаётся без изменений.

## HTTP-ошибки

Ошибки возвращаются в формате ProblemDetail (RFC 9457):

- `400 Bad Request` — некорректный запрос или валидация;
- `404 Not Found` — товар отсутствует;
- `409 Conflict` — повторяющийся артикул;
- `422 Unprocessable Entity` — изменение read-only товара или файл из будущей версии/ошибка миграции.

## Архитектурные решения

- `controller` — HTTP-маршруты, не содержит бизнес-логики.
- `api.dto` и `api.mapper` — сетевые DTO и преобразование DTO в модель.
- `service` — бизнес-правила, единая точка доступа к каталогу, импорт/экспорт.
- `config` — Spring Bean общего хранилища.
- `structure` — собственное B-дерево и потокобезопасная обёртка.
- `exception` — доменные исключения.

GUI и REST не имеют собственных копий каталога. Сериализация и миграции используют классы, разработанные в лабораторных № 3–4. Endpoint `/api/store/swap` не добавлен: в проекте используется одна реализация структуры данных — B-дерево; методичка разрешает пропустить переключение, если альтернативных структур нет.
