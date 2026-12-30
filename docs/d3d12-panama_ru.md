# D3D12: поэтапный переход на Panama FFM

## Первый вертикальный срез

Ветка `feat/panama-d3d12` от проверенного dev `dc2f33e`. Меняется
**только** внутренний `DxrBridge.rayFeatures(): Int`: тот же реальный
`gpu().features` у существующего `thread_local current`, те же битовые
флаги, включая 0 как законное отсутствие DXR. Native API для остальных
операций и JNI open/close пока сохранены. Публичный Kotlin API Arc не
меняется.

```c
int32_t arc_d3d12_ray_features_v1(int32_t *output, char *error, int32_t capacity);
```

- 0 в возвращаемом **status** означает успех, 1 — неверные аргументы,
  2 — ошибка native owner/операции. Само значение записывается только
  после успеха; при отказе не подменяем его нулём.
- Буферы принадлежат вызывающему и не сохраняются после вызова.
  Ошибка ограничена 256 байтами, NUL в допустимом непересекающемся
  буфере с capacity>0. NULL при ненулевой длине, отрицательная или
  чрезмерная длина, неверное выравнивание и пересечение запрещены.
  Пересечение отклоняется без записи обоих буферов.
- C ABI без C++ исключений: обычный exception.what() копируется в
  диагностический буфер, прочие исключения дают понятную общую ошибку.
  Никакого отдельного TLS сообщения, которое могло бы устареть между
  вызовами.
- На JVM один кэшированный MethodHandle, точный int/address/address/int
  descriptor и два короткоживущих confined MemorySegment. Никаких
  повторных System.load, отдельной копии DLL или fallback JNI.
  Разрешение экспортированного символа идёт через loaderLookup()
  из того же class loader после существующей загрузки D3D DLL.
  Обязательна отдельно проверенная общая правка loader cache
  `708e5f1`, чтобы несколько экземпляров D3dDriver одного backend
  не создавали две копии DLL с двумя независимыми TLS state.

Платформенная реализация остаётся в desktopMain D3D12. Из Aurora,
Pixzel или другого потребителя нельзя обращаться к Panama/JNI минуя
публичные интерфейсы Arc.

## Второй этап — проверка готовности буфера

Для эксперимента добавьте к параметрам JVM приложения
`--enable-native-access=ALL-UNNAMED` и `-Darc.d3d12.panama.ready=true`.
Драйвер выбирает маршрут один раз при инициализации Direct3D12.
По умолчанию `ready(id)` остаётся на JNI. Запрос `rayFeatures()` в обоих
режимах использует прежний FFM. При ошибке FFM вызов не повторяется через JNI.

Новая функция `arc_d3d12_ready_v1` сравнивает значение существующего fence
с последней записью буфера на том же потоке устройства. Она не ждёт GPU,
не отправляет команды и не меняет владельца ресурса. При статусе 0 результат
равен 0 (ещё не готов) или 1 (готов). При статусах 1 и 2 выход остаётся
нетронутым. Для диагностики действуют те же ограничения, что у `rayFeatures`.

Если fence возвращает `UINT64_MAX`, оба маршрута сообщают об ошибке потери
устройства. Мост запрашивает причину через `GetDeviceRemovedReason()`.
Даже если запрос причины вернёт успех, буфер не считается готовым.
В `readyBridgeTest` проверяются обычные значения и оба варианта отказа.
Два обязательных теста `ReadyDriverTest` запускают отдельные JVM без
свойства и с включённым свойством и проверяют выбор моста в Direct3D12.
Эти тесты ещё предстоит выполнить в Windows CI.

После проверки без GPU сравнить оба маршрута на Windows x64 в отдельных
процессах. Проверить копирование в readback-буфер до и после отправки команд,
готовность после завершения fence и совпадение прочитанных байтов. Повторить
после пересоздания устройства. Существующая проверка DXR не проверяет
готовность буфера. [Аудит и границы проверки](../audit/2026-12-28-d3d12-ready.md).

