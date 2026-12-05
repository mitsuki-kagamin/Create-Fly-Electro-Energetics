# Информационная сеть — полная спецификация

Это рабочая спецификация для исполнителя. Она уточняет `docs/info-wire-design.md` (общий замысел) и опирается на реальный код репозитория. Ничего из этого документа ещё не реализовано, если не сказано обратное. 

Имя пакета везде `com.george_vi.electroenergetics`. Пути даны от `src/main/java/com/george_vi/electroenergetics/`.

## 0. Что уже есть в коде (не переделывать)

- Типы проводов `INFO`, `GOLD_FAST`, `GOLD_POWER` в `CEEWireTypes`, с флагом `WireType.isSignal()` (`simulation/WireType.java`, билдер `.signal()`).
- `WireAssemblerModule.loadLazyConnections` пропускает провода с `isSignal()`. Информационные провода в электрическую цепь не попадают.
- Предметы: `info_wire`, `info_wire_spool`, `gold_fast_wire(_spool)`, `gold_power_wire(_spool)` в `CEEItems`; блок `info_bridge` (`CEEBlocks.INFO_BRIDGE`, простой `Block`, без логики и без BlockEntity).
- Показ в игре и скриншот: `src/gametest/.../CEEInfoWireShowcaseGameTest.java`.

Чего нет: сети данных, контактов на блоках, BlockEntity моста, периферии CC, окраски информационных проводов, рецептов, конфигов.

## 1. Термины

- **Информационный провод** — провод с `WireType.isSignal() == true`.
- **Контакт** — нод блока, к которому крепится информационный провод. Один на блок.
- **Сеть** (`InfoNetwork`) — связная компонента графа: вершины — контакты, рёбра — соединения информационных проводов одного канала.
- **Канал** — цвет провода (`DyeColor`) или «без цвета» (`null`). Провода разных каналов не соединяют сеть, даже если подключены к одному контакту (см. 4.4).
- **Источник** (`InfoSource`) — блок, который публикует значения. **Приёмник** (`InfoSink`) — блок, который принимает команды. Блок может быть и тем, и другим.
- **Мост** — блок `info_bridge`. Единственная точка, через которую CC читает и пишет сеть.

## 2. Устройство данных

### 2.1. Поля

```java
// content/info/InfoField.java
public record InfoField(String name, InfoType type, boolean readable, boolean writable,
                        String unit, double min, double max) {}
public enum InfoType { NUMBER, BOOLEAN, STRING }
```

Правила: имя поля — `[a-z][a-zA-Z0-9]{0,31}`; полей у одного устройства не больше `maxFieldsPerDevice` (по умолчанию 16); строка — до 32 символов; число — `double`, конечное (`NaN` и `Infinity` отклоняются при записи и заменяются на `0` при публикации); `min`/`max` проверяются только для записываемых `NUMBER` и для остальных игнорируются.

### 2.2. Интерфейсы

```java
// content/info/InfoSource.java — реализует BlockEntity (или SimulatedDevice)
public interface InfoSource {
    String infoType();                       // стабильный идентификатор типа, например "energy_meter"
    List<InfoField> infoFields();            // схема; вызывается при подключении, потом кэшируется
    void publishInfo(Map<String, Object> out); // заполнить значения; вызывается мостом/сетью по расписанию
    default boolean infoChanged() { return true; } // подсказка: false = значения не менялись, пропустить публикацию
}

// content/info/InfoSink.java
public interface InfoSink {
    /** Применить команду. Вернуть null при успехе, иначе короткий код ошибки (см. 2.4). Вызывается на серверном потоке. */
    @Nullable String applyInfoCommand(String field, Object value);
}
```

Значения в `out` и `value` — `Double`, `Boolean` или `String`. Целые передавать как `Double`.

### 2.3. Идентификатор устройства

Адрес устройства в сети — `BlockPos` блока. Строковая форма `"x,y,z"` (десятичные, через запятую, без пробелов). Метка (`label`) задаётся игроком или командой `setLabel` и хранится в `InfoLabelsSavedData` (по `BlockPos`, 32 символа, не влияет на адресацию).

