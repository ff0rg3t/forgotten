# Forgotten 1.4 — release notes

**Minecraft:** 1.21.4 (Fabric)
**Java:** 21
**Файл:** `build/libs/Forgotten.v1.4.jar`
**Размер:** 39 735 360 байт (~37.9 МБ)
**SHA-256:** `d2db85dd0023c1997f09ffef466870cd0efcbb8dde829831ac950c39942b6103`

## Главное

### ClickGUI
- Новый стиль **Qwen Test** — полностью отдельный экран (`QwenTestMenuScreen`), не ветка Tabs/Rock:
  - рельс категорий слева, список модулей в центре, инспектор настроек справа;
  - шапка с логотипом, поиском и закрытием;
  - окно таскается за шапку, списки и настройки скроллятся;
  - ЛКМ — вкл/выкл модуля, ПКМ — бинд, ESC — закрыть;
  - все типы настроек: boolean, number, mode, multi, string, key, color (hue-полоса), button.
- Стиль **Aurora Tabs**: индиго-стекло, северное сияние, бегущая искра, линза-иконка, орб-точка у активных модулей.
- Стили **Maximized** и **Dark Alpha**.
- Точный ввод чисел у всех `NumberSetting`: клик по значению → ввод → Enter применить, Esc отменить; значение не округляется до шага ползунка.
- Мини-плеер в ClickGUI (MPRIS/playerctl): play/pause, prev/next, seek.
- Исправлено «затемнение вместо GUI» при Iris-шейдерах: stencil в RockMenuScreen заменён на scissor; `drawBlur` безопасно пропускается, если шейдер не загружен.

### HUD
- Новый стиль **Aurora**, синхронизированный с Aurora Tabs: индиго-стекло, перелив, сияние, искра, двойной кант.
- В Aurora лого Forgotten увеличено и анимировано; надпись «forgotten» рисуется градиентом.
- Все шрифтовые иконки HUD (Watermark, Information, Keybinds, Staff, Potions) используют акцент Aurora; в остальных стилях — цвет темы.
- Стиль **Dark Alpha** для HUD.

### Aura
- Ротация **Hynuyan**: smootherstep, нулевые скорость/ускорение на концах рывка, доводящий рывок при опоздании.
- «Hynuyan скорость»: диапазон **1–1440 °/с**, шаг **1**.
- `pause(ms)` / `isPaused()`: атака, движение и ротация приостанавливаются, модуль не выключается.

### Оптимизация
- **AutoPot** — автоброс зелья мгновенного лечения с паузой Aura.
- **Optim** — отсечение невидимых сущностей/block-entity/частиц, лимит дальности, адаптив при низком TPS; новые миксины `BlockEntityRenderDispatcherMixin`, `ParticleCullMixin`.
- Шейдерпак: исправлен скайбокс под Iris, отключены DOF/motion blur в профилях, уменьшены выборки облаков/SSAO/звёзд, ранний выход motion blur.

## Установка
1. Fabric Loader 0.16.10+ для Minecraft 1.21.4, Java 21.
2. Положить `Forgotten.v1.4.jar` и Fabric API в папку `mods`.
3. Полностью перезапустить Minecraft (jar не подхватывается на лету).

## Проверка сборки
```bash
cd /home/wolf2016777/.claude/Pain
timeout 590 ./gradlew build --offline
# BUILD SUCCESSFUL
# deployToInstance -> .minecraftx/instances/Pain/mods/Forgotten.v1.4.jar
```

## Известные ограничения
- `StencilUtil` всё ещё используется в Classic ClickGUI и `TargetHudComponent` — возможен конфликт с Iris; при жалобах заменить на scissor.
- Визуальная проверка Qwen Test, Aurora HUD и Dark Alpha пользователем пока не подтверждена в игре.
- Flowey (VulkanMod) — отдельный проект, в этот релиз не входит.

## Публикация (не выполнена)
```bash
tools/publish_tg.sh build/libs/Forgotten.v1.4.jar "Forgotten 1.4 — Aurora + Qwen Test"
tools/publish_discord.sh build/libs/Forgotten.v1.4.jar
```
Перед публикацией: закоммитить изменения и поставить тег `v1.4` (сейчас изменения не закоммичены).
