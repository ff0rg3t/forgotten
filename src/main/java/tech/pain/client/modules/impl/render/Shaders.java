package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import tech.pain.base.events.impl.player.EventUpdate;
import tech.pain.base.shaders.ShaderBootstrap;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.ModeSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;

/**
 * Шейдеры прямо из меню клиента. Включение модуля включает во встроенном Iris пак Pain Shaders,
 * выключение — отключает шейдеры. Настройки модуля записываются в файл настроек пака, и Iris его перечитывает.
 * Iris — отдельный мод, поэтому обращаемся к нему через рефлексию.
 */
@ModuleAnnotation(
   name = "Shaders",
   category = Category.RENDER,
   description = "Встроенные шейдеры Forgotten Shaders: тени, отражения, свечение, размытие в движении"
)
public final class Shaders extends Module {
   public static final Shaders INSTANCE = new Shaders();
   private final ModeSetting pack = new ModeSetting("Шейдер", "Forgotten Shaders");
   private final ModeSetting profile = new ModeSetting("Качество", "forgotten", "Быстро", "Красиво", "Максимум");
   private final BooleanSetting shadows = new BooleanSetting("Тени от солнца", false);
   private final BooleanSetting bloom = new BooleanSetting("Свечение", true);
   private final BooleanSetting motionBlur = new BooleanSetting("Размытие в движении", true);
   private final NumberSetting motionBlurStrength = new NumberSetting("Сила размытия", 0.5F, 0.1F, 1.0F, 0.1F, (java.util.function.Supplier<Boolean>)() -> this.motionBlur.isEnabled());
   private String applied = "";
   private long changedAt;
   private String pending = "";
   private boolean irisPending;

   private Shaders() {
   }

   @Override
   public void onEnable() {
      super.onEnable();
      this.apply(true);
   }

   @Override
   public void onDisable() {
      super.onDisable();
      // если модуль в этом запуске не включали, шейдеры не трогаем: их могли включить в самом Iris
      if (!this.applied.isEmpty()) {
         this.setIris(false);
      }

      this.applied = "";
   }

   @EventTarget
   public void onUpdate(EventUpdate event) {
      // включение на старте может прийти раньше, чем Iris создаст свой конфиг, — повторяем в тике
      if (this.irisPending) {
         this.setIris(true);
      }

      // настройку могли покрутить несколько раз подряд — перезагружаем шейдеры один раз, когда она устоялась
      String now = this.options();
      if (!now.equals(this.pending)) {
         this.pending = now;
         this.changedAt = System.currentTimeMillis();
      } else if (!now.equals(this.applied) && System.currentTimeMillis() - this.changedAt > 700L) {
         this.apply(false);
      }
   }

   /** Настройки пака в том виде, в каком Iris хранит их в файле «имя пака.txt». */
   private String options() {
      StringBuilder sb = new StringBuilder();
      boolean fast = this.profile.is("Быстро");
      boolean max = this.profile.is("Максимум");
      boolean fancy = this.profile.is("Красиво") || max;
      sb.append("BLOOM=").append(this.bloom.isEnabled() && !fast).append('\n');
      sb.append("CLOUD_STYLE=").append(fast ? 0 : 1).append('\n');
      // 2 — полное качество (12 шагов по облаку), 6 — 4 шага (втрое дешевле), 9 — минимум
      sb.append("CLOUD_QUALITY=").append(fast ? 6 : max ? 2 : fancy ? 2 : 3).append('\n');
      sb.append("WATER_NORMALS=").append(fancy).append('\n');
      sb.append("REFLECTIONS=").append(fast ? 0 : max ? 2 : fancy ? 3 : 1).append('\n');
      sb.append("TAA_MODE=").append(max ? 1 : 0).append('\n');
      // SMAA и DOF — отдельные проходы: в лёгком режиме они вообще выключаются
      sb.append("SMAA=").append(!fast).append('\n');
      sb.append("DOF=").append(!fast).append('\n');
      sb.append("SSAO=").append(max).append('\n');
      sb.append("DYNAMIC_SHADOWS=").append(this.shadows.isEnabled()).append('\n');
      sb.append("DYNAMIC_SHARPENING=").append(max).append('\n');
      // блеск из Weather: под шейдерами это лужи с отражениями, чем сильнее — тем их больше
      float shine = WeatherControl.INSTANCE.shineLevel();
      sb.append("PUDDLES=").append(!fast).append('\n');
      sb.append("PUDDLE_COVERAGE=").append(String.format(java.util.Locale.ROOT, "%.2f", shine > 0.0F ? 0.35F + 0.45F * shine : 0.45F)).append('\n');
      if (shine > 0.0F && !fast) {
         // лужам нужно хоть какое-то отражение
         sb.append("REFLECT_SUN=true\n");
      }

      sb.append("MOTION_BLUR=").append(this.motionBlur.isEnabled() && !CameraRecorder.INSTANCE.blurOff()).append('\n');
      sb.append("MOTION_BLUR_STRENGTH=").append(String.format(java.util.Locale.ROOT, "%.1f", this.motionBlurStrength.getCurrent())).append('\n');
      // наше небо перекрывает скайбокс пака: без этого deferred пака добавил бы его поверх
      boolean customSky = SkyShader.INSTANCE.isEnabled() && SkyShader.INSTANCE.overridePackSkybox.isEnabled();
      sb.append("CUSTOM_SKYBOXES=").append(customSky).append('\n');
      sb.append("CUSTOM_SKY=").append(customSky).append('\n');
      return sb.toString();
   }