### 2.4. Коды ошибок команд

`unknown_device`, `unknown_field`, `read_only`, `bad_type`, `out_of_range`, `rate_limited`, `network_busy`, `rejected` (приёмник отклонил значение), `not_loaded`.

## 3. Параметры уровней проводов

Параметры лежат в конфиге (`config/` — найти по образцу `CEEConfigs.server().maxWireLength`; добавить блок `infoNetwork`), значения по умолчанию:

| Уровень | Тип провода | publishPeriodTicks | maxWritesPerTick | maxDevices | maxLength |
|---|---|---|---|---|---|
| Обычный | `INFO` | 4 | 16 | 32 | как у `STANDARD` |
| Высокоскоростной | `GOLD_FAST` | 1 | 64 | 32 | как у `STANDARD` |
| Высокомощный | `GOLD_POWER` | 4 | 32 | 128 | как у `HEAVILY_INSULATED` |

Параметры сети определяются **самым слабым звеном**: по каждому параметру берётся минимум по всем проводам компоненты (по `maxDevices` тоже минимум). Это даёт понятное правило для игрока: «золото ускоряет только если вся линия золотая».

Метод доступа: `InfoTier.of(WireType)` возвращает запись `InfoTier(publishPeriodTicks, maxWritesPerTick, maxDevices)`; для неизвестных сигнальных типов — параметры `INFO`. Хранить таблицу в `CEEWireTypes`/отдельном классе, не в `WireType`.

## 4. Сеть

### 4.1. Классы

```
content/info/
  InfoField.java, InfoType.java, InfoSource.java, InfoSink.java    (см. раздел 2)
  InfoTier.java
  InfoNetwork.java            одна сеть: контакты, устройства, таблицы state/commands
  InfoNetworkManager.java     менеджер на ServerLevel: пересборка компонент, тик
  InfoDeviceEntry.java        запись об устройстве в сети
  InfoLabelsSavedData.java    метки устройств (SavedData)
  InfoContacts.java           помощник для добавления контакта в набор нодов блока
  InfoBridgeBlock.java, InfoBridgeBlockEntity.java
compat/computercraft/peripherals/InfoBridgePeripheral.java
```

Менеджер живёт в `InfrastructureSavedData` (поле `public InfoNetworkManager infoNetworks`, создаётся в конструкторе рядом с `wireSimulationState`). Состояние сетей **не сохраняется**: оно всегда пересобирается из проводов. Сохраняются только метки.

### 4.2. Контакт блока

- Контакт — нод с зарезервированным идентификатором `InfoContacts.NODE_ID = 0x2000`. Идентификаторы `0x1000..0x1031` заняты (`BundledWireNodeConfigurator`), `0..` используются силовыми нодами.
- Блок отдаёт свои ноды картой `Map<Integer, Vec3>` (см. `EnergyMeterBlock` около строки 138: `CEENodeConfigurations.…getNodes(state.getValue(FACING))`). Контакт добавляется в эту карту помощником:
  ```java
  Map<Integer,Vec3> nodes = new HashMap<>(config.getNodes(facing));
  InfoContacts.addContact(nodes, state);   // кладёт NODE_ID -> позиция контакта
  ```
- Позиция контакта: на грани, противоположной `FACING`, у центра (8, 8, 15.5 в пикселях блока, повернуть по `FACING`); для блоков без `FACING` — верхняя грань (8, 15.5, 8). Если контакт перекрывает силовой нод, сдвинуть на 3 пикселя по грани. Окончательное место подобрать глазами по скриншоту.
- Регистрация нода: после изменения набора нодов блока вызывается `InfrastructureSavedData.registerOrUpdateNodes(pos, nodeIds)` (публичный; блоки уже вызывают его в `onPlace` — см. `ElectricPumpBlock:69`, `DirectionalKineticElectricBlock:50`). **Нужно проверить** (до начала работы), какие именно блоки делают это сами, а какие нет. Известный факт: блок, поставленный командой `setblock`, ноды в тесте **не** регистрировал, тест вызывал `registerOrUpdateNodes` вручную.
- Контакт должен учитываться при пересоздании блока (`onPlace`, смена `FACING`) и при удалении (`removeNodes(pos)`).
- Контакт рисуется моделью: медная скоба 2×2 пикселя на нужной грани. Для блоков с готовыми моделями добавить элемент в JSON-модель (или отдельный `PartialModel` поверх). Образец цвета — медный кончик из `item/copper_wire.png`.

