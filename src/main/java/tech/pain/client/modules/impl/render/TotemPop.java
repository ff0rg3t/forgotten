package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.util.math.Vec3d;
import tech.pain.base.events.impl.render.EventRender2D;
import tech.pain.base.events.impl.server.EventPacket;
import tech.pain.base.font.Fonts;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.ColorSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.math.ProjectionUtil;
import tech.pain.utility.render.display.base.BorderRadius;
import tech.pain.utility.render.display.base.CustomDrawContext;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * Тотем спас игрока (статус 35): над ним вспыхивает золотое свечение, разлетаются искры и всплывает надпись.
 */
@ModuleAnnotation(
   name = "TotemPop",
   category = Category.RENDER,
   description = "Золотая вспышка и искры, когда тотем спас игрока"
)
public final class TotemPop extends Module {
   public static final TotemPop INSTANCE = new TotemPop();
   private final ColorSetting color = new ColorSetting("Цвет", new ColorRGBA(255, 200, 80));
   private final NumberSetting life = new NumberSetting("Время жизни (мс)", 900.0F, 300.0F, 2000.0F, 50.0F);
   private final BooleanSetting self = new BooleanSetting("Свой тотем", true);
   private final List<Pop> pops = new CopyOnWriteArrayList<>();

   private TotemPop() {
   }

   @EventTarget
   private void onPacket(EventPacket event) {
      Packet<?> packet = event.getPacket();
      if (!(packet instanceof EntityStatusS2CPacket status) || status.getStatus() != 35) {
         return;
      }

      // пакет приходит из сетевого потока: мир и сущности читаем уже в основном потоке
      mc.execute(() -> {
         if (mc.world == null) {
            return;
         }

         Entity entity = status.getEntity(mc.world);
         if (entity instanceof PlayerEntity player && (player != mc.player || this.self.isEnabled())) {
            // позицию берём сразу: в момент отрисовки игрок мог уже уйти с места
            Vec3d at = new Vec3d(player.getX(), player.getY() + player.getHeight() * 0.6D, player.getZ());
            this.pops.add(new Pop(at, System.currentTimeMillis()));
            if (this.pops.size() > 24) {
               this.pops.remove(0);
            }
         }
      });
   }

   @EventTarget
   public void onRender2D(EventRender2D event) {
      if (this.pops.isEmpty()) {
         return;
      }

      CustomDrawContext ctx = event.getContext();
      MatrixStack m = ctx.getMatrices();
      long now = System.currentTimeMillis();
      float lifeMs = this.life.getCurrent();
      ColorRGBA gold = this.color.getColor();

      for (Pop pop : this.pops) {
         float t = (float)(now - pop.born) / lifeMs;
         if (t >= 1.0F) {
            this.pops.remove(pop);
            continue;
         }

         Vec3d screen = ProjectionUtil.worldSpaceToScreenSpace(pop.pos.add(0.0D, t * 0.5D, 0.0D));
         if (screen.z <= 0.0D || screen.z >= 1.0D) {
            continue;
         }

         float x = (float)screen.x;
         float y = (float)screen.y;
         float ease = 1.0F - (1.0F - t) * (1.0F - t);
         float fade = 1.0F - t;
         // свечение в точке, которое быстро гаснет
         DrawUtil.drawShadow(m, x - 14.0F, y - 14.0F, 28.0F, 28.0F, 16.0F, BorderRadius.all(14.0F), gold.withAlpha(200.0F * fade));
         // искры расходятся кольцом и крутятся
         for (int i = 0; i < 12; ++i) {
            double a = (double)i * Math.PI * 2.0D / 12.0D + (double)t * 2.0D;
            float r = 6.0F + 40.0F * ease;
            float px = x + (float)Math.cos(a) * r;
            float py = y + (float)Math.sin(a) * r * 0.8F;
            float s = 3.0F * fade + 0.5F;
            DrawUtil.drawRoundedRect(m, px - s / 2.0F, py - s / 2.0F, s, s, BorderRadius.all(s / 2.0F), gold.withAlpha(255.0F * fade));
         }

         String text = "TOTEM";
         float ty = y - 18.0F - 16.0F * ease;
         float tw = Fonts.BOLD.getWidth(text, 7.0F);
         ctx.drawText(Fonts.BOLD.getFont(7.0F), text, x - tw / 2.0F, ty, gold.withAlpha(255.0F * fade));
      }
   }

   private static final class Pop {
      final Vec3d pos;
      final long born;

      Pop(Vec3d pos, long born) {
         this.pos = pos;
         this.born = born;
      }
   }
}
