package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat.DrawMode;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import tech.pain.base.events.impl.render.EventRender3D;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.ColorSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.client.modules.impl.combat.Aura;
import tech.pain.utility.math.MathUtil;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.level.ParticleShapes;

/**
 * Кольцо радиуса атаки на земле под ногами. Берёт дистанцию у ауры (или свою), пульсирует;
 * когда цель ауры внутри радиуса — кольцо ярче и становится цветом подсветки.
 */
@ModuleAnnotation(
   name = "AttackRange",
   category = Category.RENDER,
   description = "Кольцо радиуса атаки на земле: видно, когда цель уже в досягаемости"
)
public final class AttackRange extends Module {
   public static final AttackRange INSTANCE = new AttackRange();
   private final BooleanSetting fromAura = new BooleanSetting("Радиус из ауры", true);
   private final NumberSetting radius = new NumberSetting("Радиус", 3.0F, 0.5F, 8.0F, 0.1F, (java.util.function.Supplier<Boolean>)() -> !this.fromAura.isEnabled());
   private final NumberSetting width = new NumberSetting("Толщина", 0.06F, 0.02F, 0.25F, 0.01F);
   private final NumberSetting pulse = new NumberSetting("Сила пульсации", 0.25F, 0.0F, 1.0F, 0.05F);
   private final ColorSetting color = new ColorSetting("Цвет", new ColorRGBA(120, 200, 255));
   private final ColorSetting hit = new ColorSetting("Цвет в досягаемости", new ColorRGBA(255, 90, 90));

   private AttackRange() {
   }

   @EventTarget
   public void onRender3D(EventRender3D event) {
      if (mc.player == null || mc.world == null) {
         return;
      }

      float r = this.fromAura.isEnabled() && Aura.INSTANCE.isEnabled() ? Aura.INSTANCE.attackRange() : this.radius.getCurrent();
      LivingEntity target = Aura.INSTANCE.isEnabled() ? Aura.INSTANCE.visualTarget() : null;
      boolean inReach = target != null && mc.player.distanceTo(target) <= r + target.getWidth() / 2.0F;
      double time = (double)(System.currentTimeMillis() % 100000L) / 1000.0D;
      float wave = 1.0F - this.pulse.getCurrent() * (0.5F + 0.5F * (float)Math.sin(time * 3.5D));
      ColorRGBA base = inReach ? this.hit.getColor() : this.color.getColor();
      int rgb = base.getRGB() & 0xFFFFFF;
      float alpha = (inReach ? 0.95F : 0.6F) * wave;
      float half = this.width.getCurrent() / 2.0F;

      Vec3d cam = mc.gameRenderer.getCamera().getPos();
      Vec3d feet = MathUtil.interpolate(mc.player);
      float ox = (float)(feet.x - cam.x);
      float oy = (float)(feet.y - cam.y) + 0.02F;
      float oz = (float)(feet.z - cam.z);
      Matrix4f mat = event.getMatrix().peek().getPositionMatrix();

      RenderSystem.enableBlend();
      RenderSystem.blendFuncSeparate(770, 1, 0, 1);
      RenderSystem.disableCull();
      RenderSystem.enableDepthTest();
      RenderSystem.depthMask(false);
      RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
      BufferBuilder bb = Tessellator.getInstance().begin(DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

      int steps = 72;
      for (int i = 0; i < steps; ++i) {
         float a0 = (float)i / (float)steps * 6.2831855F;
         float a1 = (float)(i + 1) / (float)steps * 6.2831855F;
         float c0 = MathHelper.cos(a0);
         float s0 = MathHelper.sin(a0);
         float c1 = MathHelper.cos(a1);
         float s1 = MathHelper.sin(a1);
         // полоса: внутренний край прозрачный, внешний — цвет; так кольцо мягкое, а не картонное
         float ri = r - half;
         float ro = r + half;
         int cin = ParticleShapes.withAlpha(rgb, 0.0F);
         int cout = ParticleShapes.withAlpha(rgb, alpha);
         bb.vertex(mat, ox + c0 * ri, oy, oz + s0 * ri).color(cin);
         bb.vertex(mat, ox + c1 * ri, oy, oz + s1 * ri).color(cin);
         bb.vertex(mat, ox + c1 * ro, oy, oz + s1 * ro).color(cout);
         bb.vertex(mat, ox + c0 * ri, oy, oz + s0 * ri).color(cin);
         bb.vertex(mat, ox + c1 * ro, oy, oz + s1 * ro).color(cout);
         bb.vertex(mat, ox + c0 * ro, oy, oz + s0 * ro).color(cout);
      }

      BuiltBuffer built = bb.endNullable();
      if (built != null) {
         BufferRenderer.drawWithGlobalProgram(built);
      }

      RenderSystem.depthMask(true);
      RenderSystem.enableCull();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableBlend();
   }
}
