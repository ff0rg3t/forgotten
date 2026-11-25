package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat.DrawMode;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import tech.pain.base.events.impl.player.EventUpdate;
import tech.pain.base.events.impl.render.EventRender3D;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.ColorSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.level.ParticleShapes;

/**
 * Ударная волна при приземлении: если упал с заметной высоты, под ногами расходится светлое кольцо.
 * Сила кольца растёт с высотой падения.
 */
@ModuleAnnotation(
   name = "LandingShock",
   category = Category.RENDER,
   description = "Кольцевая ударная волна под ногами, когда приземлился с высоты"
)
public final class LandingShock extends Module {
   public static final LandingShock INSTANCE = new LandingShock();
   private static final int MAX_RINGS = 40;
   private static final int SEGMENTS = 48;
   private final BooleanSetting others = new BooleanSetting("На других игроках", true);
   private final NumberSetting minDrop = new NumberSetting("Мин. высота (блоки)", 1.5F, 0.5F, 8.0F, 0.1F);
   private final NumberSetting life = new NumberSetting("Время жизни (мс)", 650.0F, 200.0F, 2000.0F, 50.0F);
   private final NumberSetting size = new NumberSetting("Размер", 2.0F, 0.5F, 5.0F, 0.1F);
   private final ColorSetting color = new ColorSetting("Цвет", new ColorRGBA(210, 230, 255));
   private final Map<Integer, Double> peakY = new HashMap<>();
   private final Map<Integer, Boolean> lastGround = new HashMap<>();
   private final List<Ring> rings = new CopyOnWriteArrayList<>();
   private Object lastWorld;

   private LandingShock() {
   }

   @EventTarget
   public void onUpdate(EventUpdate event) {
      if (mc.world == null || mc.player == null) {
         this.reset();
         return;
      }

      if (this.lastWorld != mc.world) {
         this.reset();
         this.lastWorld = mc.world;
      }

      long now = System.currentTimeMillis();
      Set<Integer> present = new HashSet<>();
      for (PlayerEntity player : mc.world.getPlayers()) {
         int id = player.getId();
         present.add(id);
         boolean ground = player.isOnGround();
         Double peak = this.peakY.get(id);
         Boolean wasGround = this.lastGround.get(id);
         // на земле верхняя точка — текущая высота; в воздухе — самая высокая точка с момента отрыва
         if (ground || peak == null) {
            this.peakY.put(id, player.getY());
         } else {
            this.peakY.put(id, Math.max(peak, player.getY()));
         }

         this.lastGround.put(id, ground);
         if (peak == null || wasGround == null || player.isSpectator()) {
            continue;
         }

         if (player != mc.player && !this.others.isEnabled()) {
            continue;
         }

         // приземление: был в воздухе, теперь на земле; высота падения — от самой верхней точки до земли
         if (!wasGround && ground) {
            double drop = peak - player.getY();
            if (drop >= this.minDrop.getCurrent()) {
               float strength = MathHelper.clamp((float)(drop / 6.0D), 0.25F, 1.0F);
               this.rings.add(new Ring(player.getX(), player.getY() + 0.02D, player.getZ(), now, strength));
               if (this.rings.size() > MAX_RINGS) {
                  this.rings.remove(0);
               }
            }
         }
      }

      // игроки, которых уже нет в мире, и отработавшие кольца не копим
      this.peakY.keySet().retainAll(present);
      this.lastGround.keySet().retainAll(present);
      float lifeMs = this.life.getCurrent();
      this.rings.removeIf(r -> now - r.born > lifeMs);
   }

   @EventTarget
   public void onRender3D(EventRender3D event) {
      if (this.rings.isEmpty() || mc.world == null) {
         return;
      }

      Vec3d cam = mc.gameRenderer.getCamera().getPos();
      Matrix4f mat = event.getMatrix().peek().getPositionMatrix();
      long now = System.currentTimeMillis();
      float lifeMs = this.life.getCurrent();
      float maxR = this.size.getCurrent();
      int rgb = this.color.getColor().getRGB() & 0xFFFFFF;
      float half = 0.035F;

      RenderSystem.enableBlend();
      RenderSystem.blendFuncSeparate(770, 1, 0, 1);
      RenderSystem.disableCull();
      RenderSystem.enableDepthTest();
      RenderSystem.depthMask(false);
      RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
      BufferBuilder bb = Tessellator.getInstance().begin(DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

      for (Ring ring : this.rings) {
         float t = (float)(now - ring.born) / lifeMs;
         if (t >= 1.0F) {
            continue;
         }

         // расходится быстро и тормозит; яркость — от силы падения
         float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
         float r = maxR * (0.25F + 0.75F * ease) * (0.6F + 0.4F * ring.strength);
         float alpha = 0.8F * ring.strength * (1.0F - t);
         float ox = (float)(ring.x - cam.x);
         float oy = (float)(ring.y - cam.y);
         float oz = (float)(ring.z - cam.z);
         int cin = ParticleShapes.withAlpha(rgb, 0.0F);
         int cout = ParticleShapes.withAlpha(rgb, 0.0F);
         int cmid = ParticleShapes.withAlpha(rgb, alpha);

         for (int i = 0; i < SEGMENTS; ++i) {
            float a0 = (float)i / (float)SEGMENTS * 6.2831855F;
            float a1 = (float)(i + 1) / (float)SEGMENTS * 6.2831855F;
            float c0 = MathHelper.cos(a0);
            float s0 = MathHelper.sin(a0);
            float c1 = MathHelper.cos(a1);
            float s1 = MathHelper.sin(a1);
            float ri = r - half * 2.0F;
            float rm = r;
            float ro = r + half;
            // три полосы: прозрачная внутрь, яркая кромка, прозрачная наружу
            bb.vertex(mat, ox + c0 * ri, oy, oz + s0 * ri).color(cin);
            bb.vertex(mat, ox + c1 * ri, oy, oz + s1 * ri).color(cin);
            bb.vertex(mat, ox + c1 * rm, oy, oz + s1 * rm).color(cmid);
            bb.vertex(mat, ox + c0 * ri, oy, oz + s0 * ri).color(cin);
            bb.vertex(mat, ox + c1 * rm, oy, oz + s1 * rm).color(cmid);
            bb.vertex(mat, ox + c0 * rm, oy, oz + s0 * rm).color(cmid);
            bb.vertex(mat, ox + c0 * rm, oy, oz + s0 * rm).color(cmid);
            bb.vertex(mat, ox + c1 * rm, oy, oz + s1 * rm).color(cmid);
            bb.vertex(mat, ox + c1 * ro, oy, oz + s1 * ro).color(cout);
            bb.vertex(mat, ox + c0 * rm, oy, oz + s0 * rm).color(cmid);
            bb.vertex(mat, ox + c1 * ro, oy, oz + s1 * ro).color(cout);
            bb.vertex(mat, ox + c0 * ro, oy, oz + s0 * ro).color(cout);
         }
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

   private void reset() {
      this.peakY.clear();
      this.lastGround.clear();
      this.rings.clear();
      this.lastWorld = null;
   }

   private static final class Ring {
      final double x;
      final double y;
      final double z;
      final long born;
      final float strength;

      Ring(double x, double y, double z, long born, float strength) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.born = born;
         this.strength = strength;
      }
   }
}
