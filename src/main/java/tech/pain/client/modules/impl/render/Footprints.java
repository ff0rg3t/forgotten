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
 * Следы на земле: при ходьбе за игроком остаются отпечатки ступней, левая и правая поочерёдно,
 * по направлению взгляда. Затухают за пару секунд.
 */
@ModuleAnnotation(
   name = "Footprints",
   category = Category.RENDER,
   description = "Отпечатки ступней на земле за игроками: затухают за пару секунд"
)
public final class Footprints extends Module {
   public static final Footprints INSTANCE = new Footprints();
   private static final int MAX_PRINTS = 240;
   private static final float STRIDE = 0.62F;
   private static final int SEGMENTS = 14;
   private final BooleanSetting others = new BooleanSetting("На других игроках", false);
   private final NumberSetting life = new NumberSetting("Время жизни (мс)", 2500.0F, 500.0F, 8000.0F, 100.0F);
   private final NumberSetting size = new NumberSetting("Размер", 0.2F, 0.1F, 0.4F, 0.01F);
   private final NumberSetting range = new NumberSetting("Дистанция", 32.0F, 8.0F, 96.0F, 2.0F);
   private final ColorSetting color = new ColorSetting("Цвет", new ColorRGBA(210, 225, 255));
   private final Map<Integer, Track> tracks = new HashMap<>();
   private final List<Print> prints = new CopyOnWriteArrayList<>();
   private Object lastWorld;

   private Footprints() {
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
         present.add(player.getId());
         if (player.isSpectator() || !player.isOnGround() || player.isInvisible()) {
            this.tracks.remove(player.getId());
            continue;
         }

         if (player != mc.player && !this.others.isEnabled()) {
            continue;
         }

         if (mc.player.distanceTo(player) > this.range.getCurrent()) {
            this.tracks.remove(player.getId());
            continue;
         }

         Track t = this.tracks.computeIfAbsent(player.getId(), id -> new Track(player.getX(), player.getZ()));
         double dx = player.getX() - t.x;
         double dz = player.getZ() - t.z;
         t.walked += (float)Math.sqrt(dx * dx + dz * dz);
         t.x = player.getX();
         t.z = player.getZ();
         if (t.walked >= STRIDE) {
            t.walked = 0.0F;
            t.side = -t.side;
            // отпечаток смещён к той ступне, которая сейчас на земле
            this.prints.add(new Print(player.getX(), player.getY(), player.getZ(), player.getYaw(), t.side, now));
            if (this.prints.size() > MAX_PRINTS) {
               this.prints.remove(0);
            }
         }
      }

      // записи ушедших игроков и отработавшие следы не копим
      this.tracks.keySet().retainAll(present);
      float lifeMs = this.life.getCurrent();
      this.prints.removeIf(p -> now - p.born > lifeMs);
   }

   @EventTarget
   public void onRender3D(EventRender3D event) {
      if (this.prints.isEmpty() || mc.world == null) {
         return;
      }

      Vec3d cam = mc.gameRenderer.getCamera().getPos();
      Matrix4f mat = event.getMatrix().peek().getPositionMatrix();
      long now = System.currentTimeMillis();
      float lifeMs = this.life.getCurrent();
      float rx = this.size.getCurrent() * 0.5F;
      float rz = this.size.getCurrent() * 0.28F;
      int rgb = this.color.getColor().getRGB() & 0xFFFFFF;

      RenderSystem.enableBlend();
      RenderSystem.blendFuncSeparate(770, 1, 0, 1);
      RenderSystem.disableCull();
      RenderSystem.enableDepthTest();
      RenderSystem.depthMask(false);
      RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
      BufferBuilder bb = Tessellator.getInstance().begin(DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

      for (Print p : this.prints) {
         float t = (float)(now - p.born) / lifeMs;
         if (t >= 1.0F) {
            continue;
         }

         float a = 0.55F * (1.0F - t) * (1.0F - t);
         // вперёд — по взгляду, вбок — к ступне (правая или левая)
         float fx = (float)(-Math.sin(Math.toRadians(p.yaw)));
         float fz = (float)Math.cos(Math.toRadians(p.yaw));
         float sx = -fz;
         float sz = fx;
         float off = 0.11F * p.side;
         float cx = (float)(p.x - cam.x) + sx * off;
         float cy = (float)(p.y - cam.y) + 0.015F;
         float cz = (float)(p.z - cam.z) + sz * off;
         int center = ParticleShapes.withAlpha(rgb, a);
         int edge = ParticleShapes.withAlpha(rgb, 0.0F);

         for (int i = 0; i < SEGMENTS; ++i) {
            float a0 = (float)i / (float)SEGMENTS * 6.2831855F;
            float a1 = (float)(i + 1) / (float)SEGMENTS * 6.2831855F;
            // длинная ось rx — вдоль шага, короткая rz — поперёк
            float e0x = MathHelper.cos(a0) * rx;
            float e0z = MathHelper.sin(a0) * rz;
            float e1x = MathHelper.cos(a1) * rx;
            float e1z = MathHelper.sin(a1) * rz;
            float p0x = cx + fx * e0x + sx * e0z;
            float p0z = cz + fz * e0x + sz * e0z;
            float p1x = cx + fx * e1x + sx * e1z;
            float p1z = cz + fz * e1x + sz * e1z;
            bb.vertex(mat, cx, cy, cz).color(center);
            bb.vertex(mat, p0x, cy, p0z).color(edge);
            bb.vertex(mat, p1x, cy, p1z).color(edge);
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
      this.tracks.clear();
      this.prints.clear();
      this.lastWorld = null;
   }

   private static final class Track {
      double x;
      double z;
      float walked;
      float side = 1.0F;

      Track(double x, double z) {
         this.x = x;
         this.z = z;
      }
   }

   private static final class Print {
      final double x;
      final double y;
      final double z;
      final float yaw;
      final float side;
      final long born;

      Print(double x, double y, double z, float yaw, float side, long born) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.yaw = yaw;
         this.side = side;
         this.born = born;
      }
   }
}