### 4.3. Источник правды о проводах

Граф информационных проводов берётся из `WireSimulationState.getAllConnections()` — это `Set<Map.Entry<InWorldNodeConnection, ConnectionEntry>>`; у записи доступны `connection.node1()`, `connection.node2()` (оба `InWorldNode` с `sourcePos()`), `connectionEntry.wireData.wireType()`. Отбирать соединения с `wireType().isSignal()`.

Хуки изменения графа — в `InfrastructureSavedData`: `connect(...)` (строка ~706/714/739), `removeConnection(...)` (~656/688), `removeNodes(pos)` (~946), `removeNode(node)` (~1027), `registerOrUpdateNodes(...)` (~473). Добавить в каждый вызов `infoNetworks.markDirty()` (только если соединение сигнальное или удаляется нод блока с контактом, но допустимо вызывать всегда: пересборка дешёвая и ленивая).

### 4.4. Пересборка компонент

Алгоритм `InfoNetworkManager.rebuild()` (вызывается в начале тика, если `dirty`):

1. Собрать множество вершин: контакты (`InWorldNode.id() == NODE_ID`), у которых есть хотя бы одно сигнальное соединение.
2. Построить список рёбер: сигнальные соединения, группируя по каналу провода (канал берётся из `WireType`: у `Dyeable`-типа — `dyeColor`, иначе `null`).
3. Обход в ширину внутри одного канала даёт компоненты. Каждая компонента — один `InfoNetwork` с полем `channel`.
4. Для каждой вершины-блока: `BlockEntity` на `sourcePos()`, если загружен чанк. Если блок реализует `InfoSource`/`InfoSink` — создать/обновить `InfoDeviceEntry`.
5. Параметры сети — по разделу 3 (минимум по проводам компоненты).
6. Если устройств больше `maxDevices` — оставить первые по порядку обхода, остальным выставить `overflow=true` (они не публикуются и не принимают команды, мост сообщает `network_busy`).
7. Переиспользовать старые таблицы состояния для вершин, которые остались в компоненте (чтобы не терять данные при каждом изменении провода).

Контакты в незагруженных чанках из сети исключаются; при загрузке чанка срабатывает `registerOrUpdateNodes`, это снова помечает граф грязным.

### 4.5. Такт сети

Каждый серверный тик (`InfoNetworkManager.tick(long gameTime)`, вызывается из места, где уже тикает инфраструктура — найти вызов тика `InfrastructureSavedData`/`SimulationTicker` и вставить рядом):

1. Если `dirty` — `rebuild()`.
2. Для каждой сети:
   1. **Команды.** Обработать до `maxWritesPerTick` команд из очереди `commands` (FIFO). Для каждой: найти `InfoDeviceEntry`, проверить поле (`unknown_field`/`read_only`), тип и диапазон, вызвать `InfoSink.applyInfoCommand`. Результат записать в `lastError[deviceId]`. Остальные команды остаются в очереди; если очередь длиннее `maxWritesPerTick * 20`, новые записи отклоняются с `rate_limited`.
   2. **Публикация.** Для устройств, у которых `gameTime % publishPeriodTicks == (hash(pos) % period)` (чтобы разнести нагрузку), вызвать `publishInfo(out)` и положить результат в `state[deviceId]`, присвоив `version++`. Если `infoChanged() == false`, пропустить.
3. Опциональные подписчики (раздел 8) получают уведомление после публикации.

Задержка чтения: от 1 тика (`GOLD_FAST`) до `publishPeriodTicks + 1` тиков. Запись применяется на следующем такте сети (то есть до `maxWritesPerTick` команд за тик).

### 4.6. Состояние сети (в памяти)

