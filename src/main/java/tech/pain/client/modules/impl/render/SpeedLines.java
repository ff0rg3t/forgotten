package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import java.util.Random;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import tech.pain.base.events.impl.render.EventRender2D;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.render.display.base.CustomDrawContext;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * Линии скорости: при быстром беге или полёте по экрану расходятся белые штрихи от центра к краям.
 * Чем быстрее движешься, тем их больше и длиннее; стоишь — их нет.
 */
@ModuleAnnotation(
   name = "SpeedLines",
   category = Category.RENDER,
   description = "Линии скорости по краям экрана при быстром беге и полёте"
)
public final class SpeedLines extends Module {
   public static final SpeedLines INSTANCE = new SpeedLines();
   private static final int MAX_LINES = 60;
   private final NumberSetting from = new NumberSetting("Порог скорости (блоков/тик)", 0.22F, 0.05F, 1.0F, 0.01F);
   private final NumberSetting full = new NumberSetting("Полная скорость (блоков/тик)", 0.5F, 0.1F, 2.0F, 0.01F);
   private final NumberSetting count = new NumberSetting("Количество", 28.0F, 4.0F, 60.0F, 1.0F);
   private final NumberSetting alpha = new NumberSetting("Непрозрачность", 0.35F, 0.05F, 1.0F, 0.05F);
   // прогресс штриха от центра (0) к краю (1); скорость, угол и длина — свои у каждого штриха
   private final float[] progress = new float[MAX_LINES];
   private final float[] speed = new float[MAX_LINES];
   private final float[] angle = new float[MAX_LINES];
   private final float[] length = new float[MAX_LINES];
   private final Random rnd = new Random();
   private float intensity;
   private long lastFrame = System.currentTimeMillis();

   private SpeedLines() {
      for (int i = 0; i < MAX_LINES; ++i) {
         this.respawn(i);
         // при старте штрихи разбросаны по экрану, а не появляются разом у центра
         this.progress[i] = this.rnd.nextFloat();
      }
   }

   /** Новый штрих: случайные угол, длина и скорость, начинает у центра. */
   private void respawn(int i) {
      this.progress[i] = 0.0F;
      this.speed[i] = 0.5F + this.rnd.nextFloat();
      this.angle[i] = this.rnd.nextFloat() * 6.2831855F;
      this.length[i] = 0.5F + this.rnd.nextFloat() * 0.5F;
   }

   @EventTarget
   public void onRender2D(EventRender2D event) {
      if (mc.player == null || mc.world == null || mc.currentScreen != null) {
         this.intensity = 0.0F;
         return;
      }

      // горизонтальная скорость в блоках за тик
      double vx = mc.player.getVelocity().x;
      double vz = mc.player.getVelocity().z;
      float speedNow = (float)Math.sqrt(vx * vx + vz * vz);
      float min = this.from.getCurrent();
      float max = Math.max(min + 0.01F, this.full.getCurrent());
      float target = MathHelper.clamp((speedNow - min) / (max - min), 0.0F, 1.0F);
      long now = System.currentTimeMillis();
      float dt = MathHelper.clamp((float)(now - this.lastFrame) / 1000.0F, 0.0F, 0.1F);
      this.lastFrame = now;
      this.intensity += (target - this.intensity) * Math.min(1.0F, dt * 8.0F);
      if (this.intensity < 0.02F) {
         return;
      }

      CustomDrawContext ctx = event.getContext();
      MatrixStack m = ctx.getMatrices();
      float sw = (float)mc.getWindow().getScaledWidth();
      float sh = (float)mc.getWindow().getScaledHeight();
      float cx = sw / 2.0F;
      float cy = sh / 2.0F;
      float half = (float)Math.sqrt((double)(cx * cx + cy * cy));
      int n = Math.min(MAX_LINES, (int)this.count.getCurrent());
      float baseAlpha = this.alpha.getCurrent() * this.intensity;
      float travel = dt * (0.6F + 1.2F * this.intensity);

      for (int i = 0; i < n; ++i) {
         // штрих уходит от центра; когда доходит до края — рождается новый
         this.progress[i] += travel * this.speed[i];
         if (this.progress[i] >= 1.0F) {
            this.respawn(i);
         }

         float p = this.progress[i];
         float r = half * (0.25F + 0.8F * p);
         float len = half * 0.12F * this.length[i] * (0.5F + this.intensity * 1.5F);
         float a = baseAlpha * p * p;
         if (a < 0.01F) {
            continue;
         }

         m.push();
         m.translate(cx, cy, 0.0F);
         m.multiply(RotationAxis.POSITIVE_Z.rotation(this.angle[i]));
         DrawUtil.drawRect(m, r, -0.5F, len, 1.0F, new ColorRGBA(255, 255, 255, 255.0F * a));
         m.pop();
      }
   }
}
