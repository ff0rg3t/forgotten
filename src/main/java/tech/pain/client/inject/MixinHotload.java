package tech.pain.client.inject;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Горячая работа миксинов в живом процессе.
 * 1) Mixins.addConfiguration("pain.mixins.json") — публичная рантайм-точка sponge-mixin (0.8.7-ядро):
 *    хуки применяются к классам, загружаемым ПОСЛЕ вызова.
 * 2) Instrumentation от шим-агента MCJL: retransform уже загруженных целевых классов из refmap —
 *    класс прогоняется через трансформер заново с доставленным конфигом, хуки встают на место.
 * Ограничение: статические инжекты классов, инициализированных до инжекта, не переприменяются —
 * класс уже прошёл <clinit>; всё остальное по ванильным ожиданиям mixin.
 */
final class MixinHotload {
   private static final String CONFIG = "pain.mixins.json";
   private static final String REFMAP = "painpepe-refmap.json";
   private static final Pattern DESCRIPTOR = Pattern.compile("L([\\w/$]+);");
   // не PlaneD: таргеты из refmap — это описатели типов; свои пакеты (java.*) не перетукиваем
   private static final String[] SKIP = {"java/", "javax/", "com/sun/", "sun/", "jdk/", "org/spongepowered/", "org/objectweb/"};

   private MixinHotload() {
   }

   static void hotload() {
      boolean added;
      try {
         org.spongepowered.asm.mixin.Mixins.addConfiguration(CONFIG);
         added = true;
         System.out.println("[Forgotten/inject] mixin-конфиг добавлен рантайм-API");
      } catch (Throwable t) {
         // сервис не нашёл конфиг в своей видимости — ресурс живёт в system-вложенном jar
         added = false;
         System.out.println("[Forgotten/inject] Mixins.addConfiguration не получилось: " + t);
      }

      if (!added) {
         return;
      }

      Instrumentation inst = agentInstrumentation();
      if (inst == null) {
         System.out.println("[Forgotten/inject] нет Instrumentation от агента: хуки лягут только на классы, загруженные после инжекта");
         return;
      }

      applyRetransform(inst);
   }

   /** Instrumentation кладёт шим-агент MCJLBootstrap в static-поле INST */
   private static Instrumentation agentInstrumentation() {
      Class<?> bootstrap = null;
      String[] classNames = {"MCJLBootstrap"};
      for (String name : classNames) {
         try {
            bootstrap = Class.forName(name);
            break;
         } catch (ClassNotFoundException e) {
            try {
               bootstrap = Class.forName(name, true, ClassLoader.getSystemClassLoader());
               break;
            } catch (ClassNotFoundException e2) {
               // пробуем следующий вариант
            }
         }
      }

      if (bootstrap == null) {
         return null;
      }

      try {
         Field field = bootstrap.getDeclaredField("INST");
         field.setAccessible(true);
         return (Instrumentation)field.get(null);
      } catch (Throwable t) {
         System.out.println("[Forgotten/inject] нет поля INST у " + bootstrap.getName() + ": " + t);
         return null;
      }
   }

   private static void applyRetransform(Instrumentation inst) {
      if (!inst.isRetransformClassesSupported()) {
         System.out.println("[Forgotten/inject] retransformClasses в этом JVM запрещён: рантайм-хуки только на будущие классы");
         return;
      }

      Set<String> wanted = mixinTargetNames();
      if (wanted.isEmpty()) {
         System.out.println("[Forgotten/inject] refmap пуст/не найден: цели для retransform не собраны");
         return;
      }

      List<Class<?>> loaded = new ArrayList<>();
      for (Class<?> clazz : inst.getAllLoadedClasses()) {
         if (wanted.contains(clazz.getName())) {
            loaded.add(clazz);
         }
      }

      if (loaded.isEmpty()) {
         System.out.println("[Forgotten/inject] ни одна цель ещё не загружена — нечего переприменять");
         return;
      }

      boolean failed = false;
      try {
         inst.retransformClasses(loaded.toArray(new Class<?>[0]));
      } catch (Throwable t) {
         // пакетная перестановка валится целиком при одной ошибке — гоним по одному
         System.out.println("[Forgotten/inject] пакетный retransform упал (" + t + "), повторяю по одному");
         for (Class<?> clazz : loaded) {
            try {
               inst.retransformClasses(clazz);
            } catch (Throwable t2) {
               failed = true;
               System.out.println("[Forgotten/inject] retransform " + clazz.getName() + ": " + t2);
            }
         }
      }

      System.out.println("[Forgotten/inject] retransform прогнан: целей " + loaded.size() + (failed ? ", были ошибки (см. выше)" : ""));
   }

   /** Цели берём из refmap: там же лежит и рантайм-имя (intermediary), и имя дев-маппинга */
   private static Set<String> mixinTargetNames() {
      Set<String> names = new HashSet<>();
      try (InputStream in = MixinHotload.class.getClassLoader().getResourceAsStream(REFMAP)) {
         if (in == null) {
            System.out.println("[Forgotten/inject] " + REFMAP + " не найден в загрузчике");
            return names;
         }

         JsonObject root = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
         JsonObject mappings = root.getAsJsonObject("mappings");
         if (mappings == null) {
            return names;
         }

         mappings.entrySet().forEach(mixinEntry -> {
            mixinEntry.getValue().getAsJsonObject().entrySet().forEach(targetEntry -> {
               Matcher m = DESCRIPTOR.matcher(targetEntry.getValue().getAsString());
               while (m.find()) {
                  String name = m.group(1);
                  if (isSkipped(name)) {
                     continue;
                  }

                  // вложенные классы (class_4597$class_4598) сохраняются целиком — они живые имена
                  names.add(name.replace('/', '.'));
               }
            });
         });
      } catch (Throwable t) {
         System.out.println("[Forgotten/inject] разбор refmap упал: " + t);
      }

      return names;
   }

   private static boolean isSkipped(String name) {
      for (String prefix : SKIP) {
         if (name.startsWith(prefix)) {
            return true;
         }
      }

      return false;
   }
}
