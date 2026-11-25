package tech.pain.utility.game.player.rotation;

import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext.ShapeType;
import tech.pain.base.events.impl.player.EventLook;
import tech.pain.utility.game.player.RaytracingUtil;

/**
 * Наводка «как человек» для режимов «Человек» у CrystalAura и AnchorAura: модуль раз в тик говорит, куда смотреть,
 * а каждый кадр настоящая камера доводится туда движениями мыши — разгон, торможение у точки, дрожь руки,
 * лёгкий перелёт. Поворот идёт целыми пикселями мыши, поэтому кратен шагу чувствительности.
 */
public final class HumanAim {
   private static final MinecraftClient mc = MinecraftClient.getInstance();
   private final Random rng = new Random();
   private final double[] phases = new double[]{Math.random() * 6.28, Math.random() * 6.28, Math.random() * 6.28, Math.random() * 6.28};
   private volatile Vec3d aim;
   private volatile boolean newMove;
   private Object key;
   private Vec3d offset = Vec3d.ZERO;
   private long lastFrame;
   private float velYaw;
   private float velPitch;
   private float accX;
   private float accY;
   private float osYaw;
   private float osPitch;
   private float gain = 1.0F;

   public void set(Vec3d point) {
      this.aim = point;
   }

   public Vec3d get() {
      return this.aim;
   }

   public void reset() {
      this.aim = null;
      this.key = null;
      this.velYaw = 0.0F;
      this.velPitch = 0.0F;
   }

   /** Случайный сдвиг точки, свой для каждого объекта: смена объекта — новое движение руки. */
   public Vec3d offset(Object key, double spread) {
      if (!key.equals(this.key)) {
         this.key = key;
         this.offset = new Vec3d((this.rng.nextDouble() - 0.5) * 2.0 * spread, (this.rng.nextDouble() - 0.5) * 2.0 * spread, (this.rng.nextDouble() - 0.5) * 2.0 * spread);
         this.newMove = true;
      }

      return this.offset;
   }

   /** Случайная задержка вокруг mean (разброс spread от mean), не короче 40% mean. */
   public long gauss(float mean, float spread) {
      if (mean <= 0.0F) {
         return 0L;
      }

      double v = (double)mean + this.rng.nextGaussian() * (double)(mean * spread);
      return (long)Math.max((double)mean * 0.4, v);
   }

   public static float lookDelta(Vec3d point) {
      Rotation want = RotationUtil.calculateAngle(point);
      return (float)Math.hypot((double)MathHelper.wrapDegrees(want.getYaw() - mc.player.getYaw()), (double)(want.getPitch() - mc.player.getPitch()));
   }

   /** Точку можно прокликнуть прямым лучом из глаз: первым на пути стоит именно этот блок. */
   public static boolean clickable(BlockPos pos, Vec3d point) {
      BlockHitResult hit = RaytracingUtil.raycast(mc.player.getEyePos(), point, ShapeType.OUTLINE);
      return hit != null && hit.getType() == Type.BLOCK && hit.getBlockPos().equals(pos);
   }

   /** Точка на грани блока hit.getBlockPos() со стороны hit.getSide(), чуть внутрь блока, со сдвигом вдоль грани. */
   public static Vec3d facePoint(BlockHitResult hit, Vec3d shift) {
      Vec3d center = Vec3d.ofCenter(hit.getBlockPos());
      Direction side = hit.getSide();
      Vec3d normal = new Vec3d((double)side.getOffsetX(), (double)side.getOffsetY(), (double)side.getOffsetZ());
      Vec3d inPlane = shift.subtract(normal.multiply(shift.dotProduct(normal)));
      return center.add(normal.multiply(0.47)).add(inPlane);
   }

   /**
    * Вызывать из EventLook (MouseMixin, каждый кадр).
    * speed — предел скорости руки (°/с), tremor — сила дрожи, overshoot — перелёт в процентах от угла.
    */
   public void onMouse(EventLook event, boolean active, float speed, float tremor, float overshoot) {
      long nano = System.nanoTime();
      float dt = this.lastFrame == 0L ? 0.016F : MathHelper.clamp((float)(nano - this.lastFrame) / 1.0E9F, 0.001F, 0.05F);
      this.lastFrame = nano;
      Vec3d point = this.aim;
      if (!active || point == null || mc.player == null) {
         this.velYaw = 0.0F;
         this.velPitch = 0.0F;
         return;
      }

      Rotation want = RotationUtil.calculateAngle(point);
      float dy = MathHelper.wrapDegrees(want.getYaw() - mc.player.getYaw());
      float dp = MathHelper.clamp(want.getPitch(), -90.0F, 90.0F) - mc.player.getPitch();
      if (this.newMove) {
         this.newMove = false;
         this.gain = 0.8F + this.rng.nextFloat() * 0.4F;
         float os = overshoot / 100.0F;
         this.osYaw = dy * os * (0.5F + this.rng.nextFloat());
         this.osPitch = dp * os * (0.3F + this.rng.nextFloat() * 0.5F);
      }

      // перелёт гаснет сам: рука сначала проскакивает, потом возвращается
      float decay = (float)Math.pow(0.02, (double)dt);
      this.osYaw *= decay;
      this.osPitch *= decay;
      float ty = dy + this.osYaw;
      float tp = dp + this.osPitch;
      float dist = (float)Math.hypot((double)ty, (double)tp);
      // игрок сам крутит мышь — уступаем ему
      float user = (float)(Math.hypot(event.getYaw(), event.getPitch()) * 0.15 / (double)dt);
      float yield = 1.0F / (1.0F + user / 300.0F);
      float v = dist < 0.35F ? 0.0F : Math.min(speed * this.gain, dist * 9.0F + 6.0F) * yield;
      float tvx = dist > 0.0F ? ty / dist * v : 0.0F;
      float tvy = dist > 0.0F ? tp / dist * v : 0.0F;
      float k = Math.min(1.0F, dt * 16.0F);
      this.velYaw += (tvx - this.velYaw) * k;
      this.velPitch += (tvy - this.velPitch) * k;
      double t = (double)nano / 1.0E9;
      float sp = (float)Math.hypot((double)this.velYaw, (double)this.velPitch);
      float trem = tremor * (4.0F + sp * 0.04F);
      float ny = (float)(Math.sin(t * 9.1 + this.phases[0]) * 0.6 + Math.sin(t * 23.7 + this.phases[1]) * 0.4) * trem;
      float np = (float)(Math.sin(t * 8.3 + this.phases[2]) * 0.6 + Math.sin(t * 19.1 + this.phases[3]) * 0.4) * trem * 0.7F;
      // в пиксели мыши: дробный остаток копится до следующего кадра
      float g = Rotation.gcd();
      this.accX += (this.velYaw + ny) * dt / g;
      this.accY += (this.velPitch + np) * dt / g;
      int px = (int)this.accX;
      int py = (int)this.accY;
      this.accX -= (float)px;
      this.accY -= (float)py;
      if (px != 0 || py != 0) {
         float h = g / 0.15F;
         event.setYaw(event.getYaw() + (double)((float)px * h));
         event.setPitch(event.getPitch() + (double)((float)py * h));
      }
   }
}
