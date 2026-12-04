package tech.pain.client.screens.menu.space;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector2f;
import net.minecraft.util.math.MathHelper;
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
import tech.pain.utility.render.display.base.GuiUtil;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * Стиль меню «Space».
 *
 * За окном — настоящий 3D-космос ({@link SpaceScene}): каждая категория — реальная планета,
 * при переключении камера перелетает к ней. Само окно спокойное: одна поверхность, тонкие линии,
 * один тёплый акцент цвета солнечного света — только для включённого состояния.
 *
 * ЛКМ по модулю — вкл/выкл, ПКМ — настройки справа, СКМ — бинд. Поиск: просто начни печатать.
 */
public class SpaceMenuScreen extends MenuScreen {
   private static final float SCALE = 2.0F;
   private static final float SIDEBAR_W = 116.0F;
   private static final float SETTINGS_W = 150.0F;
   private static final float HEAD_H = 36.0F;
   private static final float ROW_H = 26.0F;
   private static final float CAT_H = 24.0F;
   private static final float PAD = 12.0F;

   private static final ColorRGBA SURFACE = new ColorRGBA(14, 16, 22);
   private static final ColorRGBA TEXT_1 = new ColorRGBA(234, 236, 242);
   private static final ColorRGBA TEXT_2 = new ColorRGBA(150, 156, 170);
   private static final ColorRGBA TEXT_3 = new ColorRGBA(98, 104, 118);
   private static final ColorRGBA ACCENT = new ColorRGBA(240, 192, 120);
   private static final ColorRGBA ON_ACCENT = new ColorRGBA(26, 22, 16);
   private static final ColorRGBA WHITE = new ColorRGBA(255, 255, 255);

   private static float winX = Float.NaN;
   private static float winY = Float.NaN;
   private static Category category = Category.COMBAT;
   // подсказку «покрути планету» показываем, пока игрок ни разу её не крутил
   private static boolean spunOnce;

   private final SpaceScene scene = new SpaceScene();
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

