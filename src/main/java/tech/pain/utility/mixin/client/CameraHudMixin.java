package tech.pain.utility.mixin.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.pain.client.modules.impl.render.CameraRecorder;

/** В кадре камеры HUD не нужен: кадр всё равно не выводится на экран. */
@Mixin(InGameHud.class)
public abstract class CameraHudMixin {
   @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
   private void pain$skipHud(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
      if (CameraRecorder.INSTANCE.cameraPass()) {
         ci.cancel();
      }
   }
}
