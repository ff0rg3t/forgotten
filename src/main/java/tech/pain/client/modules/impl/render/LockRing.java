package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;
import tech.pain.base.events.impl.render.EventRender2D;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.ColorSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.client.modules.impl.combat.Aura;
import tech.pain.utility.render.display.base.BorderRadius;
import tech.pain.utility.render.display.base.CustomDrawContext;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * Кольцо вокруг прицела, пока аура держит цель: крутится пунктиром, а когда цель в радиусе атаки — становится
 * ярче и ближе к прицелу.
 */
@ModuleAnnotation(
   name = "LockRing",
   category = Category.RENDER,
   description = "Вращающееся кольцо вокруг прицела, пока аура держит цель"
)
public final class LockRing extends Module {
   public static final LockRing INSTANCE = new LockRing();
   private static final int DASHES = 12;
   private final NumberSetting radius = new NumberSetting("Радиус", 9.0F, 4.0F, 24.0F, 0.5F);
   private final NumberSetting speed = new NumberSetting("Скорость", 1.0F, 0.0F, 4.0F, 0.1F);
   private final ColorSetting color = new ColorSetting("Цвет", new ColorRGBA(255, 255, 255));
   private final ColorSetting inReach = new ColorSetting("Цвет в досягаемости", new ColorRGBA(255, 90, 90));

   private LockRing() {
   }

   @EventTarget
   public void onRender2D(EventRender2D event) {
      if (mc.player == null || !Aura.INSTANCE.isEnabled()) {
         return;
      }

      LivingEntity target = Aura.INSTANCE.visualTarget();
      if (target == null) {
         return;
      }

      boolean reach = mc.player.distanceTo(target) <= Aura.INSTANCE.attackRange() + target.getWidth() / 2.0F;
      CustomDrawContext ctx = event.getContext();
      MatrixStack m = ctx.getMatrices();
      float cx = (float)mc.getWindow().getScaledWidth() / 2.0F;
      float cy = (float)mc.getWindow().getScaledHeight() / 2.0F;
      // в досягаемости кольцо сжимается к прицелу и краснеет
      float r = this.radius.getCurrent() * (reach ? 0.8F : 1.0F);
      float spin = (float)(System.currentTimeMillis() % 100000L) / 1000.0F * this.speed.getCurrent() * 2.0F;
      ColorRGBA base = reach ? this.inReach.getColor() : this.color.getColor();
      float alpha = reach ? 0.95F : 0.55F;

      for (int i = 0; i < DASHES; ++i) {
         float a = spin + (float)i / (float)DASHES * 6.2831855F;
         float px = cx + (float)Math.cos(a) * r;
         float py = cy + (float)Math.sin(a) * r;
         m.push();
         m.translate(px, py, 0.0F);
         m.multiply(RotationAxis.POSITIVE_Z.rotation(a + (float)Math.PI / 2.0F));
         // короткие штрихи по кругу: каждый повёрнут по касательной
         DrawUtil.drawRoundedRect(m, -2.5F, -0.6F, 5.0F, 1.2F, BorderRadius.all(0.6F), base.withAlpha(255.0F * alpha));
         m.pop();
      }
   }
}