   public SpaceMenuScreen() {
      this.scene.focus(this.scene.planetFor(category), true);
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

   private static ColorRGBA white(float alpha) {
      return WHITE.withAlpha(MathHelper.clamp(alpha, 0.0F, 255.0F));
   }

   private void draw(CustomDrawContext ctx) {
      MatrixStack m = ctx.getMatrices();
      Vector2f mouse = GuiUtil.getMouse(SCALE);
      this.mouseX = mouse.getX();
      this.mouseY = mouse.getY();
      this.hits.clear();
      if (!this.searchFocus && this.editing == null) {
         PlayerInventoryComponent.updateMoveKeys();
      }

      float sw = (float)mc.getWindow().getScaledWidth();
      float sh = (float)mc.getWindow().getScaledHeight();
      float open = MathHelper.clamp((float)(System.currentTimeMillis() - this.openedAt) / 220.0F, 0.0F, 1.0F);
      float ease = 1.0F - (1.0F - open) * (1.0F - open);
      float w = Math.min(470.0F, sw - 32.0F);
      float h = Math.min(280.0F, sh - 32.0F);
      float homeX = Math.max(16.0F, sw * 0.05F);
      float homeY = (sh - h) / 2.0F;
      if (Float.isNaN(winX)) {
         winX = homeX;
         winY = homeY;
      }

      if (this.dragging) {
         winX = this.mouseX - this.dragDX;
         winY = this.mouseY - this.dragDY;
      }

      winX = MathHelper.clamp(winX, 0.0F, Math.max(0.0F, sw - w));
      winY = MathHelper.clamp(winY, 0.0F, Math.max(0.0F, sh - h));
      // планета встаёт в свободную часть экрана справа от окна (по его домашнему месту)
      float free = homeX + w;
      float radius = MathHelper.clamp(Math.min((sw - free) * 0.36F, sh * 0.3F), 40.0F, 190.0F);
      this.scene.layout(free + Math.max(radius + 16.0F, (sw - free) / 2.0F), sh * 0.46F, radius);
      this.scene.focus(this.scene.planetFor(category), false);
      if (this.scene.grabbing()) {
         this.scene.drag(this.mouseX, this.mouseY);
      }

      this.scene.render(m, sw, sh, 1.0F);
      this.drawCaption(ctx, sw, sh);
      this.drawWindow(ctx, m, winX, winY + (1.0F - ease) * 8.0F, w, h, ease);
   }

   /** Подпись текущей планеты в правом нижнем углу. */
   private void drawCaption(CustomDrawContext ctx, float sw, float sh) {
      SpaceScene.Planet planet = this.scene.target();
      float a = this.scene.arrival();
      if (planet == null || a <= 0.01F) {
         return;
      }

      Font title = Fonts.MEDIUM.getFont(10.0F);
      Font meta = Fonts.REGULAR.getFont(6.0F);
      float right = sw - 24.0F;
      ctx.drawText(title, planet.name, right - title.width(planet.name), sh - 44.0F + (1.0F - a) * 4.0F, col(TEXT_1, 255.0F * a));
      ctx.drawText(meta, planet.facts, right - meta.width(planet.facts), sh - 28.0F + (1.0F - a) * 4.0F, col(TEXT_2, 230.0F * a));
      if (!spunOnce) {
         Font hint = Fonts.REGULAR.getFont(5.5F);
         String text = "Тяни планету мышью, чтобы покрутить. Колесо - приблизить";
         ctx.drawText(hint, text, right - hint.width(text), sh - 17.0F + (1.0F - a) * 4.0F, col(TEXT_3, 255.0F * a));
      }
   }

   private void drawWindow(CustomDrawContext ctx, MatrixStack m, float x, float y, float w, float h, float a) {
      BorderRadius radius = BorderRadius.all(10.0F);
      DrawUtil.drawRoundedRect(m, x, y, w, h, radius, col(SURFACE, 238.0F * a));
      DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.5F, radius, white(20.0F * a));
      DrawUtil.drawRect(m, x + SIDEBAR_W, y, 0.5F, h, white(16.0F * a));
      DrawUtil.drawRect(m, x + w - SETTINGS_W, y, 0.5F, h, white(16.0F * a));
      this.hits.add(new Hit(x, y, w, h, null, null, null));
      this.drawSidebar(ctx, m, x, y, h, a);
      float listX = x + SIDEBAR_W;
      float listW = w - SIDEBAR_W - SETTINGS_W;
      this.drawHeader(ctx, m, listX, y, listW, a);
      this.drawModules(ctx, m, listX, y + HEAD_H, listW, h - HEAD_H - 20.0F, a);
      Font hint = Fonts.REGULAR.getFont(5.5F);
      ctx.drawText(hint, fit(hint, "ЛКМ вкл/выкл, ПКМ настройки, СКМ бинд", listW - PAD * 2.0F), listX + PAD, y + h - 13.0F, col(TEXT_3, 255.0F * a));
      this.drawSettings(ctx, m, x + w - SETTINGS_W, y, SETTINGS_W, h, a);
   }

