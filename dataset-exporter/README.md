# Выгрузчик датасета

Собирает данные для ГНС, которая предсказывает стереотипы бинов. Выгрузчик — небольшой jar (около 90 КБ). Его подкладывают в тесты чужого Spring Boot проекта, и каждый поднятый тестами контекст Spring записывается в JSON: все бины с признаками и связи между ними. Формат файлов описан в [FORMAT.md](FORMAT.md).

## Как это устроено

**Чем выгрузчик отличается от стартера.** Стартер — библиотека для UI на Spring Boot 4 и Java 25. Проекты для датасета написаны на Spring Boot 2.7, 3 и 4 и запускаются на Java 17 и новее. Поэтому выгрузчик собирается отдельно:

- код компилируется с `--release 17`;
- Spring подключён как `compileOnly` версии 2.7. В jar его нет, при запуске используется Spring самого проекта. А компиляция против 2.7 гарантирует, что выгрузчик вызывает только методы, которые есть во всех версиях начиная с 2.7.

Граф и признаки (пакет `graph` стартера) не дублируются. При сборке задача `sharedCore` копирует их исходники в `build/generated/shared-core`, поэтому граф в датасете строится тем же кодом, что и в UI. При копировании пакет меняется на `org.artyomlbch.beangraphvisualizer.exporter.shaded.graph`. Jar лежит в одном classpath с проектом, и без этого в проекте, который сам подключает стартер, вместо классов выгрузчика загрузились бы классы стартера другой версии. Отсюда правило для стартера: всё в `graph/**` должно компилироваться под Java 17 и Spring 5.3. Если в стартере что-то его нарушит, сборка выгрузчика упадёт.

**Как выгрузчик попадает в чужой проект без правки его кода.** В jar есть `META-INF/spring.factories` с `DatasetExportListener`. Spring Boot читает этот файл в каждом `SpringApplication`, в том числе в тестовых контекстах `@SpringBootTest`, `@WebMvcTest`, `@DataJpaTest`. Он сам регистрирует слушателя, и тот получает `ContextRefreshedEvent`, когда контекст поднят. Остаётся только добавить jar в classpath тестов:

- Gradle: init-скрипт `scripts/exporter.init.gradle` добавляет jar в `testRuntimeOnly` каждого Java-модуля. Он же выставляет `ignoreFailures`, чтобы упавший тест не останавливал сборку, и запрещает считать тесты уже выполненными;
- Maven: параметр surefire `-Dmaven.test.additionalClasspath=<jar>` и `-Dmaven.test.failure.ignore=true`.

Выгрузчик никогда не роняет тесты проекта: любая его ошибка пишется в `contexts/errors/`, а тесты идут дальше. Без переменной `BEAN_GRAPH_EXPORT_DIR` он ничего не делает.

## Сборка

```bash
./gradlew :dataset-exporter:jar
# build/libs/bean-graph-dataset-exporter-0.1.0.jar внутри dataset-exporter
```

`./gradlew test` в корне гоняет тесты и стартера, и выгрузчика. Тесты выгрузчика поднимают приложение на Spring Boot 2.7 и проверяют весь путь: от `spring.factories` до JSON.

## Запуск

Один проект:

```bash
dataset-exporter/scripts/export-project.sh spring-petclinic https://github.com/spring-projects/spring-petclinic.git
```

Аргументы: имя, git-адрес, необязательные коммит и версия JDK. Скрипт клонирует проект в `./work/<имя>`, запускает `test` через обёртку проекта (`gradlew` или `mvnw`) и складывает результат в `./dataset/<имя>/`.

Список проектов из `scripts/projects.txt`:

```bash
dataset-exporter/scripts/export-all.sh
python3 dataset-exporter/scripts/summarize.py dataset
```

`summarize.py` выбирает у каждого проекта самый полный контекст и печатает, сколько в нём бинов приложения, меток каждого стереотипа и бинов без метки.

Переменные `export-project.sh`:

| Переменная | Зачем |
| --- | --- |
| `EXPORTER_JAR` | Путь к jar, по умолчанию берётся из `build/libs` |
| `WORK_DIR`, `DATASET_DIR` | Куда клонировать проекты и куда класть датасет (`./work`, `./dataset`) |
| `BUILD_TOOL` | `gradle` или `maven`, если в проекте есть оба. По умолчанию Gradle, если есть `gradlew` |
| `JDK_17`, `JDK_21`, `JDK_25` | Пути к JDK. Версия выбирается четвёртым аргументом или колонкой в `projects.txt` |
| `MAVEN_CMD`, `GRADLE_CMD` | Чем собирать вместо обёртки проекта, если она сломана или слишком старая для нужной Java |
| `EXPORT_TIMEOUT` | Ограничение на сборку в секундах, по умолчанию 1800 |

**Какую Java брать.** Проекты на Spring Boot 2 надёжнее всего запускать на 17: на более новых Java часто ломаются старые Lombok и Byte Buddy. Spring Boot 3 и 4 требуют минимум 17. Ниже 17 выгрузчик не работает.

## Docker

Тесты чужого проекта — это чужой код, поэтому запускать их лучше в контейнере. В `scripts/Dockerfile` три JDK (17, 21, 25), git, Maven и Python. Gradle-проекты сами выбирают нужную JDK через toolchains.

```bash
docker build -t bean-graph-exporter dataset-exporter/scripts
docker run --rm -v "$PWD":/work -v bean-graph-cache:/cache bean-graph-exporter \
    dataset-exporter/scripts/export-all.sh
```

Кэш зависимостей Maven и Gradle лежит в именованном томе `bean-graph-cache`, поэтому второй запуск не качает их заново. Нужен именно именованный том, а не папка с хоста: в томе при первом запуске появляются настройки Gradle из образа.

## Если что-то пошло не так

- **`contexts=0`, ошибок нет.** Тесты не подняли ни одного контекста Spring Boot. Например, в проекте только юнит-тесты или контексты собираются без Boot (`@ContextConfiguration`). Это видно по `build.log`.
- **Есть файлы в `contexts/errors/`.** Там стектрейс ошибки выгрузчика. Тесты при этом прошли как обычно.
- **Сборка упала до тестов.** Чаще всего обёртка Gradle или Maven слишком старая для выбранной Java. Тогда помогает другая JDK или `GRADLE_CMD` / `MAVEN_CMD`.
- **Тесты с Testcontainers или внешней базой** без Docker внутри контейнера пропускаются или падают. Их контексты не выгрузятся, но остальные выгрузятся.
- **429 Too Many Requests** от Maven Central — это ограничение частоты запросов. Maven 3.9 сам повторяет такие запросы, Gradle помогает просто перезапустить: уже скачанное лежит в кэше.

## Проверено

- spring-petclinic на Spring Boot 4.1 (Maven, Java 17): 8 контекстов, 15 бинов приложения.
- spring-petclinic на Spring Boot 2.7.3 (коммит `9ecdc11`, Maven, Java 17): 6 контекстов, 12 бинов приложения.
- Сам стартер на Spring Boot 4.0 (Gradle, init-скрипт, Java 25): 6 контекстов.

Два запуска одного коммита дают одинаковые имена файлов.
