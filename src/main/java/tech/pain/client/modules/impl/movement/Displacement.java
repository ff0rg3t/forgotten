package tech.pain.client.modules.impl.movement;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import tech.pain.base.events.impl.player.EventUpdate;
import tech.pain.base.events.impl.server.EventPacket;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Displacement — отдача (knockback) применяется позже, чем пришла с сервера.
 * Grim заворачивает velocity между двумя транзакциями: пока сервер не увидел ответ второй,
 * наказывать не за что (только «bread1» — взять/не взять KB — обе возможности легальны).
 * Окно легального сдвига = RTT/ping, поэтому задержка ограничивается пингом.
 */
@ModuleAnnotation(
   name = "Displacement",
   category = Category.MOVEMENT,
   description = "Откладывает применение отдачи на несколько тиков в легальном окне Grim'а (bread1→bread2)"
)
public class Displacement extends Module {
   public static final Displacement INSTANCE = new Displacement();

   private final NumberSetting delay = new NumberSetting("Задержка (тики)", 2.0F, 0.0F, 6.0F, 1.0F);
   private final BooleanSetting pingGuard = new BooleanSetting("Учитывать пинг", true);
   private final BooleanSetting jitter = new BooleanSetting("Неровный сдвиг", true);
   private final BooleanSetting flushOnTeleport = new BooleanSetting("Сбрасывать при телепорте", true);

   private static final class Queued {
      final EntityVelocityUpdateS2CPacket packet;
      final int dueTick;

      Queued(EntityVelocityUpdateS2CPacket packet, int dueTick) {
         this.packet = packet;
         this.dueTick = dueTick;
      }

      EntityVelocityUpdateS2CPacket packet() {
         return this.packet;
      }

      int dueTick() {
         return this.dueTick;
      }
   }

   private final Deque<Queued> queue = new ArrayDeque<>();
   private int tick;

   private Displacement() {
   }

   @Override
   public void onEnable() {
      super.onEnable();
      this.queue.clear();
      this.tick = 0;
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.flush(true);
   }

   @EventTarget
   private void onPacket(EventPacket event) {
      if (!event.isReceive() || event.isCancelled()) {
         return;
      }

      // setback Grim'а или любой телепорт: KB за окном уже нет смысла держать — улетаем сразу
      if (event.getPacket() instanceof PlayerPositionLookS2CPacket) {
         if (this.flushOnTeleport.isEnabled()) {
            this.flush(true);
         }

         return;
      }

      if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket v) {
         if (v.getEntityId() != mc.player.getId() || mc.player.isGliding()) {
            return;
         }

         int want = this.maxDelay();
         if (want <= 0 || !this.queue.isEmpty()) {
            // окно пустое или другой KB уже ждёт — не рискуем очередью, пусть применяется сразу
            return;
         }

         int shift = want;
         if (this.jitter.isEnabled()) {
            shift = Math.max(1, want - 1) + ThreadLocalRandom.current().nextInt(2);
         }

         this.queue.add(new Queued(v, this.tick + Math.min(want, shift)));
         event.setCancelled(true);
      }

   }

   @EventTarget
   private void onUpdate(EventUpdate event) {
      if (mc.player == null) {
         return;
      }

      ++this.tick;
      Queued head = this.queue.peek();
      if (head != null && this.tick >= head.dueTick()) {
         this.queue.poll();
         // применяем сам пакет: ванильный обработчик сам сделает всю математику отдачи
         try {
            head.packet().apply((ClientPlayPacketListener)mc.getNetworkHandler());
         } catch (Exception e) {
         }

      }

   }

   /**
    * Легальное окно: Grim начинает требовать KB сразу после того, как сервер обработал ответ
    * транзакции второго «хлеба» — то есть через полный RTT. Задержка не длиннее RTT в тиках.
    */
   private int maxDelay() {
      int want = (int)this.delay.getCurrent();
      if (!this.pingGuard.isEnabled() || mc.getNetworkHandler() == null) {
         return want;
      }

      PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
      int ping = entry != null ? entry.getLatency() : 100;
      int cap = Math.max(0, ping / 50 - 1);
      return Math.min(want, Math.max(1, cap));
   }

   private void flush(boolean instant) {
      while (!this.queue.isEmpty()) {
         Queued q = this.queue.poll();
         if (instant) {
            try {
               q.packet().apply((ClientPlayPacketListener)mc.getNetworkHandler());
            } catch (Exception e) {
            }
         }
      }

      this.tick = 0;
   }
}
