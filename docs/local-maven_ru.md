# Локальная публикация Arc

Запускайте из корня Arc с JDK 25. Для первой сборки может понадобиться доступ к внешним репозиториям.
Команда публикует 12 модулей для Pixzel и Aurora в Maven Local. Токены не нужны.
В Windows PowerShell замените `./gradlew` на `.\gradlew.bat`. Скопируйте всю строку целиком.

```sh
./gradlew "-PpublishingVersion=1.0-layout-SNAPSHOT" :arc-annotations:publishToMavenLocal :arc-core:publishToMavenLocal :arc-common:publishToMavenLocal :arc-glfw:publishToMavenLocal :arc-egl-common:publishToMavenLocal :arc-sdl:publishToMavenLocal :arc-opengl:publishToMavenLocal :arc-vulkan:publishToMavenLocal :arc-extensions:arc-font:arc-font-core:publishToMavenLocal :arc-extensions:arc-font:arc-font-native:publishToMavenLocal :arc-extensions:arc-input:arc-input-core:publishToMavenLocal :arc-extensions:arc-input:arc-input-common:publishToMavenLocal
```

Версия `1.0-layout-SNAPSHOT` автоматически включает локальный профиль. Для другой локальной версии
можно передать `-Parc.localDesktop=true`. Профиль исключает цели Android и iOS и запрещает удалённую публикацию.
В пустом репозитории ожидаются 29 публикаций — 12 корневых, 12 для JVM и 5 для Wasm.
Проверьте все ссылки `available-at` в файлах `.module`. Каждая должна вести на существующий файл.
Для JVM проверьте корневые публикации и артефакты с суффиксом `-desktop`.
Вариант Wasm есть у arc-annotations, arc-core, arc-common, arc-input-core и arc-input-common.

Если нужны модели, звук, адаптеры ввода и простой шрифт, добавьте к той же команде следующие задачи.

```text
:arc-extensions:arc-model:arc-model-core:publishToMavenLocal :arc-extensions:arc-model:arc-model-simple:publishToMavenLocal :arc-extensions:arc-audio:arc-audio-core:publishToMavenLocal :arc-extensions:arc-audio:arc-audio-openal:publishToMavenLocal :arc-extensions:arc-input:arc-input-glfw:publishToMavenLocal :arc-extensions:arc-input:arc-input-sdl:publishToMavenLocal :arc-extensions:arc-font:arc-font-simple:publishToMavenLocal
```

## Подключение

В настройках проекта-потребителя добавьте `mavenLocal()` в `dependencyResolutionManagement.repositories`
перед внешними репозиториями. Используйте тот же фильтр, что и в [настройках Arc](../settings.gradle.kts).
В каталоге версий задайте `arc = "1.0-layout-SNAPSHOT"`. Указывайте корневые координаты, например
`arc.engine:arc-core:1.0-layout-SNAPSHOT`. Gradle выберет вариант по метаданным.

По умолчанию файлы находятся в `~/.m2/repository/arc/engine`. Для изолированной проверки передайте при публикации
и при сборке потребителя одинаковый аргумент `"-Dmaven.repo.local=<абсолютный путь к пустому каталогу>"`.
При повторной публикации версия останется прежней. Если потребитель видит старую сборку, обновите зависимости через
`--refresh-dependencies`.

В исходной версии Aurora действует отдельная проверка хешей и закреплена другая сборка Arc.
В эту ветку включены LinearReadback и FramebufferAccess. Для проверки в Aurora нужно согласовать изменение
настроек репозитория и проверки артефактов на стороне потребителя.
Список модулей и ограничения совместимости приведены в [аудите](local-maven.md).
