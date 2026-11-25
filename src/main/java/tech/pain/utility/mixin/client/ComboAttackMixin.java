package tech.pain.utility.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import tech.pain.client.modules.impl.combat.Aura;

/**
 * Комбо Aura: после удара со спринтом игра замедляет тебя до 60% и выключает спринт — цель отлетает,
 * ты отстаёшь, и комбо рвётся. С комбо скорость и спринт после удара сохраняются.
 */
@Mixin(PlayerEntity.class)
public abstract class ComboAttackMixin {
   private boolean pain$combo() {
      return (Object)this == MinecraftClient.getInstance().player && Aura.INSTANCE.comboActive();
   }

   @ModifyConstant(method = "attack", constant = @Constant(doubleValue = 0.6), require = 0)
   private double pain$keepSpeed(double original) {
      return this.pain$combo() ? 1.0 : original;
   }

   @WrapWithCondition(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerEntity;setSprinting(Z)V"), require = 0)
   private boolean pain$keepSprint(PlayerEntity player, boolean sprinting) {
      return !this.pain$combo();
   }
}