```java
final class InfoNetwork {
    final UUID id;                                  // не сохраняется
    @Nullable DyeColor channel;
    InfoTier tier;
    final Set<InWorldNode> contacts;
    final Map<BlockPos, InfoDeviceEntry> devices;   // порядок обхода сохранять (LinkedHashMap)
    final ArrayDeque<Command> commands;
    final Set<BlockPos> bridges;                    // мосты в сети (по BlockPos)
}
record Command(BlockPos target, String field, Object value, long enqueuedAt) {}
final class InfoDeviceEntry {
    BlockPos pos; String type; List<InfoField> fields;
    Map<String,Object> state;  long version;  @Nullable String lastError;
    boolean overflow;
}
```

Потоки: всё выполняется на серверном потоке. CC вызывает периферию из потока компьютера, поэтому мост **не** обращается к сети напрямую: методы периферии, которые меняют состояние, помечаются как `@LuaFunction(mainThread = true)`. Чтение допускается без `mainThread`, только если чтение идёт из `volatile`-снимка, который сеть публикует по `version`; для простоты первой реализации использовать `mainThread = true` и для чтения (CC сам сериализует вызовы и платит один тик).

## 5. Мост и периферия CC

### 5.1. Блок

`InfoBridgeBlock` — блок с BlockEntity `InfoBridgeBlockEntity extends SmartBlockEntity` (как `EnergyMeterBlockEntity`). Регистрация: `CEEBlockEntityTypes.INFO_BRIDGE` по образцу `ENERGY_METER` (строка ~66 `CEEBlockEntityTypes`). Состояние блока: `FACING` (контакт на задней грани) — заменить текущий простой `Block::new` в `CEEBlocks.INFO_BRIDGE` на `InfoBridgeBlock`; модель/блокстейт для `facing` повторить из простого блока с поворотами `x`/`y` (образец: `src/generated/.../blockstates/converter.json`; мост проще — только `facing`).

Мост имеет контакт (раздел 4.2) и входит в сеть как обычный узел. К сети подключён один контакт, поэтому мост принадлежит ровно одной сети; если провод удалён — мост «без сети» (методы периферии возвращают пустые данные).

### 5.2. Периферия

Подключение — по образцу `compat/computercraft/CEEComputerPeripherals.registerPeripheral`: `BlockEntityBehaviour.add(type, ComputerBehaviour::new)` и `PeripheralLookup.get().registerForBlockEntity(...)`. Класс `InfoBridgePeripheral extends SyncedPeripheral<InfoBridgeBlockEntity>`; тип: `"ElectroEnergetics_InfoBridge"`. Регистрация в `CEEComputerPeripherals.register()` — только если загружен мод `computercraft` (там уже стоит это условие в `CreateElectroEnergetics.java`).

Без CC мост работает как блок: сеть и приёмники продолжают работать (раздел 8).

### 5.3. Lua API

Идентификатор устройства — строка `"x,y,z"` (см. 2.3).

| Метод | Возвращает | Описание |
|---|---|---|
| `getChannel()` | `string \| nil` | цвет канала (`"red"`, …) или `nil` |
| `getTier()` | `table` | `{publishPeriodTicks, maxWritesPerTick, maxDevices}` |
| `getDevices()` | `table[]` | список `{id, pos={x,y,z}, label, type, overflow, fields={{name,type,readable,writable,unit,min,max},…}}` |
| `read(id)` | `table` | `{field = value, …}` последнее опубликованное; ошибка `unknown_device` |
| `readAll()` | `table` | `{[id] = {field = value}}` для всей сети одним вызовом |
| `getVersion(id)` | `number` | версия снимка устройства (растёт при каждой публикации) |
| `write(id, field, value)` | `boolean, string?` | постановка команды в очередь; `true`, либо `false` и код ошибки |
| `writeMany(commands)` | `number, string?` | массив `{id, field, value}`; возвращает число принятых; остановка на первой ошибке |
| `setLabel(id, label)` | `boolean` | задать метку |
| `getLastError(id)` | `string \| nil` | последняя ошибка применения команды приёмником |

