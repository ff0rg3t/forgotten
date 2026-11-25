package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.HashMap;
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
 * Пыль из-под ног при спринте: на земле разрастаются и гаснут бледные облачка, пока игрок бежит.
 */
@ModuleAnnotation(
   name = "SprintDust",
   category = Category.RENDER,
   description = "Облачка пыли из-под ног при спринте на земле"
)
public final class SprintDust extends Module {
   public static final SprintDust INSTANCE = new SprintDust();
   private static final int MAX_CLOUDS = 160;
   private static final int SEGMENTS = 12;
   private final BooleanSetting others = new BooleanSetting("На других игроках", true);
   private final NumberSetting life = new NumberSetting("Время жизни (мс)", 700.0F, 200.0F, 2500.0F, 50.0F);
   private final NumberSetting size = new NumberSetting("Размер", 0.35F, 0.1F, 1.0F, 0.05F);
   private final NumberSetting rate = new NumberSetting("Пауза между облачками (мс)", 90.0F, 30.0F, 300.0F, 10.0F);
   private final NumberSetting range = new NumberSetting("Дистанция", 24.0F, 8.0F, 64.0F, 2.0F);
   private final ColorSetting color = new ColorSetting("Цвет", new ColorRGBA(220, 210, 190));
   private final Map<Integer, Long> lastSpawn = new HashMap<>();
   private final List<Cloud> clouds = new CopyOnWriteArrayList<>();
   private Object lastWorld;

   private SprintDust() {
   }

   @EventTarget
   public void onUpdate(EventUpdate event) {
      if (mc.world == null || mc.player == null) {
         this.clouds.clear();
         this.lastSpawn.clear();
         this.lastWorld = null;
         return;
      }

      if (this.lastWorld != mc.world) {
         this.clouds.clear();
         this.lastSpawn.clear();
         this.lastWorld = mc.world;
      }

      long now = System.currentTimeMillis();
      for (PlayerEntity player : mc.world.getPlayers()) {
         if (player.isSpectator() || !player.isSprinting() || !player.isOnGround()) {
            continue;
         }

         if (player != mc.player && !this.others.isEnabled()) {
            continue;
         }

         if (mc.player.distanceTo(player) > this.range.getCurrent()) {
            continue;
         }

         Long last = this.lastSpawn.get(player.getId());
         if (last != null && now - last < this.rate.getCurrent()) {
            continue;
         }

         this.lastSpawn.put(player.getId(), now);
         // облачко чуть позади ног и с разбросом, чтобы не выглядело как штамп
         double jitter = (Math.random() - 0.5D) * 0.5D;
         this.clouds.add(new Cloud(player.getX() + jitter, player.getY() + 0.02D, player.getZ() - jitter, now));
         if (this.clouds.size() > MAX_CLOUDS) {
            this.clouds.remove(0);
         }
      }

      // рассеявшиеся облачка и давние записи о спавне не копим
      float lifeMs = this.life.getCurrent();
      this.clouds.removeIf(c -> now - c.born > lifeMs);
      this.lastSpawn.entrySet().removeIf(e -> now - e.getValue() > 5000L);
   }

   @EventTarget
   public void onRender3D(EventRender3D event) {
      if (this.clouds.isEmpty() || mc.world == null) {
         return;
      }

      Vec3d cam = mc.gameRenderer.getCamera().getPos();
      Matrix4f mat = event.getMatrix().peek().getPositionMatrix();
      long now = System.currentTimeMillis();
      float lifeMs = this.life.getCurrent();
      float base = this.size.getCurrent();
      int rgb = this.color.getColor().getRGB() & 0xFFFFFF;

      RenderSystem.enableBlend();
      RenderSystem.blendFuncSeparate(770, 1, 0, 1);
      RenderSystem.disableCull();
      RenderSystem.enableDepthTest();
      RenderSystem.depthMask(false);
      RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
      BufferBuilder bb = Tessellator.getInstance().begin(DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

      for (Cloud c : this.clouds) {
         float t = (float)(now - c.born) / lifeMs;
         if (t >= 1.0F) {
            continue;
         }

         // разрастается быстро и замедляется, тает к концу
         float grow = 1.0F - (1.0F - t) * (1.0F - t);
         float r = base * (0.4F + 0.9F * grow);
         float a = 0.35F * (1.0F - t);
         float cx = (float)(c.x - cam.x);
         float cy = (float)(c.y - cam.y);
         float cz = (float)(c.z - cam.z);
         int center = ParticleShapes.withAlpha(rgb, a);
         int edge = ParticleShapes.withAlpha(rgb, 0.0F);

         for (int i = 0; i < SEGMENTS; ++i) {
            float a0 = (float)i / (float)SEGMENTS * 6.2831855F;
            float a1 = (float)(i + 1) / (float)SEGMENTS * 6.2831855F;
            bb.vertex(mat, cx, cy, cz).color(center);
            bb.vertex(mat, cx + MathHelper.cos(a0) * r, cy, cz + MathHelper.sin(a0) * r).color(edge);
            bb.vertex(mat, cx + MathHelper.cos(a1) * r, cy, cz + MathHelper.sin(a1) * r).color(edge);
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

   private static final class Cloud {
      final double x;
      final double y;
      final double z;
      final long born;

      Cloud(double x, double y, double z, long born) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.born = born;
      }
   }
}
