# Direct3D 11: первый этап Java 25 Panama FFM

## Статус и включение

Это отдельный, явно включаемый профиль на базе прежнего D3D11 backend. Обычный `arc.d3d11.Direct3D11` пока по умолчанию использует прежний JNI. Внешние Arc API, идентификатор драйвера, поддерживаемая платформа Windows x64, D3dBridge и GPU-команды не изменились.

Для процесса, который фактически загружает Arc, установите:

```text
--enable-native-access=ALL-UNNAMED
-Darc.d3d11.panama=true
```

Профиль выбирается в момент инициализации объекта драйвера, а не для каждого вызова. Нельзя менять его посреди render context или автоматически повторять упавший FFM-вызов через JNI. Если C ABI не обнаруживается, версия отличается, адрес/длина недопустимы или native операция отказала, открытие/операция завершается ошибкой. Для обычного прежнего профиля свойство не задаётся.

## Что действительно перенесено

Включённый профиль вызывает через Panama `open`, `close`, `downlevel`, `begin`, `present`, `clear`, `buffer`, `write`, `copy`, `ready`, `read`, `readInto`, `release` и `dispatch`. `capture`, `program`, `texture`, `draw` и `kernel` **пока сознательно выполняются через существующие JNI entry points**. Это частичный переход, не удаление JNI целиком и не подтверждение новой производительности.

C ABI добавлен только в translation unit D3D11. Он использует тот же самый существующий `thread_local unique_ptr<Device>`, что и оставшиеся JNI функции. Нет второго устройства, повторной загрузки DLL, копии общего состояния, второго native allocator или поддельной реализации. Общий D3D driver кеширует одну успешную загрузку для конкретного backend ID внутри своего classloader. FFM получает символы через `SymbolLookup.loaderLookup()` после существующего `System.load` и требует тот же classloader. Нет отдельного `libraryLookup` или второй копии DLL. D3D12 и остальные backend по-прежнему используют их существующие native API.

Новый ABI version 1 использует Windows x64 C convention: 32-bit целые числа/статус, 32-bit float, 64-bit биты HWND и заимствованные адреса explicit-size буферов. HRESULT и C++ исключения преобразуются в код отказа и ограниченное UTF-8 диагностическое сообщение на том же native thread. Bool-результат записывается в отдельный 32-bit output; false не равен ошибке. C++ исключения не выходят в FFM или JVM, нет Java JNI pending exception в C ABI.

Устройство, команды и диагностика привязаны к **platform render thread**. Virtual threads в новом профиле отклоняются до native доступа. Arena confined существует только на время конкретного выхода в C; pointer на неё не сохраняется. HWND заимствован от существующего window driver. DLL и её символы живут в classloader, а method handles кешируются; ошибка native операции не приводит к смене устройства.

При записи ByteBuffer используется native address direct slice и его capacity, как в существующем JNI (не remaining). Границы фактического D3D11 buffer allocation и переполнение проверяются до GPU-записи/копирования. Заимствование CPU-данных прекращается после синхронного UpdateSubresource; ByteBuffer не закрывается или изменяется. Readback выполняет copy до Unmap в существующем Device.read, результат копируется из confined native scratch в ByteArray только после успешного статуса. Нулевой readInto остаётся проверенным no-op; прямой read с size 0 сохраняет старую проверку ресурса. Нет передачи указателя mapped GPU памяти в клиент.

## Следующий этап и проверки

Сначала независимо подтвердить реальный Windows DLL и no-GPU проверки, затем existing Windows SDL/GLFW D3D11 samples в прежнем и FFM-профиле, включая FL10.0, device recreation, buffer transfers/readback и сравнение кадров. Без сопоставленного запуска не включать FFM по умолчанию, не утверждать сокращение allocations/FPS.

Точные задачи (JDK 25; native compiler как в существующем Arc workflow):

