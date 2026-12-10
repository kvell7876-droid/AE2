# NOTES (карта проекта AssetsExtractor)

Клиентский мод NeoForge 1.21.1, modid `assets_extractor`, пакет `com.assetsextractor`, автор saiYa, MIT. Для авторов ресурспаков. Зависимостей от чужих модов нет: всё читается рефлексией.
Сборка: GitHub Actions (локально без библиотек Minecraft не собрать; ядро `core` компилируется и тестируется обычным `javac`).

## Где что лежит (`src/main/java/com/assetsextractor`)
- `AssetsExtractor` — вход мода, вешает команду. `Extractor` — константы, логгер, `PACK` (`assets_extractor`), `PACK_FORMAT` (34).
- `ExtractorCommand` — `/assetsextractor`: `help`, `export entity`, `export armor|item` (заглушки «пока нет»).
- `export/EntityExporter` — единственное, что знает Minecraft: берёт моба под прицелом, находит рендерер и модель (`LivingEntityRenderer.getModel()`, иначе первое поле типа `Model`), текстуру (`getTextureLocation`), копирует PNG из ресурсов, собирает zip.
- `core/` — чистая Java без Minecraft (проверяется `javac` и `tools/reader-test`):
  - `Reflect` — чтение полей и методов по имени; `Json` / `JsonParser` — маленькие писатель и читатель JSON;
  - `LLibraryReader` — читает модель LLibrary в дерево `PartNode`/`CubeNode`; `ModelDocument` — это дерево как карта;
  - `GeoModel` — карта → файл модели (`.geo.json`, Bedrock-геометрия); `FormatDoc` — текст `FORMAT.txt`; `GeoPaths`; `ExportBundle` — файлы и запись zip;
  - `GeoImport` — читает правленый `.geo.json` (новый и старый формат) в `EditedModel` (абсолютные коробки по костям); `LLibraryPatcher` — подменяет `cubeList` частей живой модели.
- Ресурсы: `lang/{en_us,ru_ru}.json` (ключи `assets_extractor.cmd.*`).

## Как устроена модель LLibrary (проверено по байткоду из Mowzie's Mobs 1.8.2)
- `BasicModelBase.boxList` — все части; `BasicModelRenderer.childModels` — иерархия; поля позы: `rotationPoint*`, `rotateAngle*`, `defaultPosition*`, `defaultRotation*`, `scale*`, `opacity`, `showModel`.
- Имя части — имя поля класса модели, которое её держит (у `ModelWroughtnaut` около 80 публичных полей `AdvancedModelRenderer`: `chest`, `head`, `axeBladeLeft`...).
- `ModelBox(texU, texV, x, y, z, dx, dy, dz, deltaX, deltaY, deltaZ, mirror, texW, texH)`: хранит `posX1..posZ2` = origin и origin+size БЕЗ inflate; шесть `TexturedQuad` с UV вершин (нормированные, делить не надо: `u * texW`). Раскладка как у ванильного куба: down (u1..u2, v0..v1), up (u2..u3, v0..v1), west (u0..u1, v1..v2), north (u1..u2, v1..v2), east (u2..u4, v1..v2), south (u4..u5, v1..v2), где u0=texU, u1=u0+dz, u2=u1+dx, u3=u2+dx, u4=u2+dz, u5=u4+dx, v0=texV, v1=v0+dz, v2=v1+dy.
- Обратный расчёт: texU = minU(нижней грани) − dz, texV = minV(нижней); inflate = origin − min(вершины); mirror = у грани на минимальном x область UV начинается не с texU, а с texU+dz+dx (при mirror нормали остаются наружными, их знак не годится). Результат сверяется с раскладкой (`uv_exact`).
- **Иерархия не всегда дерево.** У Железнокованного `groinJoint` добавлен как ребёнок и к `waist`, и к служебной кости `groin` (`addChild` дважды). `ModelWroughtnaut.renderToBuffer` рисует только `rootBox`; `groin` и `waistBendController` не рисуются вообще (они держат позу). Читалка ставит часть с несколькими родителями под того, кого рисует модель (по `RenderProbe`), нерисуемые корни помечает `rendered: false`.
- **Подмена геометрии**: у части публичный изменяемый `cubeList`, `AdvancedModelRenderer$ModelBox` имеет публичный конструктор `(int,int,float×9,boolean,float,float)`; класс куба берётся у уже существующего куба части (запасной путь: по имени `AdvancedModelRenderer$ModelBox`). Коробка относительна точки вращения части: относительное = абсолютное (из файла) минус сумма `default`-точек по иерархии (та же иерархия, что при экспорте, поэтому `RenderProbe` нужен и при подмене). Всё создаётся заранее и меняется только если все коробки построены.
- Координаты (файл `.geo.json`): `(x, y, z) -> (x, 24 - y, z)`, `origin` куба = меньший угол, позиции костей абсолютные (в коде относительные, складываются по иерархии). Сверено с числами ванильного Bedrock-игрока (правая рука: pivot (-5, 22, 0), origin x -8, y 12). Знаки поворотов костей: `GeoModel.ROTATION_SIGN = {-1, 1, -1}` (вывод: отражение по y меняет знак поворота вокруг x и z); если в Blockbench позы выглядят зеркально, менять только эту константу, на кубы это не влияет.
- Базовая поза (`default*`) у Железнокованного это Т-поза: руки разведены, колени согнуты; в игре сверху идёт анимация (`current_*` отличаются у ног, рук, `rootBox`).
- Порядок поворотов у `BasicModelRenderer.translateRotate`: translate(pivot/16), затем `mulPose` по Z, потом Y, потом X (матрица Rz·Ry·Rx); позиция ребёнка задана относительно родителя.
- Анимации Железнокованного, Frostmaw, Foliaath, Grottol, Naga (`MowzieEntityModel`) заданы в коде ключевыми кадрами (`startKeyframe`/`endKeyframe`, `*_ANIMATION`), не файлами. Часть мобов Mowzie (Umvuthana, Umvuthi, Sculptor, Elokosa, Bluff...) уже на GeckoLib и имеет `.geo.json`/`.animation.json`: экспорт им не нужен.
- Born in Chaos: броня и предметы на `LayerDefinition`+`ModelLayerLocation` (21 класс в `client/model`), мобы на GeckoLib.

