package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import tech.pain.base.events.impl.player.EventUpdate;
import tech.pain.base.events.impl.render.EventRender2D;
import tech.pain.base.font.Font;
import tech.pain.base.font.Fonts;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.math.MathUtil;
import tech.pain.utility.math.ProjectionUtil;
import tech.pain.utility.render.display.base.CustomDrawContext;
import tech.pain.utility.render.display.base.color.ColorRGBA;

/**
 * Цифры урона над существами: по изменению здоровья (вместе с поглощением) число всплывает над головой,
 * делает короткий «хлопок» и гаснет. Крупные удары — ярче. Лечение показывается, если включено.
 */
@ModuleAnnotation(
   name = "DamageNumbers",
   category = Category.RENDER,
   description = "Цифры урона над существами: всплывают, делают хлопок и гаснут"
)
public final class DamageNumbers extends Module {
   public static final DamageNumbers INSTANCE = new DamageNumbers();
   private static final int MAX_ENTRIES = 80;
   private final NumberSetting range = new NumberSetting("Дистанция", 32.0F, 4.0F, 96.0F, 2.0F);
   private final NumberSetting size = new NumberSetting("Размер", 8.0F, 5.0F, 14.0F, 0.5F);
   private final NumberSetting life = new NumberSetting("Время жизни (мс)", 1100.0F, 300.0F, 3000.0F, 50.0F);
   private final BooleanSetting self = new BooleanSetting("Свой урон", true);
   private final BooleanSetting heal = new BooleanSetting("Лечение", false);
   private final BooleanSetting playersOnly = new BooleanSetting("Только игроки", false);
   private final Map<Integer, Float> lastHealth = new HashMap<>();
   private final List<Entry> entries = new ArrayList<>();
   private final Random rnd = new Random();
   private Object lastWorld;

   private DamageNumbers() {
   }

   @EventTarget
   public void onUpdate(EventUpdate event) {
      if (mc.world == null || mc.player == null) {
         this.reset();
         return;
      }

      // смена мира: id сущностей в новом мире могут совпасть со старыми, поэтому память о здоровье сбрасываем
      if (this.lastWorld != mc.world) {
         this.reset();
         this.lastWorld = mc.world;
      }

      double reach = this.range.getCurrent();
      Map<Integer, Float> next = new HashMap<>();

      for (Entity entity : mc.world.getEntities()) {
         if (!(entity instanceof LivingEntity living) || living.isRemoved()) {
            continue;
         }

         if (mc.player.distanceTo(living) > reach) {
            continue;
         }

         float hp = living.getHealth() + living.getAbsorptionAmount();
         next.put(living.getId(), hp);
         Float prev = this.lastHealth.get(living.getId());
         if (prev == null || (this.playersOnly.isEnabled() && !(living instanceof PlayerEntity))) {
            continue;
         }

         float delta = hp - prev;
         if (delta <= -0.05F && living.hurtTime > 0 && (living != mc.player || this.self.isEnabled())) {
            this.spawn(living, delta, true);
         } else if (delta >= 0.05F && this.heal.isEnabled()) {
            this.spawn(living, delta, false);
         }
      }

      this.lastHealth.clear();
      this.lastHealth.putAll(next);
   }

   private void spawn(LivingEntity living, float delta, boolean damage) {
      float amount = Math.abs(delta);
      String text = (damage ? "-" : "+") + format(amount);
      ColorRGBA color = damage ? (amount >= 6.0F ? new ColorRGBA(255, 175, 70) : new ColorRGBA(255, 92, 92)) : new ColorRGBA(120, 235, 140);
      Vec3d feet = MathUtil.interpolate(living);
      Vec3d at = new Vec3d(feet.x + (this.rnd.nextDouble() - 0.5D) * 0.6D, feet.y + living.getHeight() * (0.55D + this.rnd.nextDouble() * 0.25D), feet.z + (this.rnd.nextDouble() - 0.5D) * 0.6D);
      this.entries.add(new Entry(at, text, color, System.currentTimeMillis(), this.rnd.nextBoolean() ? 1.0F : -1.0F));
      if (this.entries.size() > MAX_ENTRIES) {
         this.entries.remove(0);
      }
   }

   private static String format(float value) {
      double rounded = Math.round((double)value * 10.0D) / 10.0D;
      return rounded == Math.floor(rounded) ? String.valueOf((long)rounded) : String.valueOf(rounded);
   }

   @EventTarget
   public void onRender2D(EventRender2D event) {
      if (this.entries.isEmpty() || mc.world == null) {
         return;
      }

      CustomDrawContext ctx = event.getContext();
      MatrixStack m = ctx.getMatrices();
      long now = System.currentTimeMillis();
      float lifeMs = this.life.getCurrent();
      Font font = Fonts.MEDIUM.getFont(this.size.getCurrent());
      Iterator<Entry> it = this.entries.iterator();

      while (it.hasNext()) {
         Entry e = it.next();
         float t = (float)(now - e.born) / lifeMs;
         if (t >= 1.0F) {
            it.remove();
            continue;
         }

         // всплывает быстро, потом замедляется; в начале «хлопок»; в конце гаснет
         float rise = 1.0F - (1.0F - t) * (1.0F - t);
         Vec3d world = e.pos.add(0.0D, rise * 0.9D, 0.0D);
         Vec3d screen = ProjectionUtil.worldSpaceToScreenSpace(world);
         if (screen.z <= 0.0D || screen.z >= 1.0D) {
            continue;
         }

         float pop = 1.0F + 0.4F * (1.0F - MathHelper.clamp(t / 0.15F, 0.0F, 1.0F));
         float alpha = t < 0.7F ? 1.0F : 1.0F - (t - 0.7F) / 0.3F;
         float w = font.width(e.text);
         float cx = (float)screen.x + e.drift * t * 8.0F;
         float cy = (float)screen.y;
         m.push();
         m.translate(cx, cy, 0.0F);
         m.scale(pop, pop, 1.0F);
         m.translate(-cx, -cy, 0.0F);
         float x = cx - w / 2.0F;
         float y = cy - this.size.getCurrent() / 2.0F;
         ctx.drawText(font, e.text, x + 0.6F, y + 0.6F, new ColorRGBA(0, 0, 0, 170.0F * alpha));
         ctx.drawText(font, e.text, x, y, new ColorRGBA(e.color.getRed(), e.color.getGreen(), e.color.getBlue(), 255.0F * alpha));
         m.pop();
      }
   }

   private void reset() {
      this.lastHealth.clear();
      this.entries.clear();
      this.lastWorld = null;
   }

   private static final class Entry {
      final Vec3d pos;
      final String text;
      final ColorRGBA color;
      final long born;
      final float drift;

      Entry(Vec3d pos, String text, ColorRGBA color, long born, float drift) {
         this.pos = pos;
         this.text = text;
         this.color = color;
         this.born = born;
         this.drift = drift;
      }
   }
}