   private void drawSidebar(CustomDrawContext ctx, MatrixStack m, float x, float y, float h, float a) {
      Font brand = Fonts.MEDIUM.getFont(8.5F);
      ctx.drawText(brand, "forgotten", x + PAD, y + 14.0F, col(TEXT_1, 255.0F * a));
      // точка бренда в цвет акцента
      ctx.drawText(brand, ".", x + PAD + brand.width("forgotten"), y + 14.0F, col(ACCENT, 255.0F * a));
      // за названием можно таскать окно
      this.hits.add(new Hit(x, y, SIDEBAR_W, HEAD_H, this::startDrag, null, null));
      Font name = Fonts.MEDIUM.getFont(7.0F);
      Font meta = Fonts.REGULAR.getFont(5.5F);
      Category current = this.query.isEmpty() ? category : null;
      float cy = y + HEAD_H + 4.0F;

      for (Category cat : Category.values()) {
         if (cat == Category.THEMES) {
            continue;
         }

         boolean sel = cat == current;
         boolean hover = GuiUtil.isHovered(x + 6.0F, cy, SIDEBAR_W - 12.0F, CAT_H - 2.0F, this.mouseX, this.mouseY);
         float hv = this.smooth("cat_h_" + cat, hover ? 1.0F : 0.0F, 0.3F);
         float sv = this.smooth("cat_s_" + cat, sel ? 1.0F : 0.0F, 0.3F);
         if (sv > 0.01F || hv > 0.01F) {
            DrawUtil.drawRoundedRect(m, x + 6.0F, cy, SIDEBAR_W - 12.0F, CAT_H - 2.0F, BorderRadius.all(6.0F), white((9.0F * hv + 13.0F * sv) * a));
         }

         if (sv > 0.01F) {
            DrawUtil.drawRoundedRect(m, x + 6.0F, cy + 7.0F, 2.0F, CAT_H - 16.0F, BorderRadius.all(1.0F), col(ACCENT, 255.0F * sv * a));
         }

         SpaceScene.Planet planet = this.scene.planetFor(cat);
         this.scene.drawIcon(m, planet, x + 20.0F, cy + (CAT_H - 2.0F) / 2.0F, 4.5F, a);
         ctx.drawText(name, cat.getName(), x + 30.0F, cy + 4.0F, col(TEXT_2.mix(TEXT_1, Math.max(sv, hv * 0.6F)), 255.0F * a));
         ctx.drawText(meta, planet.name, x + 30.0F, cy + 13.0F, col(TEXT_3, 255.0F * a));
         final Category target = cat;
         this.hits.add(new Hit(x + 6.0F, cy, SIDEBAR_W - 12.0F, CAT_H - 2.0F, () -> {
            category = target;
            this.query = "";
            this.searchFocus = false;
            this.scroll.put("modules", 0.0F);
         }, null, null));
         cy += CAT_H;
      }

      int on = 0;
      int total = 0;

      for (Module module : Pain.getInstance().getModuleManager().getModules()) {
         if (module.getCategory() != Category.THEMES) {
            ++total;
            if (module.isEnabled()) {
               ++on;
            }
         }
      }

      ctx.drawText(meta, "Включено " + on + " из " + total, x + PAD, y + h - 13.0F, col(TEXT_3, 255.0F * a));
   }

   private void startDrag() {
      this.dragging = true;
      this.dragDX = this.mouseX - winX;
      this.dragDY = this.mouseY - winY;
   }