Ограничения: `write`/`writeMany` ограничены `maxWritesPerTick` на сеть за тик (лишние уходят в очередь, потом `rate_limited`); имена — как в `InfoField.name`.

События (необязательно, вторая итерация): `peripheral`-событие `info_update` с параметрами `(side, id, version)` через `IComputerAccess.queueEvent` при публикации нового состояния. Подписка на устройство — `subscribe(id)`/`unsubscribe(id)`. Это нужно только для реакций без опроса.

### 5.4. Пример для документации

```lua
local bridge = peripheral.find("ElectroEnergetics_InfoBridge")
for _, d in ipairs(bridge.getDevices()) do print(d.id, d.type, d.label) end
bridge.write("100,64,200", "targetPower", 500)
print(bridge.read("100,64,200").currentPower)
```

## 6. Участники сети: первые блоки и их поля

Порядок раскатки (по одной на коммит), у каждого — схема полей. Значения единиц — в тех же единицах, что и в существующих периферий (`compat/computercraft/peripherals/*`).

1. `energy_meter` (`content/energy_meter/EnergyMeterBlockEntity`): `connected` BOOLEAN r; `totalEnergy` NUMBER r (Вт·ч, с учётом `scale`). Совпадает с `EnergyMeterPeripheral`.
2. `accumulator` (`content/accumulator`): `charge` NUMBER r (Вт·ч), `chargePercent` NUMBER r; `cells` NUMBER r (1 или 2). Совпадает с `AccumulatorPeripheral`.
3. `voltmeter`, `ammeter` (`content/gauge/ElectricGaugeBlockEntity`): `value` NUMBER r (по типу — вольты или амперы). Совпадает с `ElectricGaugePeripheral`.
4. `electric_motor` (`content/electric_motor/ElectricMotorBlockEntity`): `speed` NUMBER r (об/мин), `targetPower` NUMBER r/w, `direction` NUMBER r/w (−1, 0, 1), `enabled` BOOLEAN r/w, `power` NUMBER r. Приёмник: `applyInfoCommand` меняет настройки через существующие `ServerScrollValueBehaviour`.
5. `potentiometer`, `variac`: `ratio` NUMBER r/w (0..1). Приёмник пишет в `ServerScrollValueBehaviour` (см. `PotentiometerBlockEntity`).
6. Переключатели (`cut_off_switch`, `high_voltage_switch`, `relay`): `closed` BOOLEAN r/w.
7. `fuse`: `blown` BOOLEAN r. `electrical_panel`: `power` NUMBER r.
8. Остальные блоки — по списку в `CEEBlockEntityTypes`; для каждого определить 1–4 осмысленных поля. Блоки без BlockEntity получают источник через `SimulatedDevice` (см. `devices/device/SimulatedDevice`).

Существующие периферии (`EnergyMeterPeripheral` и т. д.) **не удалять**: они остаются для обратной совместимости. Новая периферия — только мост.

## 7. Безопасность и права

- Информационный провод не несёт ток и не взаимодействует с `WireElectrocutionModule` и `WireLifetimeModule` (напряжения на контактах нет; провода `invulnerable`, `maxTemperature = Double.MAX_VALUE`).
- Команды принимаются только через мост (то есть только от компьютера CC, подключённого к мосту).
- Приёмник сам решает, принять ли значение (`applyInfoCommand`), и обязан проверить диапазон сам; сеть проверяет лишь тип и `min`/`max` из схемы.
- Нагрузка: лимиты из раздела 3; `maxFieldsPerDevice`; максимальная длина очереди команд; публикация разнесена по тикам.

## 8. Режим без CC (собственный протокол)

Нужен минимум для режима «flexible» электромотора (см. `ROADMAP.md`). Интерфейс подписчика:

```java
public interface InfoListener { void onInfoPublished(BlockPos device, Map<String,Object> state, long version); }
```

`InfoNetwork.subscribe(BlockPos listenerDevice, InfoListener l)`; вызывается после публикации (4.5, шаг 3). Моторы подписываются на соседей в своей сети и согласуют мощность. Детали протокола согласования — отдельный документ после готовности сети (не входит в эту спецификацию).

