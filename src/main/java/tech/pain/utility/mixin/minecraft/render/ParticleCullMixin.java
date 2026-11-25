package tech.pain.utility.mixin.minecraft.render;

import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.pain.client.modules.impl.render.Optim;

@Mixin(BillboardParticle.class)
public class ParticleCullMixin {
   @Inject(
      method = "render(Lnet/minecraft/client/render/VertexConsumer;Lnet/minecraft/client/render/Camera;F)V",
      at = @At("HEAD"),
      cancellable = true,
      require = 0
   )
   private void painOptimCullParticle(VertexConsumer vertexConsumer, Camera camera, float tickDelta, CallbackInfo ci) {
      if (Optim.INSTANCE.shouldCull((net.minecraft.client.particle.Particle)(Object)this)) {
         ci.cancel();
      }
   }
}
