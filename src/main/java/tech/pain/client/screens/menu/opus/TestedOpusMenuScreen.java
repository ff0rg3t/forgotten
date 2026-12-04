package tech.pain.client.screens.menu.opus;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector2f;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import tech.pain.Pain;
import tech.pain.base.font.Font;
import tech.pain.base.font.Fonts;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.setting.Setting;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.ButtonSetting;
import tech.pain.client.modules.api.setting.impl.ColorSetting;
import tech.pain.client.modules.api.setting.impl.KeySetting;
import tech.pain.client.modules.api.setting.impl.ModeSetting;
import tech.pain.client.modules.api.setting.impl.MultiBooleanSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.client.modules.api.setting.impl.StringSetting;
import tech.pain.client.modules.impl.render.Menu;
import tech.pain.client.screens.menu.MenuScreen;
import tech.pain.utility.game.player.PlayerInventoryComponent;
import tech.pain.utility.render.display.Keyboard;
import tech.pain.utility.render.display.base.BorderRadius;
import tech.pain.utility.render.display.base.CustomDrawContext;
import tech.pain.utility.render.display.base.Gradient;
import tech.pain.utility.render.display.base.GuiUtil;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * Клик-гуи «Tested Opus» — космос.
 *
 * Фон: живое звёздное небо с параллаксом за мышью, туманности, падающие звёзды и «прыжок в гиперпространство»
 * при открытии. Окно одно, по центру, его можно таскать за верхнюю панель:
 *  - слева «планеты» — категории, у выбранной крутится спутник;
 *  - в центре карточки модулей: ЛКМ — вкл/выкл, ПКМ — открыть настройки, СКМ — бинд;
 *  - справа «орбита» выбранного модуля — все его настройки;
 *  - сверху поиск по всем модулям (можно просто начать печатать).
 */
public class TestedOpusMenuScreen extends MenuScreen {
   private static final float SCALE = 2.0F;
   private static final float SIDEBAR_W = 104.0F;
   private static final float ORBIT_W = 150.0F;
   private static final float TOP_H = 30.0F;
   private static final float FOOT_H = 16.0F;
   private static final float CARD_H = 25.0F;
   private static final float CARD_GAP = 4.0F;
   private static final float CAT_H = 20.0F;

   // палитра космоса
   private static final ColorRGBA VIOLET = new ColorRGBA(132, 94, 255);
   private static final ColorRGBA CYAN = new ColorRGBA(72, 214, 255);
   private static final ColorRGBA PINK = new ColorRGBA(255, 92, 196);
   private static final ColorRGBA TEXT = new ColorRGBA(236, 238, 255);
   private static final ColorRGBA DIM = new ColorRGBA(138, 144, 184);
   private static final ColorRGBA DEEP = new ColorRGBA(9, 10, 28);

   private static final int STAR_COUNT = 150;
   private static final float[][] STARS = new float[STAR_COUNT][];

   static {
      Random random = new Random(0x0B05L);
      for (int i = 0; i < STAR_COUNT; ++i) {
         // x, y (0..1), размер, фаза мерцания, скорость мерцания, глубина (для параллакса), оттенок
         STARS[i] = new float[]{
            random.nextFloat(), random.nextFloat(), 0.5F + random.nextFloat() * random.nextFloat() * 1.8F,
            random.nextFloat() * 6.2831855F, 0.6F + random.nextFloat() * 2.2F, 0.2F + random.nextFloat() * 0.8F, random.nextFloat()
         };
      }
   }

   // окно запоминает место и выбранную категорию между открытиями
   private static float winX = Float.NaN;
   private static float winY = Float.NaN;
   private static Category category = Category.COMBAT;

   private final Map<Object, Float> anim = new HashMap<>();
   private final Map<String, Float> scroll = new HashMap<>();
   private final Set<ColorSetting> openColors = new HashSet<>();
   private final List<Hit> hits = new ArrayList<>();
   private float mouseX;
   private float mouseY;
   private long openedAt = System.currentTimeMillis();
   private boolean dragging;
   private float dragDX;
   private float dragDY;
   private Module selected;
   private Module hovered;
   private Module lastTooltip;
   private NumberSetting slider;
   private float sliderX;
   private float sliderW;
   private ColorSetting hueDrag;
   private float hueX;
   private float hueW;
   private Module bindingModule;
   private KeySetting bindingKey;
   private StringSetting editing;
   private boolean searchFocus;
   private String query = "";

   public TestedOpusMenuScreen() {
   }

   public void reopen() {
      this.openedAt = System.currentTimeMillis();
      this.needToClose = false;
   }

   @Override
   protected void init() {
      this.openedAt = System.currentTimeMillis();
   }

   private static void setScale(double scale) {
      net.minecraft.client.util.Window w = mc.getWindow();
      w.scaleFactor = scale;
      int i = (int)((double)w.framebufferWidth / scale);
      w.scaledWidth = (double)w.framebufferWidth / scale > (double)i ? i + 1 : i;
      int j = (int)((double)w.framebufferHeight / scale);
      w.scaledHeight = (double)w.framebufferHeight / scale > (double)j ? j + 1 : j;
   }

