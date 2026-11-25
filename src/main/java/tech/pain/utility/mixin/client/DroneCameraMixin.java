package tech.pain.utility.mixin.client;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.pain.client.modules.impl.render.CameraRecorder;

/**
 * Camera: во время записи вид ставится в точку камеры в самом начале обновления камеры и дальше
 * не считается. Раньше это делалось в конце, но другой перехват (NoRender, клип камеры) в виде от
 * третьего лица обрывает обновление раньше — и вид оставался у игрока.
 */
@Mixin(value = Camera.class, priority = 1100)
public abstract class DroneCameraMixin {
   @Shadow
   private boolean ready;
   @Shadow
   private BlockView area;
   @Shadow
   private Entity focusedEntity;
   @Shadow
   private boolean thirdPerson;
   @Shadow
   private float lastTickDelta;

   @Shadow
   protected abstract void setRotation(float yaw, float pitch);

   @Shadow
   protected abstract void setPos(double x, double y, double z);

   @Inject(method = "update", at = @At("HEAD"), cancellable = true)
   private void pain$camera(BlockView area, Entity focused, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
      CameraRecorder camera = CameraRecorder.INSTANCE;
      if (camera.active()) {
         // твой вид до кадра камеры: после снимка он вернётся, чтобы Aura и повороты не увидели чужой угол
         Camera self = (Camera)(Object)this;
         camera.saveView(self.getPos(), self.getYaw(), self.getPitch(), this.thirdPerson);
         this.ready = true;
         this.area = area;
         this.focusedEntity = focused;
         // «вид со стороны»: игра рисует модель персонажа, которого снимает камера
         this.thirdPerson = true;
         this.lastTickDelta = tickDelta;
         Vec3d p = camera.camPos();
         this.setRotation(camera.camYaw(), camera.camPitch());
         this.setPos(p.x, p.y, p.z);
         ci.cancel();
      }
   }
}
