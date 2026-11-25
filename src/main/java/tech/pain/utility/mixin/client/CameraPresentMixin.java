package tech.pain.utility.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.tracy.TracyFrameCapturer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import tech.pain.client.modules.impl.render.CameraRecorder;

/** Кадр камеры не выводится на экран, и по нему не двигается точка, откуда слышны звуки. */
@Mixin(MinecraftClient.class)
public abstract class CameraPresentMixin {
   @WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/Framebuffer;draw(II)V"), require = 0)
   private boolean pain$present(Framebuffer framebuffer, int width, int height) {
      return !CameraRecorder.INSTANCE.cameraPass();
   }

   @WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/Window;swapBuffers(Lnet/minecraft/client/util/tracy/TracyFrameCapturer;)V"), require = 0)
   private boolean pain$swap(Window window, TracyFrameCapturer capturer) {
      if (CameraRecorder.INSTANCE.cameraPass()) {
         // кадр не показываем, но клавиатуру и мышь опрашиваем, чтобы управление не запаздывало
         org.lwjgl.glfw.GLFW.glfwPollEvents();
         return false;
      }

      return true;
   }

   @WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sound/SoundManager;updateListenerPosition(Lnet/minecraft/client/render/Camera;)V"), require = 0)
   private boolean pain$listener(SoundManager sounds, Camera camera) {
      return !CameraRecorder.INSTANCE.cameraPass();
   }
}
