package tech.pain.utility.mixin.client;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.pain.client.modules.impl.render.CameraRecorder;

/** Кадр для записи Camera берётся сразу после мира (с шейдерами), до того как поверх нарисуется HUD. */
@Mixin(GameRenderer.class)
public abstract class CameraCaptureMixin {
   @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/GameRenderer;renderWorld(Lnet/minecraft/client/render/RenderTickCounter;)V", shift = Shift.AFTER), require = 0)
   private void pain$capture(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
      CameraRecorder.INSTANCE.capture();
      CameraRecorder.INSTANCE.restoreView();
   }
}
