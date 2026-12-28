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

Включённый профиль вызывает через Panama `open`, `close`, `downlevel`, `begin`, `present`, `clear`, `buffer`, `write`, `copy`, `ready`, `read`, `readInto` и `release`. `capture`, `program`, `texture`, `draw`, `kernel` и `dispatch` **пока сознательно выполняются через существующие JNI entry points**. Это частичный переход, не удаление JNI целиком и не подтверждение новой производительности.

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
.\gradlew.bat :arc-d3d11:desktopTest --tests arc.d3d11.BridgeTest --tests arc.d3d11.PanamaBridgeTest
```

`panamaCallTest.cpp` переносимый C++20 fixture без Windows GPU. JVM тесты direct slice, virtual thread, нулевой readInto не требуют GPU; два теста Windows x64 поднимают реальную DLL, проверяют отказ invalid HWND, отличающийся от bool/status, и неизменённый Java destination. В module desktopTest native access уже явно включён.

Обычный существующий physical integration gate: `:arc-samples:verifyDirect3D`. Прогнать отдельно с обычным выбором, затем с опцией Panama:

```powershell
.\gradlew.bat :arc-samples:verifyDirect3D
.\gradlew.bat :arc-samples:verifyDirect3D -Parc.d3d11.panama=true
```

Опция Gradle передаёт `-Darc.d3d11.panama=true` и `--enable-native-access=ALL-UNNAMED` именно запускаемым JVM sample с D3D11. Другие backend и Gradle daemon не получают этих настроек. При прямом запуске приложения укажите оба параметра в его JVM options. Используйте отдельные каталоги отчётов/checkout для обоих физических запусков и проверяйте визуальные/fallback gates по прежним требованиям. Не использовать `arc.localDesktop=true` для этого sample gate, поскольку локальный профиль намеренно исключает samples.

Следующий логический коммит должен перенести packed draw/dispatch и resource creation, проверив fixed-width packet lengths, exact bit patterns, row packing, bounded scratch и capture allocation по actual surface size. После полного перехода и отдельной квалификации можно обсуждать удаление JNI exports D3D11 и новый общий loader; не делать это в текущем срезе. D3D12 JNI и shared native header остаются без изменений.

На этой контрольной точке добавлены только исходники и тесты. Gradle, JVM-тесты, native компиляция и физический GPU запуск не проводились; сравнительная производительность не измерялась.

## Граница переноса dispatch

В обоих профилях `dispatch` пока остаётся на JNI. Помимо идентификатора ядра и трёх размеров сетки, один вызов передаёт привязки буферов и константы. Если передавать через FFM только числа, придётся отдельно хранить пакеты между вызовами и очищать их при ошибке. [План переноса](../audit/2026-12-28-d3d11-dispatch.md) предусматривает один синхронный вызов с явными длинами обоих пакетов в 32-битных словах. Этот вариант ещё не реализован и не проверен.