## Пайплайн
**Сделано**
- 0.2.1: владелец уточнил цель: после команды должна быть МОДЕЛЬ (не `.bbmodel`), которую Blockbench открывает и в которую экспортирует обратно. Экспорт теперь пишет сразу `.geo.json` по пути пака; убраны `.bbmodel`, сырой `.model.json`, `BbModel`, `BbImport`, `tools/convert`. Тест на настоящем байткоде проходит (10 проверок).
- 0.2.0: цикл «экспорт → Blockbench → Export Bedrock Geometry → пак → игра»: `GeoImport`, `LLibraryPatcher`, `PackModels`, команда `check`. Проверено на настоящем байткоде `ModelBox` (круг: модель → правка → подмена → чтение). Не проверено: сам Blockbench и подмена в игре.
- 0.1.1: первая проверка в игре прошла (владелец экспортировал Железнокованного: 74 части, 71 куб, 128x128, текстура скопирована). Найдено: Blockbench не открывал файл (собственный формат) → в 0.2.1 экспорт пишет обычный `.geo.json`; ноги были перекручены (неверный родитель `groinJoint`) → `RenderProbe` и правило нескольких родителей.
- 0.1.0: каркас, `export entity` для моделей LLibrary, формат `assets_extractor:model` v1, zip-ресурспак с `FORMAT.txt` и `REPORT.txt`. Читалка проверена на настоящем байткоде `ModelBox` (60 коробок, 0 расхождений).

**Дальше, по порядку**
1. Проверить в игре 0.2.1 (подмена): экспортировать, открыть `.geo.json` в Blockbench (File > Open Model), увеличить кубы головы, Export Bedrock Geometry, положить файл в пак по тому же пути (он уже указан в архиве), F3+T, `/assetsextractor check`, посмотреть, изменилась ли голова. Затем 0.1.1: строка `Render probe: ... probe used` в `latest.log`, в `REPORT.txt` нерисуемые части `groin, waistBendController`, в Blockbench ноги симметричны. Если проба не сработала, смотреть лог (`Render probe not available`).
2. (сделано в коде, ждёт проверки в игре) Подмена геометрии из пака («метод Б»). Позже, при желании: применять и точки вращения (`pivot`), вращение отдельных кубов (через дочернюю часть), per-face UV (через ручное создание граней).
3. Броня на `LayerDefinition` (Born in Chaos): экспорт (`ModelPart`-дерево, нужны доступ к закрытым полям `cubes`) и подмена `LayerDefinition` из пака.
4. `export item` (предмет в руке).
5. По желанию: позы по кадрам и замена анимаций через GeckoLib («метод А»).

## Правила работы (от владельца проекта)
- Одна задача за раз. Без тяжёлых решений и костылей. Архив проекта присылать с каждой версией.
- Каждая новая фишка сразу получает проверку в логе и в `REPORT.txt`.
- В каждом обновлении удалять неиспользуемое. Версия в `gradle.properties` (`modVersion`).
