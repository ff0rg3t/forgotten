package tech.pain.client.modules.impl.render;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.particle.Particle;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import tech.pain.Pain;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.math.ProjectionUtil;

/**
 * Отсекает всё, что не попадает в текущий фрустум камеры: сущности, блок-entity и частицы.
 * Когда сервер проседает ниже порога TPS, дополнительно урезает дальность и эффекты —
 * клиент продолжает рисовать много кадров, даже если мир обновляется редко.
 */
@ModuleAnnotation(
   name = "Optim",
   category = Category.RENDER,
   description = "Рендерит только видимое; при низком TPS дополнительно режет эффекты и дальность"
)
public final class Optim extends Module {
   public static final Optim INSTANCE = new Optim();
   private final BooleanSetting entities = new BooleanSetting("Отсекать сущности", true);
   private final BooleanSetting blockEntities = new BooleanSetting("Отсекать блок-entity", true);
   private final BooleanSetting particles = new BooleanSetting("Отсекать частицы", true);
   private final BooleanSetting clouds = new BooleanSetting("Без облаков", false);
   private final BooleanSetting self = new BooleanSetting("Не трогать себя", true);
   private final NumberSetting padding = new NumberSetting("Запас по краям, блоки", 1.0F, 0.0F, 8.0F, 0.5F);
   private final NumberSetting distance = new NumberSetting("Дальность рендера, 0 = вся", 0.0F, 0.0F, 256.0F, 8.0F);
   private final NumberSetting lagTps = new NumberSetting("Эконом при TPS ниже", 15.0F, 0.0F, 20.0F, 0.5F);
   private final BooleanSetting lagPlayers = new BooleanSetting("При лаге только игроки", true);
   private final BooleanSetting lagParticles = new BooleanSetting("При лаге без частиц", true);
   private final BooleanSetting lagWeather = new BooleanSetting("При лаге без погоды", true);
   private final BooleanSetting lagClouds = new BooleanSetting("При лаге без облаков", true);
   private final BooleanSetting lagDistance = new BooleanSetting("При лаге дальность 48", true);

   private Optim() {
   }

   /** True — сущность вне вида, её рендер можно пропустить. */
   public boolean shouldCull(Entity entity) {
      if (!this.isEnabled() || !this.entities.isEnabled() || entity == null || !this.frustumReady()) {
         return false;
      }

      if (this.self.isEnabled() && entity == mc.player) {
         return false;
      }

      if (this.lagging() && this.lagPlayers.isEnabled() && !(entity instanceof PlayerEntity)) {
         return true;
      }

      if (this.tooFar(entity.getX(), entity.getY(), entity.getZ())) {
         return true;
      }

      Box box = entity.getBoundingBox();
      return box != null && !ProjectionUtil.canSee(box.expand(this.padding.getCurrent()));
   }

   /** Блок-entity (сундуки, таблички, маяки) вне вида тоже не рисуем. */
   public boolean shouldCull(BlockEntity blockEntity) {
      if (!this.isEnabled() || !this.blockEntities.isEnabled() || blockEntity == null || !this.frustumReady()) {
         return false;
      }

      BlockPos pos = blockEntity.getPos();
      if (this.tooFar(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D)) {
         return true;
      }

      return !ProjectionUtil.canSee(new Box(pos).expand(this.padding.getCurrent()));
   }

   /** Обычные частицы за пределами фрустума не рендерятся. */
   public boolean shouldCull(Particle particle) {
      if (!this.isEnabled() || !this.particles.isEnabled() || particle == null || !this.frustumReady()) {
         return false;
      }

      return !ProjectionUtil.canSee(particle.getBoundingBox().expand(this.padding.getCurrent()));
   }

   public boolean shouldHideParticles() {
      return this.isEnabled() && this.lagging() && this.lagParticles.isEnabled();
   }

   public boolean shouldHideWeather() {
      return this.isEnabled() && this.lagging() && this.lagWeather.isEnabled();
   }

   public boolean hideClouds() {
      return this.isEnabled() && (this.clouds.isEnabled() || this.lagging() && this.lagClouds.isEnabled());
   }

   /** Низкий TPS — сервер еле успевает, клиенту нечего рисовать лишнего. */
   public boolean lagging() {
      return this.isEnabled() && Pain.getInstance().getServerHandler().getTPS() < this.lagTps.getCurrent();
   }

   private boolean frustumReady() {
      return mc.worldRenderer != null && mc.worldRenderer.frustum != null;
   }

   private boolean tooFar(double x, double y, double z) {
      float limit = this.distance.getCurrent();
      if (this.lagging() && this.lagDistance.isEnabled()) {
         limit = limit <= 0.0F ? 48.0F : Math.min(limit, 48.0F);
      }

      if (limit <= 0.0F || mc.player == null) {
         return false;
      }

      return mc.player.getPos().distanceTo(new Vec3d(x, y, z)) > (double)limit;
   }
}
