package tech.pain.client.inject;

/**
 * Запись-класс для MCJL: шим-агент инжекта создаёт его конструктором без аргументов прямо в живой JVM.
 * 1) Поднятие всего клиента через Pain.init() — при обычном запуске init уже вызван Fabric-точкой
 *    onInitializeClient, повторный вызов отсекается гардом initialized — двойной bootstrap не случится.
 * 2) Горячая подгрузка pain.mixins.json + retransform уже загруженных целей — MixinHotload.
 * Поток: агент работает на attach-нити — GL-синглтоны (шейдеры DrawUtil) и любые Minecraft-зависимые
 * синглтоны требуют рендер-поток; MinecraftClient.execute переносит init туда, attach-нить свободна сразу.
 */
public final class InjectEntry {
   public InjectEntry() throws Exception {
      Runnable bootstrap = () -> {
         try {
            tech.pain.Pain.INSTANCE.init();
            MixinHotload.hotload();
         } catch (Throwable t) {
            System.out.println("[Forgotten/inject] bootstrap упал: " + t);
            t.printStackTrace();
         }
      };

      // запуск точкой конструктора допустим только в живом процессе игры
      net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
      if (client == null) {
         throw new IllegalStateException("entry не в Minecraft-процессе: модовый jar для инжекта нуждается в живой игре");
      }

      // 1.21.4: публичного isCallingFromMinecraftThread нет — тут правит зеркальный RenderSystem
      if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
         bootstrap.run();
      } else {
         client.execute(() -> bootstrap.run());
      }
   }
}