   /** Применить настройки сразу (без ожидания), если модуль включён. */
   public void refreshNow() {
      if (this.isEnabled()) {
         this.apply(false);
      }
   }

   private void apply(boolean force) {
      String now = this.options();
      if (!force && now.equals(this.applied)) {
         return;
      }

      try {
         Path file = FabricLoader.getInstance().getGameDir().resolve("shaderpacks").resolve(ShaderBootstrap.PACK + ".txt");
         Files.createDirectories(file.getParent());
         Files.writeString(file, now, StandardCharsets.UTF_8);
      } catch (Exception e) {
         System.err.println("[Forgotten] Не удалось записать настройки шейдеров: " + e);
      }

      this.applied = now;
      this.pending = now;
      this.setIris(true);
   }

   /**
    * Опция пака для другого модуля: дописывается в файл настроек, остальное не трогается.
    * Так «SkyShader» гасит скайбокс пака, чтобы поверх был свой.
    */
   public void setPackOption(String key, boolean value) {
      try {
         String packName = ShaderBootstrap.PACK;
         if (FabricLoader.getInstance().isModLoaded("iris")) {
            try {
               Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
               Object config = iris.getMethod("getIrisConfig").invoke(null);
               if (config != null) {
                  java.util.Optional<?> opt = (java.util.Optional<?>) config.getClass().getMethod("getShaderPackName").invoke(config);
                  if (opt != null && opt.isPresent()) {
                     packName = (String) opt.get();
                  }
               }
            } catch (Throwable ignored) {
            }
         }

         Path file = FabricLoader.getInstance().getGameDir().resolve("shaderpacks").resolve(packName + ".txt");
         java.util.List<String> lines = Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : new java.util.ArrayList<>();
         String line = key + "=" + value;
         boolean found = false;

         for (int i = 0; i < lines.size(); ++i) {
            if (lines.get(i).startsWith(key + "=")) {
               lines.set(i, line);
               found = true;
               break;
            }
         }

         if (!found) {
            lines.add(line);
         }

         Files.createDirectories(file.getParent());
         Files.writeString(file, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
         this.reloadIris();
      } catch (Exception e) {
         System.err.println("[Forgotten] Не удалось записать опцию шейдеров " + key + ": " + e);
      }
   }

   /** Перечитать шейдеры Iris (он отдельный мод, поэтому через рефлексию). */
   private void reloadIris() {
      if (!FabricLoader.getInstance().isModLoaded("iris")) {
         return;
      }

      try {
         Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
         Object config = iris.getMethod("getIrisConfig").invoke(null);
         if (config == null) {
            this.irisPending = true;
            return;
         }

         if (config.getClass().getMethod("areShadersEnabled").invoke(config) == Boolean.TRUE) {
            iris.getMethod("reload").invoke(null);
         }
      } catch (Throwable t) {
         System.err.println("[Forgotten] Iris не перечитал настройки: " + t.getCause());
      }
   }

   private void setIris(boolean enabled) {
      if (!FabricLoader.getInstance().isModLoaded("iris")) {
         return;
      }

      try {
         Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
         Object config = iris.getMethod("getIrisConfig").invoke(null);
         if (config == null) {
            // Iris ещё не поднял конфиг (включение модуля на старте) — повторим в тике
            this.irisPending = enabled;
            return;
         }

         this.irisPending = false;
         config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, enabled);
         if (enabled) {
            config.getClass().getMethod("setShaderPackName", String.class).invoke(config, ShaderBootstrap.PACK);
         }

         config.getClass().getMethod("save").invoke(config);
         iris.getMethod("reload").invoke(null);
      } catch (Throwable t) {
         Throwable cause = t.getCause() == null ? t : t.getCause();
         System.err.println("[Forgotten] Iris не переключился: " + cause);
      }
   }
}