   private void drawHeader(CustomDrawContext ctx, MatrixStack m, float x, float y, float w, float a) {
      String title = this.query.isEmpty() ? category.getName() : "Поиск";
      ctx.drawText(Fonts.MEDIUM.getFont(9.0F), title, x + PAD, y + 13.0F, col(TEXT_1, 255.0F * a));
      this.hits.add(new Hit(x, y, w, HEAD_H, this::startDrag, null, null));
      float fw = Math.min(92.0F, w * 0.48F);
      float fx = x + w - fw - PAD;
      float fy = y + 10.0F;
      float fh = 16.0F;
      float focus = this.smooth("search_focus", this.searchFocus ? 1.0F : 0.0F, 0.3F);
      DrawUtil.drawRoundedRect(m, fx, fy, fw, fh, BorderRadius.all(4.0F), white((10.0F + 4.0F * focus) * a));
      if (focus > 0.01F) {
         DrawUtil.drawRoundedBorder(m, fx, fy, fw, fh, -0.5F, BorderRadius.all(4.0F), col(ACCENT, 120.0F * focus * a));
      }

      Font font = Fonts.REGULAR.getFont(6.0F);
      boolean empty = this.query.isEmpty();
      String shown = empty && !this.searchFocus ? "Поиск" : this.query + (this.searchFocus && System.currentTimeMillis() % 1000L < 520L ? "|" : "");
      ctx.drawText(font, fit(font, shown, fw - 12.0F), fx + 6.0F, fy + 5.5F, col(empty && !this.searchFocus ? TEXT_3 : TEXT_1, 255.0F * a));
      this.hits.add(new Hit(fx, fy, fw, fh, () -> {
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

      out.sort((first, second) -> first.getName().compareToIgnoreCase(second.getName()));
      return out;
   }

   private void drawModules(CustomDrawContext ctx, MatrixStack m, float x, float y, float w, float h, float a) {
      List<Module> list = this.modules();
      float top = y;
      float bottom = y + h;
      if (list.isEmpty()) {
         Font font = Fonts.REGULAR.getFont(6.0F);
         String text = "Ничего не нашлось";
         ctx.drawText(font, text, x + PAD, y + 8.0F, col(TEXT_3, 255.0F * a));
         return;
      }

      float content = (float)list.size() * (ROW_H + 2.0F);
      float max = Math.max(0.0F, content - h);
      float sc = MathHelper.clamp(this.scroll.getOrDefault("modules", 0.0F), -max, 0.0F);
      this.scroll.put("modules", sc);
      float shown = this.smooth("modules_scroll", sc, 0.35F);
      ctx.enableScissor((int)x, (int)top, (int)(x + w), (int)bottom);
      float ry = top + shown;

      for (Module module : list) {
         if (ry + ROW_H >= top && ry <= bottom) {
            this.drawRow(ctx, m, module, x + 6.0F, ry, w - 12.0F, a, top, bottom);
         }

         ry += ROW_H + 2.0F;
      }

      ctx.disableScissor();
      this.hits.add(new Hit(x, top, w, h, null, null, null).scroll("modules"));
   }

   private void drawRow(CustomDrawContext ctx, MatrixStack m, Module module, float x, float y, float w, float a, float top, float bottom) {
      boolean hover = this.mouseY >= top && this.mouseY <= bottom && GuiUtil.isHovered(x, y, w, ROW_H, this.mouseX, this.mouseY);
      float hv = this.smooth("row_h_" + module.getName(), hover ? 1.0F : 0.0F, 0.3F);
      float sel = this.smooth("row_s_" + module.getName(), this.selected == module ? 1.0F : 0.0F, 0.3F);
      if (hv > 0.01F || sel > 0.01F) {
         DrawUtil.drawRoundedRect(m, x, y, w, ROW_H, BorderRadius.all(6.0F), white((8.0F * hv + 12.0F * sel) * a));
      }

      float on = module.getAnimation().getValue();
      Font name = Fonts.MEDIUM.getFont(7.0F);
      Font meta = Fonts.REGULAR.getFont(5.5F);
      boolean binding = this.bindingModule == module;
      String label = binding ? "Нажми клавишу" : module.getName();
      ctx.drawText(name, fit(name, label, w - 48.0F), x + 6.0F, y + 5.0F, col(binding ? ACCENT : TEXT_2.mix(TEXT_1, Math.max(on, hv * 0.6F)), 255.0F * a));
      String desc = module.getInfo() != null ? module.getInfo().description() : "";
      if (!this.query.isEmpty()) {
         desc = module.getCategory().getName() + ", " + desc;
      }

      float switchX = x + w - 22.0F;
      float textRight = switchX - 6.0F;
      String key = module.getKeyCode() > 0 && !binding ? Keyboard.getKeyName(module.getKeyCode()) : null;
      if (key != null) {
         float kw = meta.width(key) + 6.0F;
         float kx = switchX - 6.0F - kw;
         DrawUtil.drawRoundedBorder(m, kx, y + 8.5F, kw, 9.0F, -0.5F, BorderRadius.all(3.0F), white(36.0F * a));
         ctx.drawText(meta, key, kx + 3.0F, y + 11.0F, col(TEXT_2, 255.0F * a));
         textRight = kx - 4.0F;
      }

      ctx.drawText(meta, fit(meta, desc, textRight - x - 6.0F), x + 6.0F, y + 15.0F, col(TEXT_3, 255.0F * a));
      this.drawSwitch(m, switchX, y + 8.5F, on, a);
      this.hits.add(new Hit(x, y, w, ROW_H, module::toggle, () -> this.select(module), () -> {
         this.bindingModule = module;
         this.bindingKey = null;
      }).clip(top, bottom));
   }

   private void drawSwitch(MatrixStack m, float x, float y, float on, float a) {
      DrawUtil.drawRoundedRect(m, x, y, 16.0F, 9.0F, BorderRadius.all(4.5F), white(26.0F * a).mix(col(ACCENT, 255.0F * a), on));
      ColorRGBA knob = new ColorRGBA(206, 210, 220).mix(ON_ACCENT, on);
      DrawUtil.drawRoundedRect(m, x + 1.5F + 7.0F * on, y + 1.5F, 6.0F, 6.0F, BorderRadius.all(3.0F), col(knob, 255.0F * a));
   }

   private void select(Module module) {
      if (this.selected == module) {
         this.selected = null;
      } else {
         this.selected = module;
         this.scroll.put("settings", 0.0F);
      }
   }

   // ───────────────────────────── настройки выбранного модуля ─────────────────────────────

   private void drawSettings(CustomDrawContext ctx, MatrixStack m, float x, float y, float w, float h, float a) {
      Module module = this.selected;
      Font meta = Fonts.REGULAR.getFont(6.0F);
      if (module == null) {
         ctx.drawText(meta, "Настройки модуля", x + PAD, y + 15.0F, col(TEXT_2, 255.0F * a));
         ctx.drawText(meta, "откроются по ПКМ", x + PAD, y + 24.0F, col(TEXT_3, 255.0F * a));
         return;
      }

      Font title = Fonts.MEDIUM.getFont(8.0F);
      ctx.drawText(title, fit(title, module.getName(), w - PAD * 2.0F - 22.0F), x + PAD, y + 13.0F, col(TEXT_1, 255.0F * a));
      float on = module.getAnimation().getValue();
      this.drawSwitch(m, x + w - PAD - 16.0F, y + 12.5F, on, a);
      this.hits.add(new Hit(x + w - PAD - 20.0F, y + 8.0F, 24.0F, 18.0F, module::toggle, null, null));
      Font small = Fonts.REGULAR.getFont(5.5F);
      String bind = this.bindingModule == module ? "Нажми клавишу" : module.getKeyCode() > 0 && Keyboard.getKeyName(module.getKeyCode()) != null ? "Бинд: " + Keyboard.getKeyName(module.getKeyCode()) : "Без бинда";
      ctx.drawText(small, bind, x + PAD, y + 24.0F, col(this.bindingModule == module ? ACCENT : TEXT_3, 255.0F * a));
      this.hits.add(new Hit(x + PAD, y + 21.0F, small.width(bind) + 4.0F, 10.0F, () -> {
         this.bindingModule = module;
         this.bindingKey = null;
      }, () -> module.setKeyCode(-1), null));
      DrawUtil.drawRect(m, x + PAD, y + HEAD_H, w - PAD * 2.0F, 0.5F, white(16.0F * a));
      float top = y + HEAD_H + 4.0F;
      float bottom = y + h - 8.0F;
      List<Setting> settings = new ArrayList<>();

      for (Setting s : module.getSettings()) {
         if (s.isVisible()) {
            settings.add(s);
         }
      }

      if (settings.isEmpty()) {
         ctx.drawText(meta, "У модуля нет настроек", x + PAD, top + 6.0F, col(TEXT_3, 255.0F * a));
         return;
      }

      float content = 0.0F;

      for (Setting s : settings) {
         content += this.settingHeight(s);
      }

      float max = Math.max(0.0F, content - (bottom - top));
      float sc = MathHelper.clamp(this.scroll.getOrDefault("settings", 0.0F), -max, 0.0F);
      this.scroll.put("settings", sc);
      float shown = this.smooth("settings_scroll", sc, 0.35F);
      ctx.enableScissor((int)x, (int)top, (int)(x + w), (int)bottom);
      float sy = top + shown;

      for (Setting s : settings) {
         float sh = this.settingHeight(s);
         if (sy + sh >= top && sy <= bottom) {
            this.drawSetting(ctx, m, s, x + PAD, sy, w - PAD * 2.0F, a, top, bottom);
         }

         sy += sh;
      }

      ctx.disableScissor();
      this.hits.add(new Hit(x, top, w, bottom - top, null, null, null).scroll("settings"));
   }

   private float settingHeight(Setting s) {
      if (s instanceof NumberSetting) {
         return 22.0F;
      } else if (s instanceof MultiBooleanSetting multi) {
         return 14.0F + 11.0F * (float)multi.getBooleanSettings().size();
      } else if (s instanceof ColorSetting color && this.openColors.contains(color)) {
         return 26.0F;
      }

      return 16.0F;
   }

   private void drawSetting(CustomDrawContext ctx, MatrixStack m, Setting s, float x, float y, float w, float a, float top, float bottom) {
      Font font = Fonts.REGULAR.getFont(6.0F);
      ColorRGBA text = col(TEXT_2, 255.0F * a);
      ColorRGBA strong = col(TEXT_1, 255.0F * a);
      String name = fit(font, s.getName(), w - 40.0F);
      if (s instanceof BooleanSetting bool) {
         float on = this.smooth(bool, bool.isEnabled() ? 1.0F : 0.0F, 0.3F);
         ctx.drawText(font, name, x, y + 5.0F, text.mix(strong, on));
         this.drawSwitch(m, x + w - 16.0F, y + 3.5F, on, a);
         this.hits.add(new Hit(x, y, w, 16.0F, () -> bool.setEnabled(!bool.isEnabled()), null, null).clip(top, bottom));
      } else if (s instanceof NumberSetting num) {
         ctx.drawText(font, name, x, y + 3.0F, text);
         String value = format(num);
         ctx.drawText(font, value, x + w - font.width(value), y + 3.0F, strong);
         if (this.slider == num) {
            this.sliderX = x;
            this.sliderW = w;
            this.applySlider();
         }

         float range = num.getMax() - num.getMin();
         float pct = range <= 0.0F ? 0.0F : (num.getCurrent() - num.getMin()) / range;
         float shown = this.smooth(num, pct, 0.4F);
         DrawUtil.drawRoundedRect(m, x, y + 14.0F, w, 2.0F, BorderRadius.all(1.0F), white(24.0F * a));
         DrawUtil.drawRoundedRect(m, x, y + 14.0F, Math.max(2.0F, w * shown), 2.0F, BorderRadius.all(1.0F), col(ACCENT, 255.0F * a));
         DrawUtil.drawRoundedRect(m, x + w * shown - 3.0F, y + 12.0F, 6.0F, 6.0F, BorderRadius.all(3.0F), col(TEXT_1, 255.0F * a));
         final float fx = x;
         final float fw = w;
         this.hits.add(new Hit(x - 3.0F, y + 9.0F, w + 6.0F, 12.0F, () -> {
            this.slider = num;
            this.sliderX = fx;
            this.sliderW = fw;
            this.applySlider();
         }, null, null).clip(top, bottom));
      } else if (s instanceof ModeSetting mode) {
         ctx.drawText(font, name, x, y + 5.0F, text);
         String value = fit(font, mode.get(), w * 0.55F);
         float vw = font.width(value);
         ctx.drawText(font, value, x + w - vw - 7.0F, y + 5.0F, strong);
         ctx.drawText(font, ">", x + w - 4.0F, y + 5.0F, col(TEXT_3, 255.0F * a));
         this.hits.add(new Hit(x, y, w, 16.0F, () -> cycle(mode, 1), () -> cycle(mode, -1), null).clip(top, bottom));
      } else if (s instanceof MultiBooleanSetting multi) {
         ctx.drawText(font, name, x, y + 3.0F, text);
         float ry = y + 13.0F;

         for (MultiBooleanSetting.Value v : multi.getBooleanSettings()) {
            float on = this.smooth(v, v.isEnabled() ? 1.0F : 0.0F, 0.3F);
            DrawUtil.drawRoundedRect(m, x, ry + 1.0F, 7.0F, 7.0F, BorderRadius.all(2.0F), white(18.0F * a).mix(col(ACCENT, 255.0F * a), on));
            ctx.drawText(font, fit(font, v.getName(), w - 12.0F), x + 11.0F, ry + 2.0F, text.mix(strong, on));
            this.hits.add(new Hit(x, ry, w, 10.5F, v::toggle, null, null).clip(top, bottom));
            ry += 11.0F;
         }
      } else if (s instanceof ColorSetting color) {
         ctx.drawText(font, name, x, y + 5.0F, text);
         DrawUtil.drawRoundedRect(m, x + w - 14.0F, y + 4.0F, 14.0F, 8.0F, BorderRadius.all(3.0F), color.getColor().withAlpha(255.0F * a));
         DrawUtil.drawRoundedBorder(m, x + w - 14.0F, y + 4.0F, 14.0F, 8.0F, -0.5F, BorderRadius.all(3.0F), white(40.0F * a));
         this.hits.add(new Hit(x, y, w, 16.0F, () -> {
            if (!this.openColors.remove(color)) {
               this.openColors.add(color);
            }
         }, () -> color.setColor(Pain.getInstance().getThemeManager().getCurrentTheme().getColor()), null).clip(top, bottom));
         if (this.openColors.contains(color)) {
            float hy = y + 17.0F;
            int steps = 24;

            for (int i = 0; i < steps; ++i) {
               ColorRGBA hue = ColorRGBA.fromHSB(((float)i + 0.5F) / (float)steps, 0.8F, 1.0F).withAlpha(255.0F * a);
               DrawUtil.drawRect(m, x + w * (float)i / (float)steps, hy, w / (float)steps + 0.3F, 5.0F, hue);
            }

            float hue = color.getColor().getHue();
            DrawUtil.drawRoundedRect(m, x + w * hue - 1.0F, hy - 1.0F, 2.0F, 7.0F, BorderRadius.all(1.0F), col(TEXT_1, 255.0F * a));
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
         ctx.drawText(font, name, x, y + 5.0F, text);
         String label = this.bindingKey == key ? "..." : key.getKeyCode() <= 0 ? "нет" : String.valueOf(Keyboard.getKeyName(key.getKeyCode()));
         Font small = Fonts.REGULAR.getFont(5.5F);
         float lw = small.width(label) + 6.0F;
         DrawUtil.drawRoundedBorder(m, x + w - lw, y + 3.5F, lw, 9.0F, -0.5F, BorderRadius.all(3.0F), white(36.0F * a));
         ctx.drawText(small, label, x + w - lw + 3.0F, y + 6.0F, strong);
         this.hits.add(new Hit(x, y, w, 16.0F, () -> {
            this.bindingKey = key;
            this.bindingModule = null;
         }, () -> key.setKeyCode(-1), null).clip(top, bottom));
      } else if (s instanceof StringSetting str) {
         boolean active = this.editing == str;
         String value = str.get() + (active && System.currentTimeMillis() % 1000L < 520L ? "|" : "");
         DrawUtil.drawRoundedRect(m, x, y + 2.0F, w, 12.0F, BorderRadius.all(4.0F), white((active ? 14.0F : 9.0F) * a));
         if (active) {
            DrawUtil.drawRoundedBorder(m, x, y + 2.0F, w, 12.0F, -0.5F, BorderRadius.all(4.0F), col(ACCENT, 120.0F * a));
         }

         boolean empty = str.get().isEmpty() && !active;
         ctx.drawText(font, fit(font, empty ? s.getName() : value, w - 10.0F), x + 5.0F, y + 5.5F, empty ? col(TEXT_3, 255.0F * a) : strong);
         this.hits.add(new Hit(x, y, w, 16.0F, () -> {
            this.editing = str;
            this.searchFocus = false;
         }, () -> str.set(""), null).clip(top, bottom));
      } else if (s instanceof ButtonSetting button) {
         DrawUtil.drawRoundedRect(m, x, y + 2.0F, w, 12.0F, BorderRadius.all(4.0F), white(14.0F * a));
         ctx.drawText(font, name, x + (w - font.width(name)) / 2.0F, y + 5.5F, strong);
         this.hits.add(new Hit(x, y, w, 16.0F, () -> {
            if (button.getRunnable() != null) {
               button.getRunnable().run();
            }
         }, null, null).clip(top, bottom));
      } else {
         ctx.drawText(font, name, x, y + 5.0F, col(TEXT_3, 255.0F * a));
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

      // мимо окна: можно взять планету и покрутить её как глобус
      if (button == 0 && this.scene.grab(this.mouseX, this.mouseY)) {
         spunOnce = true;
      }

      return true;
   }

   @Override
   public boolean mouseReleased(double mx, double my, int button) {
      this.dragging = false;
      this.scene.release();
      this.slider = null;
      this.hueDrag = null;
      return true;
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
      for (int i = this.hits.size() - 1; i >= 0; --i) {
         Hit hit = this.hits.get(i);
         if (hit.scrollKey != null && hit.contains(this.mouseX, this.mouseY)) {
            this.scroll.put(hit.scrollKey, this.scroll.getOrDefault(hit.scrollKey, 0.0F) + (float)vertical * 28.0F);
            return true;
         }
      }

      // колесо над планетой (не над окном) — приближение
      if (!this.overWindow() && this.scene.over(this.mouseX, this.mouseY)) {
         this.scene.zoom((float)vertical);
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
      if (chr < ' ' || chr == '§') {
         return true;
      }

      if (this.editing != null) {
         this.editing.set(this.editing.get() + chr);
      } else if (this.searchFocus) {
         this.query = this.query + chr;
         this.scroll.put("modules", 0.0F);
      } else if (Character.isLetterOrDigit(chr) && this.bindingModule == null && this.bindingKey == null) {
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
      this.scene.release();
      Menu.INSTANCE.setEnabled(false);
      mc.setScreen(null);
   }

   @Override
   public boolean shouldPause() {
      return false;
   }

   private boolean overWindow() {
      for (Hit hit : this.hits) {
         if (hit.contains(this.mouseX, this.mouseY)) {
            return true;
         }
      }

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
