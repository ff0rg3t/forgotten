package tech.pain.client.modules.impl.combat;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import tech.pain.base.events.impl.player.EventUpdate;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.component.RotationComponent;
import tech.pain.utility.game.player.PlayerIntersectionUtil;
import tech.pain.utility.game.player.rotation.Rotation;

/**
 * При низком здоровье скрыто смотрит вниз, бросает под себя зелье мгновенного лечения
 * и возвращает слот/предмет на место. На время броска Aura держится, но не выключается.
 */
@ModuleAnnotation(
   name = "AutoPot",
   category = Category.COMBAT,
   description = "Лечится зельем при низком HP, скрыто глядя вниз; Aura на время броска замирает"
)
public final class AutoPot extends Module {
   public static final AutoPot INSTANCE = new AutoPot();
   private final NumberSetting health = new NumberSetting("Лечить при HP ниже", 10.0F, 1.0F, 20.0F, 0.5F);
   private final NumberSetting delay = new NumberSetting("Задержка, тики", 10.0F, 0.0F, 60.0F, 1.0F);
   private final NumberSetting auraPause = new NumberSetting("Пауза Aura, тики", 4.0F, 0.0F, 20.0F, 1.0F);
   private final BooleanSetting fromInventory = new BooleanSetting("Брать из инвентаря", true);
   private int cooldown;

   private AutoPot() {
   }

   @Override
   public void onEnable() {
      super.onEnable();
      this.cooldown = 0;
   }

   @EventTarget
   public void onUpdate(EventUpdate event) {
      if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null || mc.interactionManager == null) {
         return;
      }

      if (mc.currentScreen != null || this.cooldown > 0) {
         if (this.cooldown > 0) {
            --this.cooldown;
         }

         return;
      }

      if (mc.player.getHealth() > this.health.getCurrent()) {
         return;
      }

      int slot = this.findPotion();
      if (slot < 0) {
         return;
      }

      this.throwFrom(slot);
      this.cooldown = (int)this.delay.getCurrent();
   }

   /** Слот хотбара или инвентаря со зельем мгновенного лечения. */
   private int findPotion() {
      int last = this.fromInventory.isEnabled() ? 36 : 9;
      for (int i = 0; i < last; ++i) {
         if (this.isHealing(mc.player.getInventory().getStack(i))) {
            return i;
         }
      }

      return -1;
   }

   private static boolean isHealing(ItemStack stack) {
      if (!stack.isOf(Items.SPLASH_POTION)) {
         return false;
      }

      PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
      if (contents == null) {
         return false;
      }

      for (StatusEffectInstance effect : contents.getEffects()) {
         if (effect.getEffectType() == StatusEffects.INSTANT_HEALTH) {
            return true;
         }
      }

      return false;
   }

   private void throwFrom(int slot) {
      int selected = mc.player.getInventory().selectedSlot;
      int hotbar = slot < 9 ? slot : selected;
      int syncId = mc.player.playerScreenHandler.syncId;
      // зелье из инвентаря меняется местами с предметом в руке, после броска всё возвращается обратно
      if (slot >= 9) {
         mc.interactionManager.clickSlot(syncId, slot, hotbar, SlotActionType.SWAP, mc.player);
      }

      Aura.INSTANCE.pause((long)this.auraPause.getCurrent() * 50L);
      float yaw = mc.player.getYaw();
      RotationComponent.update(new Rotation(yaw, 90.0F), 360.0F, 360.0F, 360.0F, 360.0F, 3, 5, false);
      if (hotbar != selected) {
         mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(hotbar));
      }

      PlayerIntersectionUtil.sendSequencedPacket(seq -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, seq, yaw, 90.0F));
      mc.player.swingHand(Hand.MAIN_HAND);
      if (hotbar != selected) {
         mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(selected));
      }

      if (slot >= 9) {
         mc.interactionManager.clickSlot(syncId, slot, hotbar, SlotActionType.SWAP, mc.player);
         mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(syncId));
      }
   }
}
