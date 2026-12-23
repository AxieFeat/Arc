# Параметры смешивания `BlendState` в Arc-engine

`arc.graphics.BlendState` задаёт смешивание выходного `RGBA` фрагмента с `RGBA`, уже записанным в текущую цель рендеринга. Источник — выход фрагментного шейдера. Назначение — значение в буфере цвета. Состояние применяется вызовом `RenderContext.setBlend(state)`.

## Поля конструктора

Поля перечислены в порядке объявления. Все семь аргументов необязательны. Значения по умолчанию относятся к конструктору `BlendState()`.

| Название | Описание | Тип | По умолчанию | Пример |
| --- | --- | --- | --- | --- |
| `enabled` | Включает смешивание цвета фрагмента с цветом цели. При `false` смешивание отключено. | `Boolean` | `true` | `BlendState(enabled = false)` |
| `sourceColor` | Коэффициент для `RGB` источника. | `BlendFactor` | `BlendFactor.ONE` | `BlendState(sourceColor = BlendFactor.SOURCE_ALPHA)` |
| `destinationColor` | Коэффициент для `RGB` назначения. | `BlendFactor` | `BlendFactor.ONE_MINUS_SOURCE_ALPHA` | `BlendState(destinationColor = BlendFactor.ONE)` |
| `sourceAlpha` | Коэффициент для альфа-канала источника. | `BlendFactor` | `BlendFactor.ONE` | `BlendState(sourceAlpha = BlendFactor.ZERO)` |
| `destinationAlpha` | Коэффициент для альфа-канала назначения. | `BlendFactor` | `BlendFactor.ONE_MINUS_SOURCE_ALPHA` | `BlendState(destinationAlpha = BlendFactor.ZERO)` |
| `colorEquation` | Операция объединения компонентов `RGB` источника и назначения. | `BlendEquation` | `BlendEquation.ADD` | `BlendState(colorEquation = BlendEquation.SUBTRACT)` |
| `alphaEquation` | Операция объединения альфа-каналов источника и назначения. | `BlendEquation` | `BlendEquation.ADD` | `BlendState(alphaEquation = BlendEquation.MAX)` |

## Значения перечислений

- `BlendFactor` содержит `ZERO`, `ONE`, `SOURCE_COLOR`, `ONE_MINUS_SOURCE_COLOR`, `DESTINATION_COLOR`, `ONE_MINUS_DESTINATION_COLOR`, `SOURCE_ALPHA`, `ONE_MINUS_SOURCE_ALPHA`, `DESTINATION_ALPHA`, `ONE_MINUS_DESTINATION_ALPHA`.
- `BlendEquation` содержит `ADD` (сумма), `SUBTRACT` (источник минус назначение), `REVERSE_SUBTRACT` (назначение минус источник), `MIN` (минимум) и `MAX` (максимум).

## Готовые состояния

- `BlendState.PREMULTIPLIED_ALPHA` эквивалентен `BlendState()`. Исходные компоненты `RGB` уже умножены на альфа-канал источника.
- `BlendState.STRAIGHT_ALPHA` эквивалентен `BlendState(sourceColor = BlendFactor.SOURCE_ALPHA)`. При смешивании исходные компоненты `RGB` умножаются на альфа-канал источника.
- `BlendState.DISABLED` эквивалентен `BlendState(enabled = false)`.

## Поддержка

Бэкенды `OpenGL` и `OpenGLES` применяют состояние через `glBlendFuncSeparate` и `glBlendEquationSeparate`. `Vulkan` включает состояние смешивания в ключ графического конвейера и задаёт его для каждого цветового вложения. Поддержку можно проверить по `RenderContext.capabilities.typedState`. В [S24](roadmap/slices/S24.md) стекло рисуется с `STRAIGHT_ALPHA` поверх непрозрачной геометрии.