## 9. Окраска информационных проводов

Сейчас `INFO` не окрашивается. Чтобы каналы заработали:

1. Сделать `INFO` типом `Dyeable` (как `STANDARD`): массив `COLORED_INFO_WIRES` и `.dyeable(COLORED_INFO_WIRES)` в `CEEWireTypes`, по образцу `COLORED_WIRES`/`STANDARD` (цикл, регистрирующий `"colored_" + color.getSerializedName()` — около строки 54 `CEEWireTypes`).
2. Модели сегментов `colored_info_wire/<color>.json` и `PartialModel[] COLORED_INFO_WIRE_SEGMENTS` в `CEEPartialModels`; текстуры — перекраска `block/info_wire.png` (скрипт-образец: `docs/design/info-wire/make-textures.py`, см. HANDOFF).
3. `InfoTier` и канал берутся у окрашенного типа так же, как у исходного.
4. Окраска существующими средствами: `DyeWireInteractionBehaviour` и `WireSpoolItem` (проверка `player.getOffhandItem().has(DataComponents.DYE)`).

## 10. Тесты

Чистые юнит-тесты в `src/test/java/.../simulation/` или новом `info/` (JUnit 5, как `ReferenceParityTest`):

- `rebuild`: компоненты из набора рёбер, каналы разделены, `overflow`, переиспользование состояния.
- `tick`: лимит `maxWritesPerTick`, очередь, `rate_limited`, разнесение публикаций.
- Коды ошибок команд.
- `InfoTier`: минимум по проводам.

Для этого `InfoNetworkManager` строить на абстракции графа (список рёбер и функция «найти устройство по `BlockPos`»), без прямой зависимости от `InfrastructureSavedData` и `ServerLevel`.

Клиентский gametest (`src/gametest/...`): по образцу `CEEInfoWireShowcaseGameTest` построить сеть из двух коннекторов с блоком-источником и мостом, вызвать методы периферии напрямую из теста и проверить значения. Ноды в тесте регистрировать явно (`sd.registerOrUpdateNodes(pos, List.of(...))`).

Запуск (Linux, без экрана) — см. `docs/HANDOFF.md`, раздел «Как собирать и тестировать».

## 11. Этапы и критерии готовности

| Этап | Что сделать | Готово, когда |
|---|---|---|
| N1 | Классы данных (раздел 2), `InfoTier`, конфиги, `InfoNetwork`, `InfoNetworkManager` с `rebuild` и `tick`, юнит-тесты | `./gradlew test` зелёный, тесты из раздела 10 есть |
| N2 | Хуки графа в `InfrastructureSavedData` (4.3), подключение тика менеджера | gametest строит сеть из двух контактов и менеджер видит одну сеть |
| N3 | `InfoContacts`, контакт на `energy_meter`, модель контакта | в gametest провод крепится к контакту, скриншот показывает скобу |
| N4 | `InfoBridgeBlock` + `InfoBridgeBlockEntity` + `InfoBridgePeripheral`, регистрация в `CEEComputerPeripherals` | gametest вызывает `getDevices()` и `read()` у моста, видит счётчик |
| N5 | `write`/`writeMany` и приёмник у `electric_motor` | gametest записывает `targetPower` и мотор меняет настройку |
| N6 | Окраска проводов и каналы (раздел 9) | два канала в одном мире не смешиваются (тест) |
| N7 | Раскатка на остальные блоки (раздел 6), переводы, рецепты, Ponder и страница в книге | список блоков закрыт, `./gradlew build` зелёный |

Каждый этап — отдельный коммит с зелёной сборкой.

## 12. Открытые вопросы (решить с автором)

- Окончательные рецепты и баланс (в `docs/info-wire-design.md` раздел 10 — предварительные).
- Что делать, если мост подключён к сети с `overflow` устройствами (сейчас: молча пропускать и сообщать `network_busy`).
- Нужен ли GUI моста (список устройств и меток) — в этой версии нет.
- Конкретные значения конфигов раздела 3 — оценить в игре.
