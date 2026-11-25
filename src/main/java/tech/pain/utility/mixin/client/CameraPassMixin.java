package tech.pain.utility.mixin.client;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.pain.client.modules.impl.render.CameraRecorder;

/** Чередование кадров записи: отметка начала кадра и без руки в кадре камеры. */
@Mixin(GameRenderer.class)
public abstract class CameraPassMixin {
   @Inject(method = "render", at = @At("HEAD"), require = 0)
   private void pain$beginFrame(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
      CameraRecorder.INSTANCE.beginFrame();
   }

   @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true, require = 0)
   private void pain$noHand(Camera camera, float tickDelta, Matrix4f matrix, CallbackInfo ci) {
      if (CameraRecorder.INSTANCE.cameraPass()) {
         ci.cancel();
      }
   }
}
