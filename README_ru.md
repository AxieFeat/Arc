# Arc Engine

![Latest version](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Frepo.arial.su%2Fsnapshots%2Farc%2Fengine%2Farc-core%2Fmaven-metadata.xml&label=Latest%20version&style=for-the-badge&color=6366f1)

[English](README.md) | [Русский](README_ru.md)

[План развития Arc](docs/roadmap/README.md) · [Вертикальные срезы](docs/roadmap/slices/README.md)

Arc Engine - это гибкий 3D/2D игровой движок, разработанный с учетом независимости от реализации, что позволяет ему работать практически с любой технологией и платформой.

### Особенности
- Современный Kotlin API
- Архитектура, независимая от реализации
- Готовые к использованию реализации OpenGL и Vulkan. Так же может быть использован с Google ANGLE.
- Модульный дизайн для легкого расширения и настройки.
- Легкий и простой - создавайте игры с минимальным кодом и знанием шейдеров
- Несколько реализаций движка в одной игре*
- Обширная система расширений (Аудио, Ввод, Дисплей, Шрифт, Модель, Профилировщик)

\* Только одна реализация может использоваться во время выполнения

Код воксельной сцены находится в [demos/terrain](demos/terrain).
![House](media/house.png)
#### [12 примеров API и команды запуска](demos/README.md)

[Аудит движка и результаты проверок](docs/GRAPHICS_AUDIT_RU.md) · [Снимки сцен](DEMO.md)

### Руководства по API

- [Рендер-проходы, владение ресурсами, инстансинг и GPU-таймеры](docs/graphics-passes.md)
- [Луч из координат экрана и иерархический frustum culling](docs/ray-picking.md)
- [Kotlin DSL и воспроизведение анимаций моделей](docs/model-animation.md) · [Отсечение граней кубов](docs/model-face-culling.md)
- [Отдельные геймпады и привязка действий](docs/gamepad-input.md)
- [Звуковая система OpenAL и независимые голоса](arc-extensions/arc-audio/README.md)
- [WebGPU](backend/render/arc-webgpu/README.md) · [Vulkan](backend/render/arc-vulkan/README.md)
- [Результаты измерений и проверок оптимизаций](docs/optimization-report.md)


### Структура проекта
- **arc-core**: Основные интерфейсы API движка
- **arc-common**: Общая реализация основных функций (математика, окно и т.п.)
- **arc-extra**: Дополнительные утилиты для использования движка
- **arc-opengl**: Реализация движка на основе OpenGL
- **arc-opengles**: Реализация движка на основе OpenGLES. Фактически, создано для Google ANGLE.
- **[arc-vulkan](backend/render/arc-vulkan/README.md)**: Реализация движка на основе Vulkan
- **arc-extensions**: Различные расширения движка
  - **arc-audio**: Звуковой движок с реализацией на OpenAL
  - **arc-display**: Виртуальные экраны
  - **arc-font**: Движок для рендера шрифтов
  - **arc-input**: Движок ввода с реализацией на GLFW
  - **arc-model**: Формат моделей LWAM
  - **arc-profiler**: Простой профайлер
- **arc-annotations**: Утилитарные аннотации для лучшего понимания API
- **arc-annotation-processor**: Процессор для аннотаций
- [demos](demos/README.md) содержит отдельный модуль для каждого примера. Задача `:arc-demo:runDemo` сохранена для совместимости.

### Требования
- JDK 21 или выше
- Любой язык для JVM (Крайне рекомендуется Kotlin)
- Видеокарта, совместимая с OpenGL/OpenGLES/Direct3D/Vulkan/Metal

### Установка

1. Укажите репозиторий проекта Arc:
> Метод 1: Через сторонний репозиторий, который содержит Arc Engine
> ```kotlin
> repositories {
>     maven("https://repo.arial.su/snapshots")
> }
> ```

> Метод 2: Через GitHub Packages
> ```kotlin
> repositories {
>     maven("https://maven.pkg.github.com/AxieFeat/Arc") {
>         credentials {
>             // GitHub Packages требует авторизации :(
>
>             username = System.getenv("GITHUB_ACTOR") // Переменная окружения с вашим логином GitHub
>             password = System.getenv("GITHUB_TOKEN") // Переменная с вашим токеном GitHub
>         }
>     }
> }
> ```

> Метод 3: Через JitPack
> ```kotlin
> repositories {
>     maven("https://jitpack.io")
> }
> ```
> JitPack не рекомендуется для этого проекта.
2. Добавьте зависимость в ваш проект:
> Используйте версию, которую действительно опубликовали. Бейдж показывает опубликованные Maven-метаданные, а не обязательно последний Git-коммит.
> Снапшоты main/master используют первые семь символов хеша коммита; у других веток добавляется последний компонент имени
> (например, коммит `abc1234…` в `feat/optimization` публикуется как `abc1234-optimization`).
> Релизы main/master используют тег без начальной буквы `v` и репозиторий releases;
> теги других веток сохраняют суффикс ветки в snapshots.
```kotlin
val arcVersion = "<опубликованная-версия>"

dependencies {
    // Если вы хотите использовать API в уже готовой игре.
    implementation("arc.engine:arc-core:$arcVersion")


    // Или если вы хотите создать свою игру - выберите бэкенд-реализацию движка.
    implementation("arc.engine:arc-opengl:$arcVersion") // Для OpenGL
    implementation("arc.engine:arc-vulkan:$arcVersion") // Для Vulkan

    // Если вы используете JitPack, то используйте следующую зависимость:
    implementation("com.github.AxieFeat.Arc:arc-core:<first 7 symbols of commit hash>")
    // Так же и для других модулей, просто меняйте `arc-core` на название нужного модуля.
}
```

