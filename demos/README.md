# Примеры Arc

Здесь 12 запускаемых модулей. Каждый показывает конкретную операцию движка. Исходники открываются по ссылке в первом столбце. Общий код запуска вынесен в [runtime](runtime), подготовка буферов для трассировки в [ray-runtime](ray-runtime), ресурсы воксельных сцен в [voxel-runtime](voxel-runtime).

## Быстрый старт

Из корня проекта в PowerShell можно выполнить любую из этих команд. Для Linux и macOS замените `.\gradlew.bat` на `./gradlew`.

```powershell
.\gradlew.bat :demos:lighting:runDemo
.\gradlew.bat :demos:sound:runDemo
.\gradlew.bat :demos:raytracing:runDemo
.\gradlew.bat :demos:input:runDemo "-Parc.window=glfw" "-Parc.application=opengl"
```

У первых девяти примеров по умолчанию выбраны SDL и Vulkan. В заголовке окна отображаются активный режим и подсказки. Esc закрывает окно. Для запуска другой сцены подставьте имя модуля в `:demos:<имя>:runDemo`.

## Что проверить

| Модуль | API и результат | Управление |
| --- | --- | --- |
| [sound](sound/src/main/kotlin/arc/demo/soundDemo.kt) | `SoundLoader.WAV`, `SoundEngine` и `Sound`. Монофонический тон генерируется локально. Полосы обозначают 13 полутонов от ля малой до ля первой октавы. Верхняя метка показывает положение источника. | Пробел запускает или приостанавливает звук, Enter останавливает. Стрелки влево и вправо меняют высоту, мышь перемещает источник по горизонтали. |
| [input](input/src/main/kotlin/arc/demo/inputDemo.kt) | `WindowInputEngine.hook` и `CameraControls.read`. Слева подсвечиваются удерживаемые клавиши, справа показаны результирующие оси. Оранжевая точка следует за мышью. | Нажмите W и S одновременно и проверьте нулевую вертикальную ось. E переключает учёт движения мыши при расчёте `look`. |
| [lighting](lighting/src/main/kotlin/arc/demo/lightingDemo.kt) | `lighting`, `Material.pbr`, `ForwardMaterial`. У верхнего ряда металлических сфер шероховатость растёт слева направо. Внизу один диэлектрик для сравнения. | Мышь смещает траекторию лампы. Пробел выключает точечный источник, оставляя направленный. В заголовке виден объём обновления данных света. |
| [shadows](shadows/src/main/kotlin/arc/demo/shadowsDemo.kt) | `ShadowMaps.update` и `project`. Диагностический красный канал показывает видимость направленного света, тёмные участки соответствуют тени. | Пробел останавливает объект. После первого неподвижного кадра число обновлённых каскадов должно упасть с 4 до 0. |
| [instancing](instancing/src/main/kotlin/arc/demo/instancingDemo.kt) | `ForwardRenderer.instancing` и `statistics.draws`. Одна сетка из 784 объектов позволяет сравнить число команд отрисовки. | Пробел переключает пакетную и поштучную отрисовку. На устройстве с инстансингом счётчик меняется между 1 и 784. |
| [render-graph](render-graph/src/main/kotlin/arc/demo/renderGraphDemo.kt) | `RenderGraph.compose`, `transient` и `pass`. При выводе геометрии напрямую граф исключает проход инверсии. | Пробел меняет путь вывода. Сравните 3 и 2 прохода и объём памяти временных ресурсов. |
| [compute](compute/src/main/kotlin/arc/demo/computeDemo.kt) | `createComputePipeline`, `dispatch` и два `StorageImage`. Клеточный автомат читает предыдущее поколение из одной текстуры и пишет следующее в другую. Новые клетки оранжевые, выжившие бирюзовые. | Пробел ставит симуляцию на паузу. Enter меняет начальное заполнение. |
| [raytracing](raytracing/src/main/kotlin/arc/demo/rayTracingDemo.kt) | `createGeometry`, `createScene`, `createQuery`. Два экземпляра используют одну BLAS. При движении ближнего объекта обновляется TLAS. Цвет задаёт ID первого пересечения. | Мышь смещает оранжевый объект по вертикали. Пробел меняет маску с 3 на 1, исключая его из запроса луча. |
| [path-tracing](path-tracing/src/main/kotlin/arc/demo/pathTracingDemo.kt) | `createRoomTracer` и `RayHistory`. В комнате накапливаются выборки на пиксель. По мере роста счётчика снижается шум. | Пробел переключает прямое и непрямое освещение. После изменения режима накопление начинается заново. |
| [triangle](triangle/src/main/kotlin/arc/demo/triangleDemo.kt) | Минимальная цепочка OpenGL ES и EGL от `Application.init` до `Drawer.draw` и освобождения буферов. | Запуск без управления. |
| [cube](cube/src/main/kotlin/arc/demo/screen/MainMenuScreen.kt) | Текстурированная геометрия, модель, движение камеры и управление на уровне приложения. | WASD, пробел и левый Shift перемещают камеру. Для обзора удерживайте левую кнопку мыши. |
| [terrain](terrain/src/main/kotlin/arc/demo) | Мир из чанков, выбор грани, изменение блоков, коллизии и ввод игрока. | WASD и мышь управляют игроком. Левая и правая кнопки редактируют блоки, F сохраняет снимок. |