   @Override
   public void render(DrawContext context, int mx, int my, float delta) {
      double saved = mc.getWindow().getScaleFactor();
      setScale(SCALE);
      Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
      RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0F, (float)mc.getWindow().getScaledWidth(), (float)mc.getWindow().getScaledHeight(), 0.0F, 1000.0F, 21000.0F), ProjectionType.ORTHOGRAPHIC);

      try {
         this.draw(context instanceof CustomDrawContext c ? c : CustomDrawContext.of(context));
      } catch (Exception e) {
         e.printStackTrace();
      } finally {
         context.draw();
         setScale(saved);
         RenderSystem.setProjectionMatrix(savedProjection, ProjectionType.ORTHOGRAPHIC);
      }
   }

   @Override
   public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
   }

   private float smooth(Object key, float target, float speed) {
      float v = this.anim.getOrDefault(key, target);
      v += (target - v) * speed;
      if (Math.abs(target - v) < 0.002F) {
         v = target;
      }

      this.anim.put(key, v);
      return v;
   }

   private static ColorRGBA col(ColorRGBA c, float alpha) {
      return c.withAlpha(MathHelper.clamp(alpha, 0.0F, 255.0F));
   }

   /** Цвет «планеты» категории. */
   private static ColorRGBA planetColor(Category cat) {
      return switch (cat) {
         case COMBAT -> new ColorRGBA(255, 98, 120);
         case MOVEMENT -> new ColorRGBA(72, 214, 255);
         case PLAYER -> new ColorRGBA(120, 255, 190);
         case RENDER -> new ColorRGBA(160, 110, 255);
         case MISC -> new ColorRGBA(255, 196, 92);
          default -> new ColorRGBA(200, 200, 230);
      };
   }

   private void draw(CustomDrawContext ctx) {
      MatrixStack m = ctx.getMatrices();
      Vector2f mouse = GuiUtil.getMouse(SCALE);
      this.mouseX = mouse.getX();
      this.mouseY = mouse.getY();
      this.hits.clear();
      this.hovered = null;
      if (!this.searchFocus && this.editing == null) {
         PlayerInventoryComponent.updateMoveKeys();
      }

      float sw = (float)mc.getWindow().getScaledWidth();
      float sh = (float)mc.getWindow().getScaledHeight();
      float time = (float)(System.currentTimeMillis() % 3600000L) / 1000.0F;
      float open = MathHelper.clamp((float)(System.currentTimeMillis() - this.openedAt) / 420.0F, 0.0F, 1.0F);
      float ease = 1.0F - (1.0F - open) * (1.0F - open) * (1.0F - open);
      this.drawSpace(m, sw, sh, time, ease);
      float w = Math.min(500.0F, sw - 16.0F);
      float h = Math.min(290.0F, sh - 24.0F);
      if (Float.isNaN(winX)) {
         winX = (sw - w) / 2.0F;
         winY = (sh - h) / 2.0F;
      }

      if (this.dragging) {
         winX = this.mouseX - this.dragDX;
         winY = this.mouseY - this.dragDY;
      }

      winX = MathHelper.clamp(winX, 0.0F, Math.max(0.0F, sw - w));
      winY = MathHelper.clamp(winY, 0.0F, Math.max(0.0F, sh - h));
      float x = winX;
      float y = winY + (1.0F - ease) * 12.0F;
      this.drawWindow(ctx, m, x, y, w, h, time, ease);
   }

   // ───────────────────────────── космос на фоне ─────────────────────────────

   private void drawSpace(MatrixStack m, float sw, float sh, float time, float a) {
      DrawUtil.drawBlur(m, 0.0F, 0.0F, sw, sh, 5.0F * a, BorderRadius.ZERO, new ColorRGBA(255, 255, 255, 255.0F * a));
      ColorRGBA top = new ColorRGBA(4, 5, 18, 205.0F * a);
      ColorRGBA bottom = new ColorRGBA(16, 7, 34, 215.0F * a);
      DrawUtil.drawRoundedRect(m, 0.0F, 0.0F, sw, sh, BorderRadius.ZERO, Gradient.of(top, bottom, top.mix(bottom, 0.4F), bottom));
      // туманности медленно дрейфуют
      this.nebula(m, sw * 0.22F + MathHelper.sin(time * 0.11F) * 30.0F, sh * 0.3F + MathHelper.cos(time * 0.09F) * 20.0F, 260.0F, 170.0F, col(VIOLET, 46.0F * a));
      this.nebula(m, sw * 0.78F + MathHelper.cos(time * 0.08F) * 34.0F, sh * 0.68F + MathHelper.sin(time * 0.1F) * 22.0F, 280.0F, 180.0F, col(CYAN, 30.0F * a));
      this.nebula(m, sw * 0.6F + MathHelper.sin(time * 0.06F) * 40.0F, sh * 0.15F, 200.0F, 120.0F, col(PINK, 24.0F * a));
      float px = (this.mouseX / Math.max(1.0F, sw) - 0.5F) * 18.0F;
      float py = (this.mouseY / Math.max(1.0F, sh) - 0.5F) * 12.0F;
      float cx = sw / 2.0F;
      float cy = sh / 2.0F;
      float warp = 1.0F - a;

      for (float[] s : STARS) {
         float sx = s[0] * sw - px * s[5];
         float sy = s[1] * sh - py * s[5];
         float twinkle = 0.55F + 0.45F * MathHelper.sin(time * s[4] + s[3]);
         ColorRGBA tint = new ColorRGBA(255, 255, 255).mix(s[6] > 0.5F ? CYAN : PINK, 0.25F * s[6]);
         float alpha = (90.0F + 165.0F * twinkle) * a;
         if (warp > 0.02F) {
            // прыжок в гиперпространство: звёзды вытягиваются в лучи от центра
            float dx = sx - cx;
            float dy = sy - cy;
            DrawUtil.drawLine(m, new Vec2f(sx, sy), new Vec2f(sx - dx * warp * 0.35F, sy - dy * warp * 0.35F), col(tint, 200.0F * warp));
         }

         float size = s[2];
         if (size > 1.5F) {
            DrawUtil.drawShadow(m, sx - size, sy - size, size * 2.0F, size * 2.0F, 6.0F, BorderRadius.all(size), col(tint, alpha * 0.35F));
         }

         DrawUtil.drawRoundedRect(m, sx - size / 2.0F, sy - size / 2.0F, size, size, BorderRadius.all(size / 2.0F), col(tint, alpha));
      }

      this.shootingStar(m, sw, sh, time, a, 0);
      this.shootingStar(m, sw, sh, time + 2.3F, a, 1);
   }

   private void nebula(MatrixStack m, float cx, float cy, float w, float h, ColorRGBA color) {
      DrawUtil.drawShadow(m, cx - w / 2.0F, cy - h / 2.0F, w, h, 90.0F, BorderRadius.all(Math.min(w, h) / 2.0F), color);
   }

   private void shootingStar(MatrixStack m, float sw, float sh, float time, float a, int seed) {
      float period = 5.5F;
      int bucket = (int)(time / period);
      float local = (time - (float)bucket * period) / 1.1F;
      if (local > 1.0F) {
         return;
      }

      Random r = new Random((long)bucket * 31L + (long)seed * 7919L);
      float sx = sw * (0.35F + r.nextFloat() * 0.65F);
      float sy = sh * r.nextFloat() * 0.45F;
      float len = 90.0F + r.nextFloat() * 70.0F;
      float dx = -0.88F;
      float dy = 0.47F;
      float headX = sx + dx * len * local * 2.2F;
      float headY = sy + dy * len * local * 2.2F;
      float fade = MathHelper.sin(local * (float)Math.PI) * a;
      int seg = 12;

      for (int i = 0; i < seg; ++i) {
         float t0 = (float)i / (float)seg;
         float t1 = (float)(i + 1) / (float)seg;
         Vec2f p0 = new Vec2f(headX - dx * len * 0.5F * t0, headY - dy * len * 0.5F * t0);
         Vec2f p1 = new Vec2f(headX - dx * len * 0.5F * t1, headY - dy * len * 0.5F * t1);
         DrawUtil.drawLine(m, p0, p1, new ColorRGBA(255, 255, 255).mix(CYAN, t0).withAlpha(230.0F * fade * (1.0F - t0)));
      }

      DrawUtil.drawShadow(m, headX - 3.0F, headY - 3.0F, 6.0F, 6.0F, 8.0F, BorderRadius.all(3.0F), col(CYAN, 200.0F * fade));
      DrawUtil.drawRoundedRect(m, headX - 1.2F, headY - 1.2F, 2.4F, 2.4F, BorderRadius.all(1.2F), col(new ColorRGBA(255, 255, 255), 255.0F * fade));
   }

   // ───────────────────────────── окно ─────────────────────────────

   private void drawWindow(CustomDrawContext ctx, MatrixStack m, float x, float y, float w, float h, float time, float a) {
      BorderRadius radius = BorderRadius.all(8.0F);
      float pulse = 0.5F + 0.5F * MathHelper.sin(time * 1.4F);
      DrawUtil.drawShadow(m, x - 4.0F, y - 2.0F, w + 8.0F, h + 8.0F, 40.0F, radius, col(VIOLET, (50.0F + 25.0F * pulse) * a));
      DrawUtil.drawShadow(m, x, y + 4.0F, w, h, 18.0F, radius, new ColorRGBA(0, 0, 0, 150.0F * a));
      DrawUtil.drawBlur(m, x, y, w, h, 16.0F, radius, new ColorRGBA(255, 255, 255, 255.0F * a));
      ColorRGBA tl = new ColorRGBA(14, 14, 40, 225.0F * a);
      ColorRGBA br = new ColorRGBA(8, 9, 26, 235.0F * a);
      DrawUtil.drawRoundedRect(m, x, y, w, h, radius, Gradient.of(tl, br, tl.mix(br, 0.5F), br));
      // сайдбар
      DrawUtil.drawRoundedRect(m, x, y, SIDEBAR_W, h, BorderRadius.left(8.0F, 8.0F), new ColorRGBA(5, 6, 20, 150.0F * a));
      DrawUtil.drawRect(m, x + SIDEBAR_W, y + 8.0F, 0.6F, h - 16.0F, new ColorRGBA(255, 255, 255, 14.0F * a));
      // орбита (настройки)
      float orbitX = x + w - ORBIT_W;
      DrawUtil.drawRoundedRect(m, orbitX, y, ORBIT_W, h, BorderRadius.right(8.0F, 8.0F), new ColorRGBA(5, 6, 20, 110.0F * a));
      DrawUtil.drawRect(m, orbitX, y + 8.0F, 0.6F, h - 16.0F, new ColorRGBA(255, 255, 255, 14.0F * a));
      // переливающаяся рамка
      DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.6F, radius, col(VIOLET.mix(CYAN, pulse), 110.0F * a));
      this.hits.add(new Hit(x, y, w, h, null, null, null));
      this.drawSidebar(ctx, m, x, y, h, time, a);
      float contentX = x + SIDEBAR_W;
      float contentW = w - SIDEBAR_W - ORBIT_W;
      this.drawTopBar(ctx, m, contentX, y, contentW, a);
      this.drawModules(ctx, m, contentX, y + TOP_H, contentW, h - TOP_H - FOOT_H, time, a);
      this.drawFooter(ctx, m, contentX, y + h - FOOT_H, contentW, a);
      this.drawOrbit(ctx, m, orbitX, y, ORBIT_W, h, time, a);
   }

   private void drawSidebar(CustomDrawContext ctx, MatrixStack m, float x, float y, float h, float time, float a) {
      // логотип: планета с кольцом
      float px = x + 18.0F;
      float py = y + 17.0F;
      DrawUtil.drawShadow(m, px - 7.0F, py - 7.0F, 14.0F, 14.0F, 10.0F, BorderRadius.all(7.0F), col(VIOLET, 150.0F * a));
      DrawUtil.drawRoundedRect(m, px - 6.0F, py - 6.0F, 12.0F, 12.0F, BorderRadius.all(6.0F), Gradient.of(col(CYAN, 255.0F * a), col(VIOLET, 255.0F * a), col(PINK, 255.0F * a), col(VIOLET, 255.0F * a)));
      DrawUtil.drawRoundedBorder(m, px - 11.0F, py - 2.5F, 22.0F, 5.0F, -0.6F, BorderRadius.all(2.5F), new ColorRGBA(255, 255, 255, 170.0F * a));
      ctx.drawText(Fonts.BOLD.getFont(8.0F), "Tested Opus", x + 32.0F, y + 11.0F, col(TEXT, 255.0F * a));
      ctx.drawText(Fonts.REGULAR.getFont(5.5F), "Pain \u00B7 deep space", x + 32.0F, y + 20.5F, col(DIM, 230.0F * a));
      float cy = y + 40.0F;
      Font font = Fonts.MEDIUM.getFont(7.0F);
      Font small = Fonts.REGULAR.getFont(5.5F);
      Category current = this.query.isEmpty() ? category : null;
      float selectedY = this.smooth("cat_sel_y", cy + (float)this.categoryIndex(category) * CAT_H, 0.25F);
      float selShow = this.smooth("cat_sel_a", current != null ? 1.0F : 0.0F, 0.2F);
      if (selShow > 0.01F) {
         ColorRGBA c = planetColor(category);
         DrawUtil.drawRoundedRect(m, x + 6.0F, selectedY, SIDEBAR_W - 12.0F, CAT_H - 3.0F, BorderRadius.all(5.0F), Gradient.of(col(c, 55.0F * a * selShow), col(c, 55.0F * a * selShow), col(c, 4.0F * a * selShow), col(c, 4.0F * a * selShow)));
         DrawUtil.drawRoundedRect(m, x + 6.0F, selectedY + 4.0F, 1.6F, CAT_H - 11.0F, BorderRadius.all(0.8F), col(c, 255.0F * a * selShow));
      }

      for (Category cat : Category.values()) {
         if (cat == Category.THEMES) {
            continue;
         }

         boolean sel = cat == current;
         boolean hover = GuiUtil.isHovered(x + 6.0F, cy, SIDEBAR_W - 12.0F, CAT_H - 3.0F, this.mouseX, this.mouseY);
         float hv = this.smooth("cat_h_" + cat, hover ? 1.0F : 0.0F, 0.25F);
         if (hv > 0.01F && !sel) {
            DrawUtil.drawRoundedRect(m, x + 6.0F, cy, SIDEBAR_W - 12.0F, CAT_H - 3.0F, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, 10.0F * hv * a));
         }

         // планета категории; у выбранной — спутник на орбите
         ColorRGBA pc = planetColor(cat);
         float pcx = x + 17.0F;
         float pcy = cy + (CAT_H - 3.0F) / 2.0F;
         float r = sel ? 3.6F : 3.0F;
         if (sel) {
            DrawUtil.drawShadow(m, pcx - 5.0F, pcy - 5.0F, 10.0F, 10.0F, 8.0F, BorderRadius.all(5.0F), col(pc, 170.0F * a));
         }

         DrawUtil.drawRoundedRect(m, pcx - r, pcy - r, r * 2.0F, r * 2.0F, BorderRadius.all(r), Gradient.of(col(pc.brighter(0.3F), 255.0F * a), col(pc, 255.0F * a), col(pc, 255.0F * a), col(pc.darker(0.4F), 255.0F * a)));
         if (sel) {
            float ang = time * 2.4F;
            float mx = pcx + MathHelper.cos(ang) * 6.5F;
            float my = pcy + MathHelper.sin(ang) * 2.6F;
            DrawUtil.drawRoundedRect(m, mx - 1.0F, my - 1.0F, 2.0F, 2.0F, BorderRadius.all(1.0F), new ColorRGBA(255, 255, 255, 240.0F * a));
         }

         ColorRGBA tc = DIM.mix(TEXT, Math.max(sel ? 1.0F : 0.0F, hv * 0.7F));
         ctx.drawText(font, cat.getName(), x + 28.0F, cy + 5.0F, col(tc, 255.0F * a));
         String count = String.valueOf(this.countOf(cat));
         ctx.drawText(small, count, x + SIDEBAR_W - 12.0F - small.width(count), cy + 6.0F, col(DIM, 200.0F * a));
         final Category target = cat;
         this.hits.add(new Hit(x + 6.0F, cy, SIDEBAR_W - 12.0F, CAT_H - 3.0F, () -> {
            category = target;
            this.query = "";
            this.searchFocus = false;
            this.scroll.put("modules", 0.0F);
         }, null, null));
         cy += CAT_H;
      }

      // внизу — счётчик активных модулей, как «звёзд в созвездии»
      int on = 0;
      int total = 0;

      for (Module module : Pain.getInstance().getModuleManager().getModules()) {
         ++total;
         if (module.isEnabled()) {
            ++on;
         }
      }

      float by = y + h - 24.0F;
      DrawUtil.drawRoundedRect(m, x + 8.0F, by, SIDEBAR_W - 16.0F, 16.0F, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, 8.0F * a));
      ctx.drawText(small, "\u2605 " + on + " / " + total + " \u0430\u043A\u0442\u0438\u0432\u043D\u043E", x + 14.0F, by + 5.5F, col(DIM.mix(CYAN, 0.4F), 240.0F * a));
   }

   private int categoryIndex(Category cat) {
      int i = 0;

      for (Category c : Category.values()) {
         if (c == Category.THEMES) {
            continue;
         }

         if (c == cat) {
            return i;
         }

         ++i;
      }

      return 0;
   }

   private int countOf(Category cat) {
      int n = 0;

      for (Module module : Pain.getInstance().getModuleManager().getModules()) {
         if (module.getCategory() == cat) {
            ++n;
         }
      }

      return n;
   }

   private void drawTopBar(CustomDrawContext ctx, MatrixStack m, float x, float y, float w, float a) {
      String title = this.query.isEmpty() ? category.getName() : "\u041F\u043E\u0438\u0441\u043A";
      ctx.drawText(Fonts.BOLD.getFont(9.0F), title, x + 10.0F, y + 11.0F, col(TEXT, 255.0F * a));
      // перетаскивание окна за верхнюю панель
      this.hits.add(new Hit(x, y, w, TOP_H, () -> {
         this.dragging = true;
         this.dragDX = this.mouseX - winX;
         this.dragDY = this.mouseY - winY;
      }, null, null));
      float sw = Math.min(118.0F, w * 0.55F);
      float sx = x + w - sw - 8.0F;
      float sy = y + 8.0F;
      float sh = 14.0F;
      float focus = this.smooth("search_focus", this.searchFocus ? 1.0F : 0.0F, 0.25F);
      DrawUtil.drawRoundedRect(m, sx, sy, sw, sh, BorderRadius.all(7.0F), new ColorRGBA(255, 255, 255, (10.0F + 8.0F * focus) * a));
      DrawUtil.drawRoundedBorder(m, sx, sy, sw, sh, -0.5F, BorderRadius.all(7.0F), col(DIM.mix(CYAN, focus), (40.0F + 140.0F * focus) * a));
      Font font = Fonts.REGULAR.getFont(6.0F);
      boolean empty = this.query.isEmpty();
      String shown = empty && !this.searchFocus ? "\u041F\u043E\u0438\u0441\u043A \u043F\u043E \u0433\u0430\u043B\u0430\u043A\u0442\u0438\u043A\u0435..." : this.query + (this.searchFocus && System.currentTimeMillis() % 1000L < 520L ? "_" : "");
      ctx.drawText(Fonts.LUPA.getFont(5.5F), "\uF002", sx + 6.0F, sy + 4.0F, col(DIM, 230.0F * a));
      ctx.drawText(font, fit(font, shown, sw - 22.0F), sx + 15.0F, sy + 4.5F, col(empty ? DIM : TEXT, 255.0F * a));
      this.hits.add(new Hit(sx, sy, sw, sh, () -> {
         this.searchFocus = true;
         this.editing = null;
      }, () -> this.query = "", null));
   }

   private List<Module> modules() {
      List<Module> out = new ArrayList<>();
      String q = this.query.toLowerCase(Locale.ROOT);

      for (Module module : Pain.getInstance().getModuleManager().getModules()) {
         if (module.getCategory() == Category.THEMES) {
            continue;
         }

         if (q.isEmpty() ? module.getCategory() == category : module.getName().toLowerCase(Locale.ROOT).contains(q)) {
            out.add(module);
         }
      }

      out.sort((p, q2) -> p.getName().compareToIgnoreCase(q2.getName()));
      return out;
   }

   private void drawModules(CustomDrawContext ctx, MatrixStack m, float x, float y, float w, float h, float time, float a) {
      List<Module> list = this.modules();
      float top = y + 2.0F;
      float bottom = y + h;
      float content = (float)list.size() * (CARD_H + CARD_GAP) + 4.0F;
      float max = Math.max(0.0F, content - (bottom - top));
      float sc = MathHelper.clamp(this.scroll.getOrDefault("modules", 0.0F), -max, 0.0F);
      this.scroll.put("modules", sc);
      float shown = this.smooth("modules_scroll", sc, 0.3F);
      if (list.isEmpty()) {
         Font font = Fonts.REGULAR.getFont(6.5F);
         String text = "\u0422\u0443\u0442 \u0442\u043E\u043B\u044C\u043A\u043E \u043F\u0443\u0441\u0442\u043E\u0442\u0430 \u043A\u043E\u0441\u043C\u043E\u0441\u0430...";
         ctx.drawText(font, text, x + (w - font.width(text)) / 2.0F, y + h / 2.0F - 3.0F, col(DIM, 220.0F * a));
         return;
      }

      ctx.enableScissor((int)x, (int)top, (int)(x + w), (int)bottom);
      float cy = top + 2.0F + shown;
      int index = 0;

      for (Module module : list) {
         if (cy + CARD_H >= top && cy <= bottom) {
            // карточки «прилетают» по очереди при открытии
            float appear = MathHelper.clamp((float)(System.currentTimeMillis() - this.openedAt) / 300.0F - (float)index * 0.06F, 0.0F, 1.0F);
            float e = 1.0F - (1.0F - appear) * (1.0F - appear);
            this.drawCard(ctx, m, module, x + 8.0F + (1.0F - e) * 14.0F, cy, w - 16.0F, a * e, top, bottom, time);
         }

         cy += CARD_H + CARD_GAP;
         ++index;
      }

      ctx.disableScissor();
      if (max > 0.0F) {
         // тонкий скроллбар
         float trackH = bottom - top - 8.0F;
         float barH = Math.max(14.0F, trackH * (bottom - top) / content);
         float barY = top + 4.0F + (trackH - barH) * (-shown / max);
         DrawUtil.drawRoundedRect(m, x + w - 3.0F, barY, 1.6F, barH, BorderRadius.all(0.8F), col(VIOLET.mix(CYAN, 0.5F), 120.0F * a));
      }

      this.hits.add(new Hit(x, top, w, bottom - top, null, null, null).scroll("modules"));
   }

   private void drawCard(CustomDrawContext ctx, MatrixStack m, Module module, float x, float y, float w, float a, float top, float bottom, float time) {
      boolean hover = this.mouseY >= top && this.mouseY <= bottom && GuiUtil.isHovered(x, y, w, CARD_H, this.mouseX, this.mouseY);
      if (hover) {
         this.hovered = module;
      }

      float hv = this.smooth("card_h_" + module.getName(), hover ? 1.0F : 0.0F, 0.25F);
      float on = module.getAnimation().getValue();
      boolean isSel = this.selected == module;
      float sel = this.smooth("card_s_" + module.getName(), isSel ? 1.0F : 0.0F, 0.25F);
      ColorRGBA pc = planetColor(module.getCategory());
      BorderRadius r = BorderRadius.all(6.0F);
      DrawUtil.drawRoundedRect(m, x, y, w, CARD_H, r, new ColorRGBA(255, 255, 255, (7.0F + 7.0F * hv) * a));
      if (on > 0.01F) {
         ColorRGBA from = col(VIOLET, 70.0F * on * a);
         ColorRGBA to = col(CYAN, 10.0F * on * a);
         DrawUtil.drawRoundedRect(m, x, y, w, CARD_H, r, Gradient.of(from, from, to, to));
      }

      DrawUtil.drawRoundedBorder(m, x, y, w, CARD_H, -0.5F, r, col(DIM.mix(CYAN, Math.max(on, sel)), (14.0F + 60.0F * Math.max(on * 0.7F, sel) + 20.0F * hv) * a));
      // «звезда» статуса: выключен — тусклая, включён — горит и пульсирует
      float ox = x + 12.0F;
      float oy = y + CARD_H / 2.0F;
      ColorRGBA star = new ColorRGBA(70, 74, 104).mix(CYAN.mix(new ColorRGBA(255, 255, 255), 0.25F), on);
      if (on > 0.01F) {
         float p = 0.5F + 0.5F * MathHelper.sin(time * 3.0F + (float)module.getName().length());
         DrawUtil.drawShadow(m, ox - 6.0F, oy - 6.0F, 12.0F, 12.0F, 10.0F, BorderRadius.all(6.0F), col(CYAN, (120.0F + 80.0F * p) * on * a));
         float ring = 4.0F + 3.0F * p;
         DrawUtil.drawRoundedBorder(m, ox - ring, oy - ring, ring * 2.0F, ring * 2.0F, -0.5F, BorderRadius.all(ring), col(CYAN, 120.0F * (1.0F - p) * on * a));
      }

      DrawUtil.drawRoundedRect(m, ox - 2.5F, oy - 2.5F, 5.0F, 5.0F, BorderRadius.all(2.5F), col(star, 255.0F * a));
      Font name = Fonts.MEDIUM.getFont(7.0F);
      Font small = Fonts.REGULAR.getFont(5.5F);
      boolean binding = this.bindingModule == module;
      String label = binding ? "\u041D\u0430\u0436\u043C\u0438 \u043A\u043B\u0430\u0432\u0438\u0448\u0443..." : module.getName();
      ColorRGBA nameColor = binding ? CYAN : DIM.mix(TEXT, Math.max(on, 0.55F + 0.45F * hv));
      ctx.drawText(name, label, x + 24.0F, y + 5.0F, col(nameColor, 255.0F * a));
      String desc = module.getInfo() != null ? module.getInfo().description() : "";
      float right = 18.0F;
      String key = module.getKeyCode() > 0 ? Keyboard.getKeyName(module.getKeyCode()) : null;
      if (key != null && !binding) {
         float kw = small.width(key) + 7.0F;
         DrawUtil.drawRoundedRect(m, x + w - 22.0F - kw, y + 4.0F, kw, 9.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, 14.0F * a));
         ctx.drawText(small, key, x + w - 22.0F - kw + 3.5F, y + 6.5F, col(DIM, 230.0F * a));
      }

      if (!this.query.isEmpty()) {
         desc = module.getCategory().getName() + " \u00B7 " + desc;
      }

      ctx.drawText(small, fit(small, desc, w - 24.0F - right), x + 24.0F, y + 15.0F, col(DIM, 200.0F * a));
      if (!module.getSettings().isEmpty()) {
         // маленькая орбита справа — у модуля есть настройки
         float gx = x + w - 11.0F;
         float gy = y + CARD_H / 2.0F;
         ColorRGBA gc = DIM.mix(pc, Math.max(sel, hv * 0.5F));
         DrawUtil.drawRoundedBorder(m, gx - 4.5F, gy - 4.5F, 9.0F, 9.0F, -0.5F, BorderRadius.all(4.5F), col(gc, 200.0F * a));
         float ang = time * (isSel ? 3.0F : 0.8F);
         DrawUtil.drawRoundedRect(m, gx + MathHelper.cos(ang) * 4.5F - 1.0F, gy + MathHelper.sin(ang) * 4.5F - 1.0F, 2.0F, 2.0F, BorderRadius.all(1.0F), col(gc, 255.0F * a));
         this.hits.add(new Hit(gx - 7.0F, y, 14.0F, CARD_H, () -> this.select(module), () -> this.select(module), null).clip(top, bottom));
      }

      this.hits.add(new Hit(x, y, w, CARD_H, module::toggle, () -> this.select(module), () -> {
         this.bindingModule = module;
         this.bindingKey = null;
      }).clip(top, bottom));
   }

   private void select(Module module) {
      if (this.selected == module) {
         this.selected = null;
      } else {
         this.selected = module;
         this.scroll.put("orbit", 0.0F);
      }
   }

   private void drawFooter(CustomDrawContext ctx, MatrixStack m, float x, float y, float w, float a) {
      Module module = this.hovered;
      float show = this.smooth("tooltip", module != null ? 1.0F : 0.0F, 0.2F);
      if (module != null) {
         this.lastTooltip = module;
      }

      Font font = Fonts.REGULAR.getFont(5.5F);
      DrawUtil.drawRect(m, x + 8.0F, y, w - 16.0F, 0.5F, new ColorRGBA(255, 255, 255, 12.0F * a));
      String hint = "\u041B\u041A\u041C \u2014 \u0432\u043A\u043B  \u00B7  \u041F\u041A\u041C \u2014 \u043D\u0430\u0441\u0442\u0440\u043E\u0439\u043A\u0438  \u00B7  \u0421\u041A\u041C \u2014 \u0431\u0438\u043D\u0434";
      if (show > 0.02F && this.lastTooltip != null) {
         ctx.drawText(font, fit(font, this.lastTooltip.getName(), w - 16.0F), x + 10.0F, y + 5.5F, col(CYAN, 255.0F * a * show));
      } else {
         ctx.drawText(font, fit(font, hint, w - 16.0F), x + 10.0F, y + 5.5F, col(DIM, 200.0F * a * (1.0F - show)));
      }
   }

   // ───────────────────────────── орбита модуля (настройки) ─────────────────────────────

   private void drawOrbit(CustomDrawContext ctx, MatrixStack m, float x, float y, float w, float h, float time, float a) {
      Module module = this.selected;
      if (module == null || module.getSettings().isEmpty()) {
         // пустая орбита: планета с кольцами и подсказка
         float cx = x + w / 2.0F;
         float cy = y + h / 2.0F - 14.0F;
         for (int i = 0; i < 3; ++i) {
            float rr = 14.0F + (float)i * 9.0F;
            DrawUtil.drawRoundedBorder(m, cx - rr, cy - rr * 0.42F, rr * 2.0F, rr * 0.84F, -0.5F, BorderRadius.all(rr * 0.42F), col(DIM, (60.0F - (float)i * 15.0F) * a));
            float ang = time * (1.2F - (float)i * 0.3F) + (float)i * 2.0F;
            DrawUtil.drawRoundedRect(m, cx + MathHelper.cos(ang) * rr - 1.2F, cy + MathHelper.sin(ang) * rr * 0.42F - 1.2F, 2.4F, 2.4F, BorderRadius.all(1.2F), col(i == 0 ? CYAN : i == 1 ? PINK : VIOLET, 230.0F * a));
         }

         DrawUtil.drawShadow(m, cx - 9.0F, cy - 9.0F, 18.0F, 18.0F, 12.0F, BorderRadius.all(9.0F), col(VIOLET, 140.0F * a));
         DrawUtil.drawRoundedRect(m, cx - 7.0F, cy - 7.0F, 14.0F, 14.0F, BorderRadius.all(7.0F), Gradient.of(col(CYAN, 255.0F * a), col(VIOLET, 255.0F * a), col(VIOLET, 255.0F * a), col(PINK, 255.0F * a)));
         Font font = Fonts.REGULAR.getFont(6.0F);
         String l1 = "\u041F\u041A\u041C \u043F\u043E \u043C\u043E\u0434\u0443\u043B\u044E \u2014";
         String l2 = "\u0438 \u043E\u043D \u0432\u044B\u0439\u0434\u0435\u0442 \u043D\u0430 \u043E\u0440\u0431\u0438\u0442\u0443";
         ctx.drawText(font, l1, cx - font.width(l1) / 2.0F, cy + 34.0F, col(DIM, 230.0F * a));
         ctx.drawText(font, l2, cx - font.width(l2) / 2.0F, cy + 43.0F, col(DIM, 230.0F * a));
         return;
      }

      // шапка: название модуля, переключатель и бинд
      ColorRGBA pc = planetColor(module.getCategory());
      DrawUtil.drawRoundedRect(m, x + 10.0F, y + 11.0F, 6.0F, 6.0F, BorderRadius.all(3.0F), col(pc, 255.0F * a));
      Font titleFont = Fonts.BOLD.getFont(8.0F);
      ctx.drawText(titleFont, fit(titleFont, module.getName(), w - 30.0F), x + 20.0F, y + 10.0F, col(TEXT, 255.0F * a));
      Font small = Fonts.REGULAR.getFont(5.5F);
      float on = module.getAnimation().getValue();
      float py = y + 22.0F;
      String state = module.isEnabled() ? "\u0412\u041A\u041B" : "\u0412\u042B\u041A\u041B";
      float pw = 34.0F;
      DrawUtil.drawRoundedRect(m, x + 10.0F, py, pw, 10.0F, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, 14.0F * a).mix(col(CYAN, 170.0F * a), on));
      ctx.drawText(small, state, x + 10.0F + (pw - small.width(state)) / 2.0F, py + 3.0F, col(on > 0.5F ? DEEP : TEXT, 255.0F * a));
      this.hits.add(new Hit(x + 10.0F, py, pw, 10.0F, module::toggle, null, null));
      String bind = this.bindingModule == module ? "..." : module.getKeyCode() > 0 && Keyboard.getKeyName(module.getKeyCode()) != null ? Keyboard.getKeyName(module.getKeyCode()) : "\u0431\u0435\u0437 \u0431\u0438\u043D\u0434\u0430";
      float bw = small.width(bind) + 10.0F;
      DrawUtil.drawRoundedRect(m, x + 48.0F, py, bw, 10.0F, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, 14.0F * a));
      ctx.drawText(small, bind, x + 53.0F, py + 3.0F, col(DIM, 240.0F * a));
      this.hits.add(new Hit(x + 48.0F, py, bw, 10.0F, () -> {
         this.bindingModule = module;
         this.bindingKey = null;
      }, () -> module.setKeyCode(-1), null));
      DrawUtil.drawRect(m, x + 10.0F, y + 37.0F, w - 20.0F, 0.5F, new ColorRGBA(255, 255, 255, 14.0F * a));
      float top = y + 40.0F;
      float bottom = y + h - 6.0F;
      List<Setting> settings = this.visibleSettings(module);
      float content = 4.0F;

      for (Setting s : settings) {
         content += this.settingHeight(s);
      }

      float max = Math.max(0.0F, content - (bottom - top));
      float sc = MathHelper.clamp(this.scroll.getOrDefault("orbit", 0.0F), -max, 0.0F);
      this.scroll.put("orbit", sc);
      float shown = this.smooth("orbit_scroll", sc, 0.3F);
      ctx.enableScissor((int)x, (int)top, (int)(x + w), (int)bottom);
      float sy = top + 2.0F + shown;

      for (Setting s : settings) {
         float sh = this.settingHeight(s);
         if (sy + sh >= top && sy <= bottom) {
            this.drawSetting(ctx, m, s, x + 10.0F, sy, w - 20.0F, a, top, bottom);
         }

         sy += sh;
      }

      ctx.disableScissor();
      this.hits.add(new Hit(x, top, w, bottom - top, null, null, null).scroll("orbit"));
   }

   private List<Setting> visibleSettings(Module module) {
      List<Setting> out = new ArrayList<>();

      for (Setting s : module.getSettings()) {
         if (s.isVisible()) {
            out.add(s);
         }
      }

      return out;
   }

   private float settingHeight(Setting s) {
      if (s instanceof NumberSetting) {
         return 21.0F;
      } else if (s instanceof MultiBooleanSetting multi) {
         return 13.0F + 10.0F * (float)multi.getBooleanSettings().size();
      } else if (s instanceof ColorSetting color && this.openColors.contains(color)) {
         return 25.0F;
      }

      return 14.0F;
   }

   private void drawSetting(CustomDrawContext ctx, MatrixStack m, Setting s, float x, float y, float w, float a, float top, float bottom) {
      Font font = Fonts.REGULAR.getFont(6.0F);
      ColorRGBA text = col(TEXT.mix(DIM, 0.15F), 255.0F * a);
      ColorRGBA dim = col(DIM, 230.0F * a);
      String name = fit(font, s.getName(), w - 36.0F);
      if (s instanceof BooleanSetting bool) {
         ctx.drawText(font, name, x, y + 4.0F, text);
         float on = this.smooth(bool, bool.isEnabled() ? 1.0F : 0.0F, 0.3F);
         float tx = x + w - 15.0F;
         if (on > 0.01F) {
            DrawUtil.drawShadow(m, tx, y + 3.0F, 15.0F, 7.5F, 7.0F, BorderRadius.all(3.75F), col(CYAN, 90.0F * on * a));
         }

         DrawUtil.drawRoundedRect(m, tx, y + 3.0F, 15.0F, 7.5F, BorderRadius.all(3.75F), new ColorRGBA(255, 255, 255, 22.0F * a).mix(col(VIOLET.mix(CYAN, on), 230.0F * a), on));
         DrawUtil.drawRoundedRect(m, tx + 1.25F + 7.5F * on, y + 4.25F, 5.0F, 5.0F, BorderRadius.all(2.5F), new ColorRGBA(255, 255, 255, 255.0F * a));
         this.hits.add(new Hit(x, y, w, 13.0F, () -> bool.setEnabled(!bool.isEnabled()), null, null).clip(top, bottom));
      } else if (s instanceof NumberSetting num) {
         ctx.drawText(font, name, x, y + 2.5F, text);
         String value = format(num);
         ctx.drawText(font, value, x + w - font.width(value), y + 2.5F, col(CYAN.mix(new ColorRGBA(255, 255, 255), 0.3F), 255.0F * a));
         float range = num.getMax() - num.getMin();
         if (this.slider == num) {
            this.sliderX = x;
            this.sliderW = w;
            this.applySlider();
         }

         float pct = range <= 0.0F ? 0.0F : (num.getCurrent() - num.getMin()) / range;
         float shown = this.smooth(num, pct, 0.35F);
         DrawUtil.drawRoundedRect(m, x, y + 13.0F, w, 3.0F, BorderRadius.all(1.5F), new ColorRGBA(255, 255, 255, 20.0F * a));
         ColorRGBA c1 = col(VIOLET, 255.0F * a);
         ColorRGBA c2 = col(CYAN, 255.0F * a);
         DrawUtil.drawRoundedRect(m, x, y + 13.0F, Math.max(3.0F, w * shown), 3.0F, BorderRadius.all(1.5F), Gradient.of(c1, c1, c2, c2));
         // ползунок — маленькая звезда
         DrawUtil.drawShadow(m, x + w * shown - 4.0F, y + 10.5F, 8.0F, 8.0F, 7.0F, BorderRadius.all(4.0F), col(CYAN, 140.0F * a));
         DrawUtil.drawRoundedRect(m, x + w * shown - 3.0F, y + 11.5F, 6.0F, 6.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, 255.0F * a));
         final float fx = x;
         final float fw = w;
         this.hits.add(new Hit(x - 2.0F, y + 8.0F, w + 4.0F, 12.0F, () -> {
            this.slider = num;
            this.sliderX = fx;
            this.sliderW = fw;
            this.applySlider();
         }, null, null).clip(top, bottom));
      } else if (s instanceof ModeSetting mode) {
         ctx.drawText(font, name, x, y + 4.0F, text);
         String value = mode.get();
         float vw = font.width(value) + 10.0F;
         DrawUtil.drawRoundedRect(m, x + w - vw, y + 1.5F, vw, 10.0F, BorderRadius.all(5.0F), col(VIOLET, 50.0F * a));
         ctx.drawText(font, value, x + w - vw + 5.0F, y + 4.0F, col(CYAN.mix(new ColorRGBA(255, 255, 255), 0.4F), 255.0F * a));
         this.hits.add(new Hit(x, y, w, 13.0F, () -> cycle(mode, 1), () -> cycle(mode, -1), null).clip(top, bottom));
      } else if (s instanceof MultiBooleanSetting multi) {
         ctx.drawText(font, name, x, y + 2.5F, text);
         float ry = y + 12.0F;

         for (MultiBooleanSetting.Value v : multi.getBooleanSettings()) {
            float on = this.smooth(v, v.isEnabled() ? 1.0F : 0.0F, 0.3F);
            DrawUtil.drawRoundedRect(m, x + 2.0F, ry + 1.5F, 6.0F, 6.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, 22.0F * a).mix(col(CYAN, 230.0F * a), on));
            ctx.drawText(font, fit(font, v.getName(), w - 12.0F), x + 12.0F, ry + 2.0F, dim.mix(text, on));
            this.hits.add(new Hit(x, ry, w, 9.5F, v::toggle, null, null).clip(top, bottom));
            ry += 10.0F;
         }
      } else if (s instanceof ColorSetting color) {
         ctx.drawText(font, name, x, y + 4.0F, text);
         DrawUtil.drawRoundedRect(m, x + w - 15.0F, y + 3.0F, 15.0F, 7.5F, BorderRadius.all(3.75F), color.getColor().withAlpha(255.0F * a));
         DrawUtil.drawRoundedBorder(m, x + w - 15.0F, y + 3.0F, 15.0F, 7.5F, -0.5F, BorderRadius.all(3.75F), new ColorRGBA(255, 255, 255, 70.0F * a));
         this.hits.add(new Hit(x, y, w, 13.0F, () -> {
            if (!this.openColors.remove(color)) {
               this.openColors.add(color);
            }
         }, () -> color.setColor(Pain.getInstance().getThemeManager().getCurrentTheme().getColor()), null).clip(top, bottom));
         if (this.openColors.contains(color)) {
            float hy = y + 15.0F;
            int steps = 16;

            for (int i = 0; i < steps; ++i) {
               ColorRGBA h0 = ColorRGBA.fromHSB((float)i / (float)steps, 0.85F, 1.0F).withAlpha(255.0F * a);
               ColorRGBA h1 = ColorRGBA.fromHSB((float)(i + 1) / (float)steps, 0.85F, 1.0F).withAlpha(255.0F * a);
               DrawUtil.drawRect(m, x + w * (float)i / (float)steps, hy, w / (float)steps + 0.3F, 5.0F, h0.mix(h1, 0.5F));
            }

            float hue = color.getColor().getHue();
            DrawUtil.drawRoundedRect(m, x + w * hue - 1.0F, hy - 1.0F, 2.0F, 7.0F, BorderRadius.all(1.0F), new ColorRGBA(255, 255, 255, 255.0F * a));
            if (this.hueDrag == color) {
               this.hueX = x;
               this.hueW = w;
               this.applyHue();
            }

            final float hx = x;
            final float hw = w;
            this.hits.add(new Hit(x, hy - 2.0F, w, 9.0F, () -> {
               this.hueDrag = color;
               this.hueX = hx;
               this.hueW = hw;
               this.applyHue();
            }, null, null).clip(top, bottom));
         }
      } else if (s instanceof KeySetting key) {
         ctx.drawText(font, name, x, y + 4.0F, text);
         String label = this.bindingKey == key ? "..." : key.getKeyCode() <= 0 ? "\u043D\u0435\u0442" : String.valueOf(Keyboard.getKeyName(key.getKeyCode()));
         float lw = font.width(label) + 10.0F;
         DrawUtil.drawRoundedRect(m, x + w - lw, y + 1.5F, lw, 10.0F, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, 16.0F * a));
         ctx.drawText(font, label, x + w - lw + 5.0F, y + 4.0F, text);
         this.hits.add(new Hit(x, y, w, 13.0F, () -> {
            this.bindingKey = key;
            this.bindingModule = null;
         }, () -> key.setKeyCode(-1), null).clip(top, bottom));
      } else if (s instanceof StringSetting str) {
         boolean active = this.editing == str;
         String value = str.get() + (active && System.currentTimeMillis() % 1000L < 520L ? "_" : "");
         DrawUtil.drawRoundedRect(m, x, y + 1.0F, w, 11.0F, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, (active ? 22.0F : 11.0F) * a));
         if (active) {
            DrawUtil.drawRoundedBorder(m, x, y + 1.0F, w, 11.0F, -0.5F, BorderRadius.all(5.0F), col(CYAN, 150.0F * a));
         }

         ctx.drawText(font, fit(font, value.isEmpty() ? s.getName() : value, w - 8.0F), x + 4.0F, y + 4.0F, value.isEmpty() ? dim : text);
         this.hits.add(new Hit(x, y, w, 13.0F, () -> {
            this.editing = str;
            this.searchFocus = false;
         }, () -> str.set(""), null).clip(top, bottom));
      } else if (s instanceof ButtonSetting button) {
         ColorRGBA b1 = col(VIOLET, 70.0F * a);
         ColorRGBA b2 = col(CYAN, 50.0F * a);
         DrawUtil.drawRoundedRect(m, x, y + 1.0F, w, 11.0F, BorderRadius.all(5.0F), Gradient.of(b1, b1, b2, b2));
         ctx.drawText(font, name, x + (w - font.width(name)) / 2.0F, y + 4.0F, text);
         this.hits.add(new Hit(x, y, w, 13.0F, () -> {
            if (button.getRunnable() != null) {
               button.getRunnable().run();
            }
         }, null, null).clip(top, bottom));
      } else {
         ctx.drawText(font, name, x, y + 4.0F, dim);
      }
   }

   private void applySlider() {
      NumberSetting num = this.slider;
      float pct = MathHelper.clamp((this.mouseX - this.sliderX) / Math.max(1.0F, this.sliderW), 0.0F, 1.0F);
      float value = num.getMin() + (num.getMax() - num.getMin()) * pct;
      float inc = num.getIncrement();
      if (inc > 0.0F) {
         value = (float)Math.round(value / inc) * inc;
      }

      num.setCurrent(MathHelper.clamp(value, num.getMin(), num.getMax()));
   }

   private void applyHue() {
      ColorSetting color = this.hueDrag;
      float hue = MathHelper.clamp((this.mouseX - this.hueX) / Math.max(1.0F, this.hueW), 0.0F, 0.999F);
      ColorRGBA old = color.getColor();
      float sat = Math.max(0.35F, old.getSaturation());
      float bri = Math.max(0.5F, old.getBrightness());
      color.setColor(ColorRGBA.fromHSB(hue, sat, bri).withAlpha(old.getAlpha()));
   }

   private static void cycle(ModeSetting mode, int dir) {
      List<ModeSetting.Value> values = mode.getValues();
      if (values.isEmpty()) {
         return;
      }

      int index = 0;

      for (int i = 0; i < values.size(); ++i) {
         if (values.get(i).getName().equals(mode.get())) {
            index = i;
         }
      }

      mode.set(values.get(Math.floorMod(index + dir, values.size())).getName());
   }

   private static String format(NumberSetting num) {
      String inc = String.valueOf(num.getIncrement());
      int scale = inc.contains(".") && !inc.endsWith(".0") ? inc.split("\\.")[1].length() : 0;
      return String.format(Locale.US, "%." + Math.min(scale, 3) + "f", num.getCurrent());
   }

   private static String fit(Font font, String text, float max) {
      if (text == null) {
         return "";
      }

      if (font.width(text) <= max) {
         return text;
      }

      String t = text;

      while (t.length() > 1 && font.width(t + "...") > max) {
         t = t.substring(0, t.length() - 1);
      }

      return t + "...";
   }

   // ───────────────────────────── ввод ─────────────────────────────

   @Override
   public boolean mouseClicked(double mx, double my, int button) {
      this.searchFocus = false;
      this.editing = null;
      if (this.bindingModule != null || this.bindingKey != null) {
         // клик мышью отменяет ожидание клавиши
         this.bindingModule = null;
         this.bindingKey = null;
         return true;
      }

      for (int i = this.hits.size() - 1; i >= 0; --i) {
         Hit hit = this.hits.get(i);
         if (hit.contains(this.mouseX, this.mouseY)) {
            Runnable action = button == 0 ? hit.left : button == 1 ? hit.right : button == 2 ? hit.middle : null;
            if (action != null) {
               action.run();
               return true;
            }

            if (hit.scrollKey == null) {
               return true;
            }
         }
      }

      return true;
   }

   @Override
   public boolean mouseReleased(double mx, double my, int button) {
      this.dragging = false;
      this.slider = null;
      this.hueDrag = null;
      return true;
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
      for (int i = this.hits.size() - 1; i >= 0; --i) {
         Hit hit = this.hits.get(i);
         if (hit.scrollKey != null && hit.contains(this.mouseX, this.mouseY)) {
            this.scroll.put(hit.scrollKey, this.scroll.getOrDefault(hit.scrollKey, 0.0F) + (float)vertical * 26.0F);
            return true;
         }
      }

      return true;
   }

   @Override
   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      if (this.bindingModule != null || this.bindingKey != null) {
         int code = keyCode == GLFW.GLFW_KEY_ESCAPE ? this.currentBind() : keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE ? -1 : keyCode;
         if (this.bindingModule != null) {
            this.bindingModule.setKeyCode(code);
         } else {
            this.bindingKey.setKeyCode(code);
         }

         this.bindingModule = null;
         this.bindingKey = null;
         return true;
      }

      if (this.editing != null) {
         String value = this.editing.get();
         if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            this.editing = null;
         } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !value.isEmpty()) {
            this.editing.set(value.substring(0, value.length() - 1));
         }

         return true;
      }

      if (this.searchFocus) {
         if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
            this.searchFocus = false;
         } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !this.query.isEmpty()) {
            this.query = this.query.substring(0, this.query.length() - 1);
            this.scroll.put("modules", 0.0F);
         }

         return true;
      }

      if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == Menu.INSTANCE.getKeyCode() && System.currentTimeMillis() - this.openedAt > 300L) {
         this.close();
         return true;
      }

      return false;
   }

   private int currentBind() {
      return this.bindingModule != null ? this.bindingModule.getKeyCode() : this.bindingKey.getKeyCode();
   }

   @Override
   public boolean charTyped(char chr, int modifiers) {
      if (chr < ' ' || chr == '\u00A7') {
         return true;
      }

      if (this.editing != null) {
         this.editing.set(this.editing.get() + chr);
      } else if (this.searchFocus) {
         this.query = this.query + chr;
         this.scroll.put("modules", 0.0F);
      } else if (Character.isLetterOrDigit(chr) && this.bindingModule == null && this.bindingKey == null) {
         // начал печатать — сразу поиск
         this.searchFocus = true;
         this.query = this.query + chr;
         this.scroll.put("modules", 0.0F);
      }

      return true;
   }

   @Override
   public void close() {
      this.searchFocus = false;
      this.editing = null;
      this.bindingModule = null;
      this.bindingKey = null;
      this.dragging = false;
      this.slider = null;
      this.hueDrag = null;
      Menu.INSTANCE.setEnabled(false);
      mc.setScreen(null);
   }

   @Override
   public boolean shouldPause() {
      return false;
   }

   private static final class Hit {
      final float x;
      final float y;
      final float w;
      final float h;
      final Runnable left;
      final Runnable right;
      final Runnable middle;
      float clipTop = -1.0E9F;
      float clipBottom = 1.0E9F;
      String scrollKey;

      Hit(float x, float y, float w, float h, Runnable left, Runnable right, Runnable middle) {
         this.x = x;
         this.y = y;
         this.w = w;
         this.h = h;
         this.left = left;
         this.right = right;
         this.middle = middle;
      }

      Hit clip(float top, float bottom) {
         this.clipTop = top;
         this.clipBottom = bottom;
         return this;
      }

      Hit scroll(String key) {
         this.scrollKey = key;
         return this;
      }

      boolean contains(float mx, float my) {
         return my >= this.clipTop && my <= this.clipBottom && mx >= this.x && mx <= this.x + this.w && my >= this.y && my <= this.y + this.h;
      }
   }
}