```powershell
.\gradlew.bat :arc-d3d-common:desktopTest --tests arc.d3d.D3dLibraryCacheTest
.\gradlew.bat :arc-d3d11:checkNative :arc-d3d11:compileBridge
.\gradlew.bat :arc-d3d11:desktopTest --tests arc.d3d11.BridgeTest --tests arc.d3d11.PanamaBridgeTest --tests arc.d3d11.PanamaDispatchTest
```

`panamaCallTest.cpp` переносимый C++20 fixture без Windows GPU. JVM тесты direct slice, virtual thread, нулевой readInto не требуют GPU; три теста Windows x64 поднимают реальную DLL, проверяют отказ invalid HWND, отличающийся от bool/status, и неизменённый Java destination. В module desktopTest native access уже явно включён.

Обычный существующий physical integration gate: `:arc-samples:verifyDirect3D`. Прогнать отдельно с обычным выбором, затем с опцией Panama:

```powershell
.\gradlew.bat :arc-samples:verifyDirect3D
.\gradlew.bat :arc-samples:verifyDirect3D -Parc.d3d11.panama=true
```

Опция Gradle передаёт `-Darc.d3d11.panama=true` и `--enable-native-access=ALL-UNNAMED` именно запускаемым JVM sample с D3D11. Другие backend и Gradle daemon не получают этих настроек. При прямом запуске приложения укажите оба параметра в его JVM options. Используйте отдельные каталоги отчётов/checkout для обоих физических запусков и проверяйте визуальные/fallback gates по прежним требованиям. Не использовать `arc.localDesktop=true` для этого sample gate, поскольку локальный профиль намеренно исключает samples.

Следующий логический коммит должен перенести packed draw и resource creation, проверив fixed-width packet lengths, exact bit patterns, row packing, bounded scratch и capture allocation по actual surface size. После полного перехода и отдельной квалификации можно обсуждать удаление JNI exports D3D11 и новый общий loader; не делать это в текущем срезе. D3D12 JNI и shared native header остаются без изменений.

На этой контрольной точке добавлены только исходники и тесты. Gradle, JVM-тесты, native компиляция и физический GPU запуск не проводились; сравнительная производительность не измерялась.

## Вычислительные команды

При включённом профиле Panama требуется экспорт `arc_d3d11_dispatch_v1` из той же DLL. Если символ отсутствует, загрузка привязок завершается ошибкой. По умолчанию сохраняется JNI. Повторного вызова после ошибки нет.

Один вызов передаёт идентификатор ядра, три размера сетки (от 1 до 65535), от 1 до 8 троек слов для UAV и от 0 до 48 слов констант. Нулевой размер сетки по-прежнему обрабатывается в D3dCompute до обращения к мосту. Длины пакетов заданы в 32-битных словах. Пустому массиву констант соответствует нулевой указатель. Память принадлежит вызывающему потоку и освобождается после синхронного вызова. Биты констант сохраняются, оставшаяся часть блока заполняется нулями.

[Описание ABI и проверок](../audit/2026-12-28-d3d11-dispatch.md). Новые тесты добавлены в исходники. Проверка предыдущей версии DLL не распространяется на этот экспорт.

## План проверки dispatch на Windows x64

1. Запустить `verify-windows-d3d.yml` для точного коммита. Проверить шесть нативных тестов, включая `panamaCallTest`, и 14 обязательных JVM-тестов в четырёх наборах. В `PanamaDispatchTest` обязательны `validatesDispatchBeforeAccess` и `actualDispatchNoGpu`.
2. В отчёте сверить хеш загруженного ресурса с DLL сборки и список из 34 экспортов (19 JNI и 15 Panama). Обязательны обе точки входа — `Java_arc_d3d11_Native_dispatch` и `arc_d3d11_dispatch_v1`.
3. После проверки без GPU отдельно сравнить результаты вычислений и чтения буферов на реальном устройстве в обоих профилях. Локально пройдены только 12 синтетических проверок отчёта и сверка исходников. Проверка DLL и GPU ещё предстоит.
