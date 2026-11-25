package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import tech.pain.base.events.impl.player.EventUpdate;
import tech.pain.base.events.impl.render.EventRender2D;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.ColorSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.render.display.base.BorderRadius;
import tech.pain.utility.render.display.base.CustomDrawContext;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * Дуга у края экрана в ту сторону, откуда по тебе ударили: видно, с какой стороны атакуют, не оборачиваясь.
 * Направление берётся у атакующего или у источника урона; без направления (падение, огонь) дуги нет.
 */
@ModuleAnnotation(
   name = "DamageDirection",
   category = Category.RENDER,
   description = "Красная дуга у края экрана в сторону, откуда по тебе ударили"
)
public final class DamageDirection extends Module {
   public static final DamageDirection INSTANCE = new DamageDirection();
   private final NumberSetting life = new NumberSetting("Время жизни (мс)", 900.0F, 200.0F, 3000.0F, 50.0F);
   private final NumberSetting radius = new NumberSetting("Радиус", 0.36F, 0.2F, 0.5F, 0.01F);
   private final NumberSetting spread = new NumberSetting("Ширина дуги", 0.9F, 0.2F, 1.8F, 0.05F);
   private final ColorSetting color = new ColorSetting("Цвет", new ColorRGBA(255, 60, 60));
   private float lastHealth = -1.0F;
   private double dirX;
   private double dirZ;
   private long hitAt;
   private boolean hasDir;

   private DamageDirection() {
   }

   @EventTarget
   public void onUpdate(EventUpdate event) {
      if (mc.player == null || mc.world == null) {
         this.lastHealth = -1.0F;
         return;
      }

      float hp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
      if (this.lastHealth >= 0.0F && hp < this.lastHealth - 0.05F) {
         this.capture();
      }

      this.lastHealth = hp;
   }

   /** Запоминаем направление на источник удара в момент урона. */
   private void capture() {
      DamageSource source = mc.player.getRecentDamageSource();
      Vec3d from = null;
      if (source != null && source.getPosition() != null) {
         from = source.getPosition();
      } else if (source != null && source.getSource() != null) {
         from = source.getSource().getPos();
      } else {
         LivingEntity attacker = mc.player.getAttacker();
         if (attacker != null) {
            from = attacker.getPos();
         }
      }

      if (from == null) {
         this.hasDir = false;
         return;
      }

      double dx = from.x - mc.player.getX();
      double dz = from.z - mc.player.getZ();
      double len = Math.sqrt(dx * dx + dz * dz);
      if (len < 0.01D) {
         this.hasDir = false;
         return;
      }

      this.dirX = dx / len;
      this.dirZ = dz / len;
      this.hitAt = System.currentTimeMillis();
      this.hasDir = true;
   }

   @EventTarget
   public void onRender2D(EventRender2D event) {
      if (!this.hasDir || mc.player == null) {
         return;
      }

      float t = (float)(System.currentTimeMillis() - this.hitAt) / this.life.getCurrent();
      if (t >= 1.0F) {
         this.hasDir = false;
         return;
      }

      // направление в экранных координатах: вперёд — вверх, вправо — вправо
      double yaw = Math.toRadians(mc.player.getYaw());
      double fx = -Math.sin(yaw);
      double fz = Math.cos(yaw);
      double rx = -fz;
      double rz = fx;
      double sx = this.dirX * rx + this.dirZ * rz;
      double sy = this.dirX * fx + this.dirZ * fz;
      float angle = (float)Math.atan2(-sy, sx);

      CustomDrawContext ctx = event.getContext();
      MatrixStack m = ctx.getMatrices();
      float sw = (float)mc.getWindow().getScaledWidth();
      float sh = (float)mc.getWindow().getScaledHeight();
      float cx = sw / 2.0F;
      float cy = sh / 2.0F;
      float r = Math.min(sw, sh) * this.radius.getCurrent();
      float half = this.spread.getCurrent() / 2.0F;
      float fade = (1.0F - t) * (1.0F - t);
      int segments = 11;
      ColorRGBA base = this.color.getColor();

      for (int i = 0; i < segments; ++i) {
         float u = (float)i / (float)(segments - 1);
         float a = angle - half + u * 2.0F * half;
         // сегменты в середине ярче, края тают
         float edge = 1.0F - Math.abs(u - 0.5F) * 2.0F;
         float alpha = fade * edge * 0.9F;
         if (alpha < 0.01F) {
            continue;
         }

         float px = cx + (float)Math.cos(a) * r;
         float py = cy + (float)Math.sin(a) * r;
         m.push();
         m.translate(px, py, 0.0F);
         m.multiply(RotationAxis.POSITIVE_Z.rotation(a + (float)Math.PI / 2.0F));
         DrawUtil.drawRoundedRect(m, -4.0F, -1.2F, 8.0F, 2.4F, BorderRadius.all(1.2F), base.withAlpha(255.0F * alpha));
         m.pop();
      }
   }
}
