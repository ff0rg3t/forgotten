package tech.pain.client.modules.impl.movement;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import tech.pain.base.events.impl.player.EventUpdate;
import tech.pain.base.events.impl.server.EventPacket;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;

@ModuleAnnotation(
   name = "AntiFlag",
   category = Category.MOVEMENT,
   description = "Не даёт Grim'у откатывать назад: буст глушится до setback'а, а после телепорта темп восстанавливается бхопом без флагов"
)
public class AntiFlag extends Module {
   public static final AntiFlag INSTANCE = new AntiFlag();

   private final BooleanSetting throttle = new BooleanSetting("Троттлинг буста (без setback'ов)", true);
   private final NumberSetting vlRest = new NumberSetting("Отдых буста при VL", 7.0F, 1.0F, 14.0F, 0.5F, () -> this.throttle.isEnabled());
   private final NumberSetting tpPause = new NumberSetting("Пауза буста после телепорта (тики)", 25.0F, 0.0F, 100.0F, 1.0F);
   // зеркало буфера «medium» Grim (флаг +1VL, decay 0.05/тик, setback на 15, алерт на 10)
   private double virtualVL;
   private int afterTeleport;
   private long lastDecayNs;

   private AntiFlag() {
   }

   @Override
   public void onEnable() {
      super.onEnable();
      this.virtualVL = 0.0D;
      this.afterTeleport = 0;
      this.lastDecayNs = 0L;
   }

   @EventTarget
   private void onPacket(EventPacket event) {
      // любой телепорт от сервера — в том числе setback Grim'а: до него и после буст временно закрыт,
      // иначе следующие тики сразу уйдут в каскад флагов
      if (event.isReceive() && event.getPacket() instanceof PlayerPositionLookS2CPacket) {
         this.afterTeleport = (int)this.tpPause.getCurrent();
      }

   }

   @EventTarget
   private void onUpdate(EventUpdate event) {
      if (mc.player == null) {
         return;
      }

      this.decay();
      if (this.afterTeleport > 0) {
         --this.afterTeleport;
      }

   }

   /**
    * Определяет, можно ли встреливать rage-буст этим тиком.
    * Троттлинг не даёт зеркалу VL дойти ни до алертов (10), ни до setback'ов (15) —
    * а без флагов Grim не отправляет телепорты вообще.
    */
   public boolean canBoost() {
      if (!this.isEnabled() && this.virtualVL <= 0.0D) {
         return true;
      }

      this.decay();
      return this.afterTeleport <= 0 && !this.throttle.isEnabled() || this.virtualVL < (double)this.vlRest.getCurrent();
   }

   public void noteBoost() {
      this.decay();
      this.virtualVL += 1.0D;
   }

   /**
    * Decay по таймеру, а не по тикам, — работает и при выключенном модуле,
    * иначе зеркало копится без спада и буст молчит после включения.
    */
   private void decay() {
      long now = System.nanoTime();
      if (this.lastDecayNs > 0L && this.virtualVL > 0.0D) {
         double ticks = (double)(now - this.lastDecayNs) / 5.0E7D;
         this.virtualVL = Math.max(0.0D, this.virtualVL - 0.05D * ticks);
      }

      this.lastDecayNs = now;
   }
}