## Совместимость

Шесть первых примеров работают также с `-Parc.application=opengl` и с сочетанием `-Parc.window=sdl` и `-Parc.application=opengles`. Пример звука требует OpenAL и доступное устройство воспроизведения. При открытии окна звук выключен до первого нажатия пробела.

Для трёх следующих примеров выбран Vulkan. `compute` требует вычислительную очередь и доступные для записи изображения RGBA8. `raytracing` требует ray query, `path-tracing` требует ray tracing pipeline. Запрошенные возможности обязательны. Для сравнения с программным эталоном и проверки запасных путей смотрите [arc-samples](../arc-samples).

У `terrain` и `cube` собственный запуск с GLFW и OpenGL по умолчанию. Можно выбрать SDL и Vulkan. Совместимая команда `:arc-demo:runDemo` запускает `terrain`, а с `-Parc.window=egl` выбирает `triangle`.

## Воспроизводимая проверка

```powershell
.\gradlew.bat :demos:verifyScenes "-Parc.vulkan.validation=true"
.\gradlew.bat :demos:verifyScenes "-Parc.application=opengl"
.\gradlew.bat :demos:verifyScenes "-Parc.application=opengles"
.\gradlew.bat :demos:compareScenes
.\gradlew.bat :demos:sound:verifyScene
.\gradlew.bat :demos:terrain:test
.\gradlew.bat :demos:triangle:runDemo :demos:cube:runDemo :demos:terrain:runDemo "-Parc.demo.frames=6"
```

Для `verifyScenes` нужен работающий графический сеанс. На Vulkan задача запускает девять примеров, на GL и ES шесть. Каждое скрытое окно отрисовывает шесть кадров с фиксированным шагом времени. Сценарий переключает режим на третьем и четвёртом кадрах. Последний кадр проверяется на однотонную заливку и сохраняется в `demos/build/reports/scenes/<окно>-<API>/`. Откройте в этом каталоге `index.html`. Задача `:demos:sceneIndex` обновляет страницу по уже сохранённым PNG.

После трёх успешных запусков SDL задача `compareScenes` сопоставляет сохранённые RGB-каналы шести общих примеров с Vulkan. По умолчанию требуется точное совпадение. Для проверки с допуском в одну единицу канала передайте `"-Parc.demo.tolerance=1"`. Сравнение читает последние PNG на диске, поэтому после изменения сцены повторите все три запуска.

Отдельные проверки сверяют количество команд, обновление каскадов, перестройку графа, сброс накопления, ID пересечения и сброс клавиши при потере фокуса. Для звука автопроверка использует драйвер OpenAL Soft `null` и нулевую громкость. Она проверяет переходы между воспроизведением, паузой, возобновлением и остановкой. Проверять слышимое позиционирование нужно при обычном запуске.

## Как добавить пример

1. Выберите один публичный механизм Arc и сформулируйте наблюдаемый результат его работы.
2. Создайте модуль по примеру [instancing](instancing/build.gradle.kts), зарегистрируйте его в [settings.gradle.kts](../settings.gradle.kts) и добавьте точку входа в [demos/build.gradle.kts](build.gradle.kts).
3. В [runDemo](runtime/src/main/kotlin/arc/demo/runDemo.kt) используйте `own` или `defer` для очистки ресурсов в обратном порядке. В `onFrame` покажите изменение режима и проверьте ожидаемое поведение при `verifying`.
4. Укажите необходимые возможности и команду запуска в таблице. Дополнительный вариант оформления существующего механизма можно оставить переключателем в том же модуле.
