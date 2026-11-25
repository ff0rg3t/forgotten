package tech.pain.utility.mixin.client.render;

import com.darkmagician6.eventapi.EventManager;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import tech.pain.base.events.impl.entity.EventEntityColor;
import tech.pain.utility.interfaces.IMinecraft;

@Mixin({LivingEntityRenderer.class})
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<? super S>> implements IMinecraft {
   @Shadow
   @Nullable
   protected abstract RenderLayer method_24302(LivingEntityRenderState var1, boolean var2, boolean var3, boolean var4);

   @Redirect(
      method = {"render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V"},
      at = @At(
   value = "INVOKE",
   target = "Lnet/minecraft/client/render/entity/LivingEntityRenderer;getRenderLayer(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;ZZZ)Lnet/minecraft/client/render/RenderLayer;"
)
   )
   private RenderLayer renderHook(LivingEntityRenderer instance, LivingEntityRenderState state, boolean showBody, boolean translucent, boolean showOutline) {
      RenderLayer chams = tech.pain.client.modules.impl.render.Chams.INSTANCE.layerFor(state);
      if (chams != null && showBody) {
         return chams;
      }

      if (!translucent && state.width == 0.6F) {
         EventEntityColor event = new EventEntityColor(-1, state);
         EventManager.call(event);
         if (event.isCancelled()) {
            translucent = true;
         }
      }

      return this.method_24302(state, showBody, translucent, showOutline);
   }

   @Redirect(
      method = {"render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V"},
      at = @At(
   value = "INVOKE",
   target = "Lnet/minecraft/client/render/entity/model/EntityModel;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;III)V"
)
   )
   private void renderModelHook(EntityModel<?> instance, MatrixStack matrixStack, VertexConsumer vertexConsumer, int i, int j, int l, @Local(ordinal = 0,argsOnly = true) LivingEntityRenderState renderState) {
      EventEntityColor event = new EventEntityColor(l, renderState);
      EventManager.call(event);
      instance.render(matrixStack, tech.pain.client.modules.impl.render.Chams.INSTANCE.consumerFor(renderState, vertexConsumer), i, j, event.getColor());
   }

   @org.spongepowered.asm.mixin.injection.Inject(
      method = {"render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V"},
      at = {@At("HEAD")}
   )
   private void chamsBegin(LivingEntityRenderState state, MatrixStack matrices, net.minecraft.client.render.VertexConsumerProvider consumers, int light, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
      tech.pain.client.modules.impl.render.Chams.INSTANCE.beginThroughWalls(state, consumers);
   }

   @org.spongepowered.asm.mixin.injection.Inject(
      method = {"render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V"},
      at = {@At("RETURN")}
   )
   private void chamsEnd(LivingEntityRenderState state, MatrixStack matrices, net.minecraft.client.render.VertexConsumerProvider consumers, int light, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
      tech.pain.client.modules.impl.render.Chams.INSTANCE.endThroughWalls(consumers);
   }
}