3. Добавьте желаемые расширения:
```kotlin
dependencies {
    implementation("arc.engine:arc-input-glfw:$arcVersion") // Для управления через GLFW.
    implementation("arc.engine:arc-audio-openal:$arcVersion") // Для звуковой системы.
    // Добавьте другие расширения по необходимости
}
```

### Пример базового использования
Вот простой пример, который отображает цветной треугольник:

```kotlin
// Примечание: Необходимые импорты из пакетов arc.* опущены для краткости
// Полный пример смотрите в модуле demos/terrain.

fun main() {
    // Инициализация реализаций
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()

    // Выберите один бэкенд. Для Vulkan используйте Vulkan.preload().
    OpenGL.preload()

    // Найти приложение в текущем контексте
    val application: Application = Application.find()
    application.init()

    // Получить шейдер и скомпилировать его
    val shader: ShaderInstance = getShaderInstance()
    shader.compileShaders()

    val renderContext: RenderContext = application.renderContext

    // Создать буфер с нашими вершинами
    val buffer: VertexBuffer = createBuffer(application)

    while (!application.window.shouldClose()) {
        // Начать кадр рендеринга
        renderContext.beginFrame()

        shader.bind()
        renderContext.drawer.draw(buffer)
        shader.unbind()

        // Завершить кадр
        renderContext.endFrame()
    }

    buffer.cleanup()
    shader.cleanup()
    application.close()
}

private fun getShaderInstance(): ShaderInstance {
    val vertexShader = """
        #version 410

        layout (location = 0) in vec3 Position;
        layout (location = 1) in vec4 Color;

        out vec4 vertexColor;

        void main()
        {
            gl_Position = vec4(Position, 1.0);

            vertexColor = Color;
        }
        """.trimIndent().asRuntimeAsset()

    val fragmentShader = """
        #version 410

        in vec4 vertexColor;
        out vec4 FragColor;

        void main()
        {
            FragColor = vertexColor;
        }
        """.trimIndent().asRuntimeAsset()

    return ShaderInstance.of(
        vertexShader,
        fragmentShader
    )
}

private fun createBuffer(application: Application): VertexBuffer {
    val buffer: DrawBuffer = application.renderContext.drawer.begin(
        DrawerMode.TRIANGLES,
        VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.COLOR)
            .build()
    )

    buffer.addVertex(0f, 0.5f, 0f).setColor(Color.BLUE)
    buffer.addVertex(-0.5f, -0.5f, 0f).setColor(Color.RED)
    buffer.addVertex(0.5f, -0.5f, 0f).setColor(Color.GREEN)

    return buffer.use { it.build() }
}
```

Примеры освещения, трассировки, ввода и звука собраны в [demos](demos/README.md).

# Философия движка

Движок не подразумевает прямое использование методов LWJGL и внутренних реализаций, по этой причине все реализации
являются **internal** классами. Пользователь должен использовать **только функционал `arc-core`** *(или других core-модулей)*. Использование
внутренних реализаций крайне нежелательно и зависимости рода `arc.engine:arc-opengl` должны
быть указаны только в ИГРЕ, чтобы единожды одной строкой инициализировать OpenGL (в данном случае) контекст.

### Структура проекта

(*Здесь исключёны утилитарные модули `arc-annotations` и `arc-annotation-processor`*)

***arc-core*** - Главная API движка, она представляет собой интерфейсы, которые в последствии реализуются другими
модулями. Важно понимать, что API в этом модуле должна быть обобщённой и подходить под любую технологию рендера,
к тому же вы НЕ можете делать нейминг в этом модуле, который будет отсылать на какую-то конкретную реализацию.

***arc-common*** - Базовая реализация arc-core, которая содержит общие для всех технологий рендера функции. Так например там
реализована математика, окно и звук. Если вы создаёте класс, который не является абстрактным и служит только чтобы,
реализовать интерфейс из arc-core - делайте его `internal`. Здесь так же не желательно использовать нейминг,
который так или иначе будет отсылать на какую-то конкретную реализацию.

***arc-opengl*** - Реализация движка, использующая OpenGL. В этом модуле желательно писать код,
который будет относиться только к OpenGL. В этом модуле следует использовать нейминг,
который отсылает на то, что классы относятся к OpenGL (Например приставка Gl в начале названия классов). Так же, по возможности,
все классы должны быть `internal`.

***arc-opengles*** - Реализация движка, использующая OpenGLES. Фактически, этот модуль создан для работы с Google ANGLE. В этом модуле желательно писать код,
который будет относиться только к OpenGLES. В этом модуле следует использовать нейминг,
который отсылает на то, что классы относятся к OpenGLES (Например приставка Gles в начале названия классов). Так же, по возможности,
все классы должны быть `internal`.

***arc-vulkan*** - Реализация движка, использующая Vulkan. В этом модуле желательно писать код,
который будет относиться только к Vulkan. В этом модуле следует использовать нейминг,
который отсылает на то, что классы относятся к Vulkan (Например приставка Vk в начале названия классов). Так же, по возможности,
все классы должны быть `internal`.

***arc-extensions*** - Различные расширения для движка. По-возможности необходимо разделять расширения на подобную структуру,
что и у самого движка. То есть модуль `core` с описанием через интерфейсы, модуль `common` с обобщёнными реализациями и все остальные
модули (Например `opengl`, `vulkan`, `openal`, `glfw` и т.п.), которые будут реализацией через конкретную технологию.
