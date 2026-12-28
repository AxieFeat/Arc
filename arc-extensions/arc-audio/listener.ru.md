# Слушатель и координаты звука

У звукового движка один слушатель. Назначьте одного владельца, который обновляет его позу при движении камеры. Если несколько получателей используют один движок, последняя запись изменит позу для всех.

Для пространственного звука используйте моно. Проверьте возможности движка и конкретного голоса до изменения состояния. В примере движок уже запущен, а голос принадлежит этому движку.

```kotlin
import arc.audio.ListenerPose
import arc.audio.Sound
import arc.audio.SoundEngine
import arc.audio.SoundSpace
import arc.audio.SpatialSound
import arc.audio.SpatialSoundEngine
import korlibs.math.geom.Vector3F

fun startCue(engine: SoundEngine, sound: Sound, pose: ListenerPose, space: SoundSpace) {
    if (engine !is SpatialSoundEngine || sound !is SpatialSound) {
        throw UnsupportedOperationException("Пространственный звук недоступен")
    }
    engine.setListener(pose)
    sound.space = space
    sound.play(position = Vector3F(0f, 0f, -2f))
}
```

В режиме `WORLD` источник остаётся в точке (0, 0, −2) мира. В режиме `LISTENER_RELATIVE` он всегда на две единицы впереди слушателя. Ось X направлена вправо, Y вверх, взгляд по умолчанию направлен вдоль −Z. Единицы расстояния у источника и слушателя одинаковы. Смена режима сохраняет числа и меняет их смысл.

При движении вызывайте только `setListener`. Повторный `play` перезапускает активный голос. Передавайте конечные координаты и взаимно перпендикулярные единичные векторы направления и верха. Допуск для квадрата длины относительно единицы и для скалярного произведения относительно нуля равен 0,0001. Некорректная поза вызывает `IllegalArgumentException`.

Новый голос начинает в `WORLD`. Выбранный режим сохраняется после паузы и остановки голоса. При отзыве доступа закройте принадлежащие получателю голоса через `close()`. Остановка всего движка закрывает все голоса. После перезапуска заново задайте позу и создайте голоса. Обращение к остановленному движку для смены позы или к закрытому голосу для смены режима вызывает `IllegalStateException`.

## Проверка и публикация библиотек

Текущий локальный профиль Arc для Aurora публикует отдельный проверенный набор из 12 библиотек; аудио в него пока не включено. Эти два модуля имеют обычные координаты `arc.engine:arc-audio-core` и `arc.engine:arc-audio-openal`. Добавлять их в клиент следует только после отдельной проверки фактических артефактов и host-владельца.

На отдельном локальном checkout с JDK 25 можно проверить новый контракт и реальный OpenAL Soft с null driver без аудиоустройства:

```powershell
.\gradlew.bat -Parc.localDesktop=true :arc-extensions:arc-audio:arc-audio-openal:desktopTest --tests arc.audio.ListenerPoseTest
.\gradlew.bat -Parc.localDesktop=true :arc-extensions:arc-audio:arc-audio-openal:desktopTest
.\gradlew.bat -Parc.localDesktop=true auditStyle -Parc.style.strict=true
```

Вторая команда проверяет реальный mixer, но не выводит звук на устройство. Обычная CI проверка использует тот же desktopTest. Проверка на оборудовании, бинарная совместимость со старым потребителем и интеграция с Aurora остаются самостоятельными доказательствами, а не следствием наличия исходников.