## Проверки перед merge в dev

На Windows x64 с JDK 25, из **изолированного** Arc checkout, после
обычного merge общей loader правки (те же версии и compiler settings):

```powershell
.\gradlew.bat "-PpublishingVersion=1.0-layout-SNAPSHOT" :arc-d3d-common:desktopTest :arc-d3d12:desktopTest :arc-d3d12:checkNative
.\gradlew.bat "-PpublishingVersion=1.0-layout-SNAPSHOT" :arc-d3d12:detekt auditStyle "-Parc.style.strict=true"
```

Отдельная hosted workflow `Verify Windows D3D12 Panama` запускает только
no-GPU проверку на Windows x64, Detekt на JDK 21, C++/JVM на JDK 25
и UCRT64 g++. Она требует 14 обязательных тестов (четыре common
и десять D3D12) без пропуска или ошибки, оба файла нативных тестов,
совпадение SHA-256 с ресурсом DLL, фактически проверенным loaded-library
тестом, и точную PE таблицу экспортов. В workflow нет аппаратной задачи
или публикации пакетов. Её receipt относится только к no-GPU проверке.

Проверить 24 экспорта DLL. Обязательны 22 функции JNI, включая
`Java_arc_d3d12_Native_ready`, и две функции FFM — `arc_d3d12_ready_v1` и
`arc_d3d12_ray_features_v1`. Старый
`Java_arc_d3d12_Native_rayFeatures` отсутствует, остальные JNI
символы и путь `/windows-x64/arc-d3d12.dll` сохранены.
Synthetic JVM controls проверяют реальный FFM downcall/upcall
descriptor и результат без физического GPU. Загруженная обычная DLL
проверяется в default Windows test до open и после неудачного open.
Это **не** доказательство работающего D3D12 с активным устройством.

Отдельный реальный GPU witness (не входит в `check`, запускается
только при явном выборе на Windows x64):

```powershell
.\gradlew.bat "-PpublishingVersion=1.0-layout-SNAPSHOT" :arc-d3d12:verifyPanamaHardware "-Parc.d3d12.hardwareTest=true"
```

Главный поток дочернего JavaExec создаёт скрытое GLFW Win32 NO_API окно,
открывает реальное устройство через прежний JNI, читает capability через
FFM, проверяет отказ чужого потока при живом owner, закрывает устройство,
заново открывает и повторяет проверку. После закрытия снова нет owner.
Окно не отображается и уничтожается после device. Тестовые зависимости
GLFW не попадают в обычные опубликованные D3D12 артефакты.

Для фактических Arc sample launchers с D3D12 нужен параметр
`--enable-native-access=ALL-UNNAMED` именно у **JVM приложения**
(или список реально используемых именованных модулей), не у daemon.
Module test/witness выставляют его сами. Общую sample-конфигурацию
согласовать отдельно при объединении D3D веток. Полный hardware/
renderer проверочный профиль `arc-samples:verifyCubesSdlD3d12` и
`verifyForestSdlD3d12` доступен в обычном полном Gradle profile, не
в специальном local desktop publication profile, который исключает
samples. Никогда не выдавать source-only или default no-GPU results
за пройденный аппаратный renderer.

## Следующие небольшие срезы

1. **Простые scalar вызовы**: storageImage, release и затем begin/present
   на той же owner thread, фиксированные int32_t/uint32_t. Bool через
   явные 0/1, не нестабильный ABI C++ bool. Для каждого вызова отдельный
   versioned export, status/error и реальные lifecycle controls.
   Сохранять текущую JNI реализацию прочих методов до их собственной
   квалификации.

2. **Trace / typed pointer + count**: `const uint32_t* parameters` и
   точное число 32-битных слов (не байтов), существующий
   readRayParameters по-прежнему ограничивает пакет 32 словами и
   дополняет нулями. Проверить null/count, отрицательные значения,
   размер/выравнивание/переполнение, не выполнять trace при неверном
   пакете. Не терять биты Kotlin Int при интерпретации UINT.

3. **Acceleration output**: вход `const uint32_t* words` с count,
   top/update как 0/1. Текущий BLAS пакет имеет ровно 9 слов,
   TLAS — кратно 14, включая допустимый пустой набор. Проверять это
   до GPU mutation. Результат — ровно 3 `uint64_t` (result.size,
   scratchSize, refit 0/1) в caller-owned aligned output с ёмкостью
   3, не Java объект из C ABI. Сначала получить полный результат,
   затем записать его; при ошибке не возвращать частично заполненный
   LongArray. Сохранять действующие fence/retirement, build key,
   resource ownership и знаковое представление raw 64-bit bits.

4. **RayProgram и UTF-16 stages**: DXIL-код как
   `const uint8_t*` + length; имена — явные UTF-16 code units
   `const uint16_t*` + length, либо плоский буфер с таблицей checked
   offsets/lengths. JNI GetStringLength/GetStringRegion уже передают
   UTF-16, не переводить в UTF-8 и не полагаться на NUL как конец
   строки. Windows wchar_t 16-bit проверять statically, корректно
   переносить surrogate/code units, проверять counts, multiply и
   диапазоны, не сохранять borrowed pointers после downcall.
   Сначала подготовка всех данных, затем настоящая компиляция
   shader/export stage object.

5. **Большие буферы и readback**: отдельно write/copy/readInto/capture.
   ByteBuffer GetDirectBufferCapacity и MemorySegment.ofBuffer могут
   иметь различную семантику capacity/position/limit — воспроизвести
   действующий контракт явно, проверить direct buffer, ranges, byte
   order, unsigned packet words, арендованные сроки жизни, не отдавать
   указатели на временные staging buffers. ReadInto копировать в
   ByteArray только после успешного GPU readback, без частичного
   повреждения. Для capture согласовать точный размер текущего
   frame/generation, не вводить вторую модель состояния.

6. **Open/close и удаление JNI**: только когда все оставшиеся
   операции мигрированы и квалифицированы. Тогда отдельно решить
   lifetime native library/Shared Arena и точный loader identity.
   Пока остался хотя бы один JNI вызов, сохранять прежний System.load
   и lookup существующего DLL, никогда не загружать вторую копию.
   Не убирать JNI header/legacy lifecycle заранее.

Каждый срез: отдельный логический commit с EN audit, точный исходный
Git SHA, статические/реальные JVM и C++ проверки, ABI/export fixture,
native Windows GPU test там, где он нужен. Не переписывать весь
backend одной не проверенной пачкой. Текущий срез пока **source-only**.

## Отдельный этап — перенос upload/write

Новый экспериментальный параметр JVM приложения
`-Darc.d3d12.panama.upload=true` независим от `arc.d3d12.panama.ready`.
По умолчанию остаётся существующий JNI `write`; все прочие вызовы
сохраняют выбранный ранее маршрут. Экспорт `arc_d3d12_write_v1`
содержит фиксированные int32 id/offset/size, borrowed source pointer и
отдельный ограниченный diagnostic buffer. FFM заимствует полную capacity
переданного bounded direct slice, включая read-only; не меняет position/limit.
Нативный D3D12 копирует bytes в собственную mapped upload page синхронно;
GPU обращается уже к этому ресурсу, который принадлежит command batch
до fence completion. Указатель JVM не хранится. Ошибки не переходят в JNI
повторно. Перед staging новая C ABI проверяет диапазон реального buffer,
отказывает READBACK и пересечение diagnostic/source.

[Точная архитектурная проверка и отдельный план реального GPU readback](../audit/2026-12-30-d3d12-panama-upload.md).
Для этой новой source-only ветки требуется та же прежняя
Windows x64 no-GPU проверка, расширенная до 25 обязательных JVM cases,
25 точных PE exports (старый JNI write сохранён) и третьего portable upload
C++ fixture. Обычная проверка не запускает GPU. Реальный GPU A/B, измерения
производительности и изменение default/pins в этот этап не входят.
