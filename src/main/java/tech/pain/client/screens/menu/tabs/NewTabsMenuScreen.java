package tech.pain.client.screens.menu.tabs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector2f;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import tech.pain.Pain;
import tech.pain.base.font.Font;
import tech.pain.base.font.Fonts;
import tech.pain.base.theme.Theme;
import tech.pain.base.theme.ThemeManager;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.setting.Setting;
import tech.pain.client.modules.impl.render.Menu;
import tech.pain.utility.game.player.PlayerInventoryComponent;
import tech.pain.utility.render.display.Keyboard;
import tech.pain.utility.render.display.base.BorderRadius;
import tech.pain.utility.render.display.base.CustomDrawContext;
import tech.pain.utility.render.display.base.Gradient;
import tech.pain.utility.render.display.base.GuiUtil;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * Клик-гуи «New Tabs»: одно стеклянное окно, сверху вкладки категорий с бегущей плашкой, слева карточки
 * модулей, справа панель настроек выбранного модуля. ЛКМ по карточке — вкл/выкл (и показать настройки),
 * ПКМ — только настройки, СКМ — бинд. Tab / Shift+Tab листают вкладки, окно таскается за шапку.
 */
public class NewTabsMenuScreen extends TabsMenuScreen {
   private static final float WIN_W = 500.0F;
   private static final float WIN_H = 310.0F;
   private static final float HEADER = 30.0F;
   private static final float STRIP_H = 20.0F;
   private static final float SIDE_W = 172.0F;
   private static final float CARD_H = 32.0F;
   private static final float GAP = 6.0F;
   private static final ColorRGBA WHITE = new ColorRGBA(255, 255, 255);
   private static final ColorRGBA GREY = new ColorRGBA(150, 150, 162);
   // вкладка, выбранный модуль и сдвиг окна живут между открытиями меню
   private static Category tab = Category.COMBAT;
   private static Module selected;
   private static float offX;
   private static float offY;
   private long tabAt;
   private int tabDir = 1;
   private long selectedAt;
   private boolean dragging;
   private float dragX;
   private float dragY;

   @Override
   protected void draw(CustomDrawContext ctx) {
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
      float open = MathHelper.clamp((float)(System.currentTimeMillis() - this.openedAt) / 280.0F, 0.0F, 1.0F);
      float a = 1.0F - (1.0F - open) * (1.0F - open) * (1.0F - open);
      Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
       // Fullscreen blur здесь отключён: при проблеме с framebuffer он перекрывает GUI
       // затемнением, после чего панели становятся невидимыми.
       DrawUtil.drawRect(m, 0.0F, 0.0F, sw, sh, new ColorRGBA(0, 0, 0, 90.0F * a));
      float w = Math.min(WIN_W, sw - 24.0F);
      float h = Math.min(WIN_H, sh - 24.0F);
      if (this.dragging) {
         offX = this.mouseX - this.dragX;
         offY = this.mouseY - this.dragY;
      }

      float x = MathHelper.clamp((sw - w) / 2.0F + offX, 4.0F, Math.max(4.0F, sw - w - 4.0F));
      float y = MathHelper.clamp((sh - h) / 2.0F + offY, 4.0F, Math.max(4.0F, sh - h - 4.0F));
      // не даём сдвигу копиться за краем экрана
      offX = x - (sw - w) / 2.0F;
      offY = y - (sh - h) / 2.0F;
      y += (1.0F - a) * 12.0F;
      this.window(m, theme, x, y, w, h, a);
      this.header(ctx, m, theme, x, y, w, a);
      this.strip(ctx, m, theme, x + 10.0F, y + HEADER, w - 20.0F, a);
      float top = y + HEADER + STRIP_H + 8.0F;
      float bottom = y + h - 10.0F;
      if (tab == Category.THEMES && this.query.isEmpty()) {
         this.themes(ctx, m, x + 10.0F, top, w - 20.0F, bottom, a);
      } else {
         float sideX = x + w - 10.0F - SIDE_W;
         this.grid(ctx, m, theme, x + 10.0F, top, sideX - 8.0F - (x + 10.0F), bottom, a);
         this.side(ctx, m, theme, sideX, top, SIDE_W, bottom, a);
      }
   }

   private static float ease(long since, float ms) {
      float t = MathHelper.clamp((float)(System.currentTimeMillis() - since) / ms, 0.0F, 1.0F);
      return 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
   }

   private float hover(Object key, boolean on) {
      return this.smooth(key, on ? 1.0F : 0.0F, 0.25F);
   }

   private void window(MatrixStack m, Theme theme, float x, float y, float w, float h, float a) {
      BorderRadius r = BorderRadius.all(4.0F);
      DrawUtil.drawShadow(m, x, y + 3.0F, w, h, 30.0F, r, new ColorRGBA(0, 0, 0, 150.0F * a));
      DrawUtil.drawShadow(m, x, y, w, h, 40.0F, r, theme.getColor().withAlpha(26.0F * a));
      DrawUtil.drawBlur(m, x, y, w, h, 16.0F, r, new ColorRGBA(255, 255, 255, 255.0F * a));
      ColorRGBA top = new ColorRGBA(17, 17, 23, 222.0F * a);
      ColorRGBA low = new ColorRGBA(9, 9, 13, 238.0F * a);
      DrawUtil.drawRoundedRect(m, x, y, w, h, r, Gradient.of(top, low, top, low));
      ColorRGBA hi = new ColorRGBA(255, 255, 255, 15.0F * a);
      ColorRGBA clear = new ColorRGBA(255, 255, 255, 0);
      DrawUtil.drawRoundedRect(m, x + 1.0F, y + 1.0F, w - 2.0F, 26.0F, BorderRadius.top(9.0F, 9.0F), Gradient.of(hi, clear, hi, clear));
      DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.5F, r, new ColorRGBA(255, 255, 255, 24.0F * a));
   }

   private void header(CustomDrawContext ctx, MatrixStack m, Theme theme, float x, float y, float w, float a) {
      // вся шапка — ручка для перетаскивания; поиск добавлен позже и перехватывает клик первым
      this.hits.add(new Hit(x, y, w, HEADER, () -> {
         this.dragging = true;
         this.dragX = this.mouseX - offX;
         this.dragY = this.mouseY - offY;
      }, null, null));
      ColorRGBA c1 = theme.getColor().withAlpha(255.0F * a);
      ColorRGBA c2 = theme.getSecondColor().withAlpha(255.0F * a);
      float lx = x + 11.0F;
      float ly = y + 8.0F;
      DrawUtil.drawShadow(m, lx, ly, 14.0F, 14.0F, 9.0F, BorderRadius.all(4.0F), theme.getColor().withAlpha(100.0F * a));
      DrawUtil.drawRoundedRect(m, lx, ly, 14.0F, 14.0F, BorderRadius.all(4.0F), Gradient.of(c1, c2, c1, c2));
      Font logo = Fonts.LOGO.getFont(7.0F);
      ctx.drawText(logo, "f", lx + 7.0F - logo.width("f") / 2.0F, ly + 9.0F, new ColorRGBA(255, 255, 255, 255.0F * a));
      ctx.drawText(Fonts.LOGO.getFont(9.0F), "Forgotten", lx + 20.0F, y + 8.0F, new ColorRGBA(248, 248, 252, 255.0F * a));
      int on = 0;
      int total = 0;

      for (Module module : Pain.getInstance().getModuleManager().getModules()) {
         ++total;
         if (module.isEnabled()) {
            ++on;
         }
      }

      ctx.drawText(Fonts.REGULAR.getFont(5.5F), on + " из " + total + " модулей включено", lx + 20.0F, y + 18.5F, new ColorRGBA(170, 170, 182, 200.0F * a));
      float sw = 130.0F;
      float sh = 14.0F;
      float sx = x + w - 11.0F - sw;
      float sy = y + 8.0F;
      float hv = this.hover("nt_search", GuiUtil.isHovered(sx, sy, sw, sh, this.mouseX, this.mouseY));
      DrawUtil.drawRoundedRect(m, sx, sy, sw, sh, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, (9.0F + 6.0F * hv) * a));
      DrawUtil.drawRoundedBorder(m, sx, sy, sw, sh, -0.5F, BorderRadius.all(5.0F), this.searchFocus ? theme.getColor().withAlpha(190.0F * a) : new ColorRGBA(255, 255, 255, 14.0F * a));
      ctx.drawText(Fonts.LUPA.getFont(5.5F), "", sx + 6.0F, sy + 4.5F, new ColorRGBA(190, 190, 205, 200.0F * a));
      Font font = Fonts.REGULAR.getFont(6.3F);
      boolean empty = this.query.isEmpty();
      String shown = empty && !this.searchFocus ? "Поиск модулей..." : fit(font, this.query, sw - 26.0F) + (this.searchFocus && System.currentTimeMillis() % 1000L < 520L ? "_" : "");
      ctx.drawText(font, shown, sx + 15.0F, sy + 4.5F, empty ? new ColorRGBA(150, 150, 162, 230.0F * a) : new ColorRGBA(240, 240, 246, 255.0F * a));
      this.hits.add(new Hit(sx, sy, sw, sh, () -> {
         this.searchFocus = true;
         this.editing = null;
      }, () -> this.query = "", null));
   }

   private void strip(CustomDrawContext ctx, MatrixStack m, Theme theme, float sx, float sy, float sw, float a) {
      Category[] cats = Category.values();
      DrawUtil.drawRoundedRect(m, sx, sy, sw, STRIP_H, BorderRadius.all(6.0F), new ColorRGBA(255, 255, 255, 7.0F * a));
      DrawUtil.drawRoundedBorder(m, sx, sy, sw, STRIP_H, -0.5F, BorderRadius.all(6.0F), new ColorRGBA(255, 255, 255, 10.0F * a));
      float tw = (sw - 4.0F) / (float)cats.length;
      boolean searching = !this.query.isEmpty();
      // плашка едет за выбранной вкладкой; во время поиска гаснет
      float ix = this.smooth("nt_tab_x", sx + 2.0F + (float)tab.ordinal() * tw, 0.22F);
      float ia = this.smooth("nt_tab_a", searching ? 0.0F : 1.0F, 0.2F) * a;
      if (ia > 0.01F) {
         ColorRGBA k1 = theme.getColor().withAlpha(75.0F * ia);
         ColorRGBA k2 = theme.getSecondColor().withAlpha(45.0F * ia);
         DrawUtil.drawShadow(m, ix, sy + 2.0F, tw, STRIP_H - 4.0F, 10.0F, BorderRadius.all(5.0F), theme.getColor().withAlpha(70.0F * ia));
         DrawUtil.drawRoundedRect(m, ix, sy + 2.0F, tw, STRIP_H - 4.0F, BorderRadius.all(5.0F), Gradient.of(k1, k1, k2, k2));
         DrawUtil.drawRoundedBorder(m, ix, sy + 2.0F, tw, STRIP_H - 4.0F, -0.5F, BorderRadius.all(5.0F), theme.getColor().withAlpha(140.0F * ia));
      }

      Font icon = Fonts.ICONS.getFont(7.0F);
      Font name = Fonts.MEDIUM.getFont(6.8F);
      Font tiny = Fonts.MEDIUM.getFont(5.0F);

      for (int i = 0; i < cats.length; ++i) {
         Category cat = cats[i];
         float tx = sx + 2.0F + (float)i * tw;
         float hv = this.hover("nt_tabh_" + cat, GuiUtil.isHovered(tx, sy + 2.0F, tw, STRIP_H - 4.0F, this.mouseX, this.mouseY));
         float sel = this.smooth("nt_tabs_" + cat, cat == tab && !searching ? 1.0F : 0.0F, 0.25F);
         if (hv > 0.01F && sel < 0.99F) {
            DrawUtil.drawRoundedRect(m, tx, sy + 2.0F, tw, STRIP_H - 4.0F, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, 7.0F * hv * (1.0F - sel) * a));
         }

         int count = 0;
         if (cat != Category.THEMES) {
            for (Module module : Pain.getInstance().getModuleManager().getModules()) {
               if (module.getCategory() == cat && module.isEnabled()) {
                  ++count;
               }
            }
         }

         String badge = count > 0 ? String.valueOf(count) : null;
         float bw = badge == null ? 0.0F : tiny.width(badge) + 6.0F;
         float cw = icon.width(cat.getIcon()) + 4.0F + name.width(cat.getName()) + (badge == null ? 0.0F : bw + 3.0F);
         float cx = tx + (tw - cw) / 2.0F;
         ColorRGBA text = GREY.mix(WHITE, Math.max(sel, hv * 0.5F)).withAlpha(255.0F * a);
         ColorRGBA ic = GREY.mix(theme.getColor().mix(WHITE, 0.2F), Math.max(sel, hv * 0.4F)).withAlpha(255.0F * a);
         ctx.drawText(icon, cat.getIcon(), cx, sy + (STRIP_H - icon.height()) / 2.0F, ic);
         float nx = cx + icon.width(cat.getIcon()) + 4.0F;
         ctx.drawText(name, cat.getName(), nx, sy + (STRIP_H - name.height()) / 2.0F, text);
         if (badge != null) {
            float bx = nx + name.width(cat.getName()) + 3.0F;
            DrawUtil.drawRoundedRect(m, bx, sy + 6.0F, bw, 8.0F, BorderRadius.all(4.0F), theme.getColor().withAlpha((40.0F + 50.0F * sel) * a));
            ctx.drawText(tiny, badge, bx + 3.0F, sy + 8.0F, new ColorRGBA(255, 255, 255, 230.0F * a));
         }

         this.hits.add(new Hit(tx, sy + 2.0F, tw, STRIP_H - 4.0F, () -> this.selectTab(cat), null, null));
      }
   }

   private void selectTab(Category cat) {
      this.query = "";
      this.searchFocus = false;
      if (cat != tab) {
         this.tabDir = cat.ordinal() > tab.ordinal() ? 1 : -1;
         tab = cat;
         this.tabAt = System.currentTimeMillis();
      }
   }

   private void select(Module module) {
      if (selected != module) {
         selected = module;
         this.selectedAt = System.currentTimeMillis();
      }
   }

   private List<Module> list() {
      List<Module> out = new ArrayList<>();
      String q = this.query.toLowerCase(Locale.ROOT);

      for (Module module : Pain.getInstance().getModuleManager().getModules()) {
         if (q.isEmpty() ? module.getCategory() == tab : module.getName().toLowerCase(Locale.ROOT).contains(q)) {
            out.add(module);
         }
      }

      out.sort((l, r) -> l.getName().compareToIgnoreCase(r.getName()));
      return out;
   }

   /** Прокрутка с плавным догоном; возвращает показываемое смещение. */
   private float scrolled(Object key, float content, float view) {
      float max = Math.max(0.0F, content - view);
      float sc = MathHelper.clamp(this.scroll.getOrDefault(key, 0.0F), -max, 0.0F);
      this.scroll.put(key, sc);
      return this.smooth("nt_scroll_" + key, sc, 0.3F);
   }

   private void scrollbar(MatrixStack m, float bx, float top, float view, float content, float shown, float a) {
      if (content <= view + 0.5F) {
         return;
      }

      float bh = Math.max(14.0F, view * view / content);
      float by = top + (view - bh) * (-shown / (content - view));
      DrawUtil.drawRoundedRect(m, bx, by, 2.0F, bh, BorderRadius.all(1.0F), new ColorRGBA(255, 255, 255, 40.0F * a));
   }

   private void grid(CustomDrawContext ctx, MatrixStack m, Theme theme, float gx, float top, float gw, float bottom, float a) {
      List<Module> list = this.list();
      float e = ease(this.tabAt, 240.0F);
      float ga = a * e;
      float shift = (1.0F - e) * 16.0F * (float)this.tabDir;
      int cols = gw > 240.0F ? 2 : 1;
      float cw = (gw - GAP * (float)(cols - 1)) / (float)cols;
      int rows = (list.size() + cols - 1) / cols;
      float view = bottom - top;
      float content = (float)rows * (CARD_H + GAP) - GAP;
      Object key = this.query.isEmpty() ? tab : "search";
      float shown = this.scrolled(key, content, view);
      if (list.isEmpty()) {
         Font font = Fonts.MEDIUM.getFont(7.5F);
         String text = this.query.isEmpty() ? "Тут пока пусто" : "Ничего не найдено";
         ctx.drawText(font, text, gx + (gw - font.width(text)) / 2.0F, top + view / 2.0F - 4.0F, new ColorRGBA(160, 160, 172, 220.0F * ga));
      }

      ctx.enableScissor((int)gx - 2, (int)top, (int)(gx + gw + 2.0F), (int)bottom);

      for (int i = 0; i < list.size(); ++i) {
         float cx = gx + (float)(i % cols) * (cw + GAP) + shift;
         float cy = top + (float)(i / cols) * (CARD_H + GAP) + shown;
         if (cy + CARD_H >= top && cy <= bottom) {
            this.card(ctx, m, theme, list.get(i), cx, cy, cw, ga, top, bottom);
         }
      }

      ctx.disableScissor();
      this.scrollbar(m, gx + gw + 3.0F, top, view, content, shown, a);
      this.hits.add(new Hit(gx, top, gw, view, null, null, null).scroll(key));
   }

   private void card(CustomDrawContext ctx, MatrixStack m, Theme theme, Module module, float cx, float cy, float cw, float a, float top, float bottom) {
      boolean hov = this.mouseY >= top && this.mouseY <= bottom && GuiUtil.isHovered(cx, cy, cw, CARD_H, this.mouseX, this.mouseY);
      if (hov) {
         this.hovered = module;
      }

      String id = module.getName();
      float hv = this.hover("nt_h_" + id, hov);
      float sel = this.hover("nt_sel_" + id, selected == module);
      float on = module.getAnimation().getValue();
      BorderRadius r = BorderRadius.all(6.0F);
      DrawUtil.drawRoundedRect(m, cx, cy, cw, CARD_H, r, new ColorRGBA(255, 255, 255, (7.0F + 5.0F * hv) * a));
      if (on > 0.01F) {
         ColorRGBA from = theme.getColor().withAlpha(50.0F * on * a);
         ColorRGBA to = theme.getSecondColor().withAlpha(6.0F * on * a);
         DrawUtil.drawRoundedRect(m, cx, cy, cw, CARD_H, r, Gradient.of(from, from, to, to));
         DrawUtil.drawRoundedRect(m, cx + 0.5F, cy + 8.0F, 1.5F, CARD_H - 16.0F, BorderRadius.all(0.75F), theme.getColor().withAlpha(255.0F * on * a));
      }

      ColorRGBA rim = new ColorRGBA(255, 255, 255, 10.0F * a).mix(theme.getColor().withAlpha(90.0F * a), on).mix(new ColorRGBA(255, 255, 255, 110.0F * a), sel);
      DrawUtil.drawRoundedBorder(m, cx, cy, cw, CARD_H, -0.5F, r, rim);
      // переключатель
      float swW = 16.0F;
      float swH = 9.0F;
      float swX = cx + cw - 9.0F - swW;
      float swY = cy + (CARD_H - swH) / 2.0F;
      DrawUtil.drawRoundedRect(m, swX, swY, swW, swH, BorderRadius.all(4.5F), new ColorRGBA(255, 255, 255, 22.0F * a).mix(theme.getColor().withAlpha(235.0F * a), on));
      DrawUtil.drawShadow(m, swX + 1.5F + 7.0F * on, swY + 1.5F, 6.0F, 6.0F, 4.0F, BorderRadius.all(3.0F), new ColorRGBA(0, 0, 0, 90.0F * a));
      DrawUtil.drawRoundedRect(m, swX + 1.5F + 7.0F * on, swY + 1.5F, 6.0F, 6.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, 255.0F * a));
      float right = swX - 5.0F;
      String key = this.bindingModule == module ? "..." : module.getKeyCode() > 0 ? Keyboard.getKeyName(module.getKeyCode()) : null;
      if (key != null) {
         Font tiny = Fonts.MEDIUM.getFont(5.3F);
         float kw = tiny.width(key) + 7.0F;
         DrawUtil.drawRoundedRect(m, right - kw, cy + (CARD_H - 9.0F) / 2.0F, kw, 9.0F, BorderRadius.all(3.0F), this.bindingModule == module ? theme.getColor().withAlpha(90.0F * a) : new ColorRGBA(255, 255, 255, 14.0F * a));
         ctx.drawText(tiny, key, right - kw + 3.5F, cy + CARD_H / 2.0F - 2.0F, new ColorRGBA(210, 210, 222, 240.0F * a));
         right -= kw + 4.0F;
      }

      Font nf = Fonts.MEDIUM.getFont(7.5F);
      ColorRGBA text = new ColorRGBA(185, 185, 198).mix(WHITE, Math.max(on, hv * 0.6F)).withAlpha(255.0F * a);
      ctx.drawText(nf, fit(nf, id, right - cx - 10.0F), cx + 9.0F, cy + 8.0F, text);
      String desc = module.getInfo() == null || module.getInfo().description() == null ? "" : module.getInfo().description();
      if (!this.query.isEmpty()) {
         desc = module.getCategory().getName() + " · " + desc;
      }

      Font df = Fonts.REGULAR.getFont(5.5F);
      ctx.drawText(df, fit(df, desc, right - cx - 10.0F), cx + 9.0F, cy + 19.0F, new ColorRGBA(150, 150, 165, 215.0F * a));
      this.hits.add(new Hit(cx, cy, cw, CARD_H, () -> {
         module.toggle();
         this.select(module);
      }, () -> this.select(module), () -> {
         this.bindingModule = module;
         this.bindingKey = null;
      }).clip(top, bottom));
   }

   private void side(CustomDrawContext ctx, MatrixStack m, Theme theme, float sx, float top, float sw, float bottom, float a) {
      float h = bottom - top;
      DrawUtil.drawRoundedRect(m, sx, top, sw, h, BorderRadius.all(7.0F), new ColorRGBA(255, 255, 255, 6.0F * a));
      DrawUtil.drawRoundedBorder(m, sx, top, sw, h, -0.5F, BorderRadius.all(7.0F), new ColorRGBA(255, 255, 255, 11.0F * a));
      Module module = selected;
      float e = ease(this.selectedAt, 220.0F);
      float pa = a * e;
      float lift = (1.0F - e) * 6.0F;
      if (module == null) {
         this.placeholder(ctx, m, theme, sx, top, sw, h, a);
         return;
      }

      float px = sx + 9.0F;
      float pw = sw - 18.0F;
      float py = top + 9.0F + lift;
      Font tf = Fonts.SEMIBOLD.getFont(9.0F);
      ctx.drawText(tf, fit(tf, module.getName(), pw - 24.0F), px, py, new ColorRGBA(250, 250, 254, 255.0F * pa));
      float on = module.getAnimation().getValue();
      float swX = px + pw - 16.0F;
      DrawUtil.drawRoundedRect(m, swX, py, 16.0F, 9.0F, BorderRadius.all(4.5F), new ColorRGBA(255, 255, 255, 22.0F * pa).mix(theme.getColor().withAlpha(235.0F * pa), on));
      DrawUtil.drawRoundedRect(m, swX + 1.5F + 7.0F * on, py + 1.5F, 6.0F, 6.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, 255.0F * pa));
      this.hits.add(new Hit(swX - 2.0F, py - 2.0F, 20.0F, 13.0F, module::toggle, null, null));
      py += 14.0F;
      Font df = Fonts.REGULAR.getFont(6.0F);
      String desc = module.getInfo() == null || module.getInfo().description() == null ? "" : module.getInfo().description();

      for (String line : wrap(df, desc, pw, 3)) {
         ctx.drawText(df, line, px, py, new ColorRGBA(165, 165, 178, 225.0F * pa));
         py += 8.0F;
      }

      py += 3.0F;
      Font cf = Fonts.MEDIUM.getFont(6.0F);
      boolean binding = this.bindingModule == module;
      String bind = binding ? "Нажми клавишу..." : "Бинд: " + (module.getKeyCode() > 0 ? Keyboard.getKeyName(module.getKeyCode()) : "нет");
      float bw = cf.width(bind) + 12.0F;
      float bhv = this.hover("nt_bind", GuiUtil.isHovered(px, py, bw, 11.0F, this.mouseX, this.mouseY));
      DrawUtil.drawRoundedRect(m, px, py, bw, 11.0F, BorderRadius.all(4.0F), binding ? theme.getColor().withAlpha(80.0F * pa) : new ColorRGBA(255, 255, 255, (11.0F + 8.0F * bhv) * pa));
      ctx.drawText(cf, bind, px + 6.0F, py + 3.0F, new ColorRGBA(225, 225, 235, 245.0F * pa));
      this.hits.add(new Hit(px, py, bw, 11.0F, () -> {
         this.bindingModule = module;
         this.bindingKey = null;
      }, () -> module.setKeyCode(-1), null));
      String cat = module.getCategory().getName();
      float catW = cf.width(cat) + 12.0F;
      DrawUtil.drawRoundedRect(m, px + bw + 4.0F, py, catW, 11.0F, BorderRadius.all(4.0F), new ColorRGBA(255, 255, 255, 7.0F * pa));
      ctx.drawText(cf, cat, px + bw + 10.0F, py + 3.0F, new ColorRGBA(160, 160, 172, 230.0F * pa));
      py += 16.0F;
      ColorRGBA line = new ColorRGBA(255, 255, 255, 16.0F * pa);
      ColorRGBA clear = new ColorRGBA(255, 255, 255, 0);
      DrawUtil.drawRoundedRect(m, px, py, pw / 2.0F, 0.6F, BorderRadius.ZERO, Gradient.of(clear, clear, line, line));
      DrawUtil.drawRoundedRect(m, px + pw / 2.0F, py, pw / 2.0F, 0.6F, BorderRadius.ZERO, Gradient.of(line, line, clear, clear));
      py += 5.0F;
      List<Setting> settings = this.visibleSettings(module);
      float listTop = py;
      float listBottom = bottom - 5.0F;
      if (settings.isEmpty()) {
         Font font = Fonts.REGULAR.getFont(6.5F);
         String text = "У модуля нет настроек";
         ctx.drawText(font, text, sx + (sw - font.width(text)) / 2.0F, listTop + 14.0F, new ColorRGBA(150, 150, 162, 210.0F * pa));
         return;
      }

      float content = 0.0F;

      for (Setting s : settings) {
         content += this.settingHeight(s) + 2.0F;
      }

      float view = listBottom - listTop;
      Object key = "set_" + module.getName();
      float shown = this.scrolled(key, content, view);
      ctx.enableScissor((int)sx, (int)listTop, (int)(sx + sw), (int)listBottom);
      float yy = listTop + shown;

      for (Setting s : settings) {
         float sh = this.settingHeight(s);
         if (yy + sh >= listTop && yy <= listBottom) {
            this.drawSetting(ctx, m, theme, s, px, yy, pw - 3.0F, pa, listTop, listBottom);
         }

         yy += sh + 2.0F;
      }

      ctx.disableScissor();
      this.scrollbar(m, sx + sw - 5.0F, listTop, view, content, shown, pa);
      this.hits.add(new Hit(sx, listTop, sw, view, null, null, null).scroll(key));
   }

   private void placeholder(CustomDrawContext ctx, MatrixStack m, Theme theme, float sx, float top, float sw, float h, float a) {
      float cx = sx + sw / 2.0F;
      float y = top + h * 0.22F;
      Category cat = this.query.isEmpty() ? tab : Category.MISC;
      Font big = Fonts.ICONS.getFont(18.0F);
      DrawUtil.drawShadow(m, cx - 14.0F, y - 4.0F, 28.0F, 28.0F, 18.0F, BorderRadius.all(14.0F), theme.getColor().withAlpha(45.0F * a));
      ctx.drawText(big, cat.getIcon(), cx - big.width(cat.getIcon()) / 2.0F, y, theme.getColor().mix(WHITE, 0.15F).withAlpha(200.0F * a));
      y += 30.0F;
      Font title = Fonts.MEDIUM.getFont(8.0F);
      String t = "Выбери модуль";
      ctx.drawText(title, t, cx - title.width(t) / 2.0F, y, new ColorRGBA(240, 240, 246, 245.0F * a));
      y += 14.0F;
      Font hint = Fonts.REGULAR.getFont(6.0F);
      String[] lines = {"ЛКМ — вкл/выкл и настройки", "ПКМ — только настройки", "СКМ — бинд, Del — сброс", "Tab — следующая вкладка"};

      for (String line : lines) {
         ctx.drawText(hint, line, cx - hint.width(line) / 2.0F, y, new ColorRGBA(150, 150, 164, 220.0F * a));
         y += 9.0F;
      }

   }

   private void themes(CustomDrawContext ctx, MatrixStack m, float tx, float top, float tw, float bottom, float a) {
      ThemeManager tm = Pain.getInstance().getThemeManager();
      List<Theme> list = tm.getThemes();
      float e = ease(this.tabAt, 240.0F);
      float ga = a * e;
      float shift = (1.0F - e) * 16.0F * (float)this.tabDir;
      int cols = 3;
      float ch = 42.0F;
      float cw = (tw - GAP * (float)(cols - 1)) / (float)cols;
      int rows = (list.size() + cols - 1) / cols;
      float view = bottom - top;
      float content = (float)rows * (ch + GAP) - GAP;
      float shown = this.scrolled("themes", content, view);
      Theme current = tm.getCurrentTheme();
      ctx.enableScissor((int)tx - 2, (int)top, (int)(tx + tw + 2.0F), (int)bottom);

      for (int i = 0; i < list.size(); ++i) {
         Theme t = list.get(i);
         float x = tx + (float)(i % cols) * (cw + GAP) + shift;
         float y = top + (float)(i / cols) * (ch + GAP) + shown;
         if (y + ch < top || y > bottom) {
            continue;
         }

         boolean hov = this.mouseY >= top && this.mouseY <= bottom && GuiUtil.isHovered(x, y, cw, ch, this.mouseX, this.mouseY);
         float hv = this.hover("nt_th_" + t.getName(), hov);
         float act = this.hover("nt_ta_" + t.getName(), t == current);
         ColorRGBA a1 = new ColorRGBA(t.getColor1()).withAlpha(255.0F * ga);
         ColorRGBA a2 = new ColorRGBA(t.getColor2()).withAlpha(255.0F * ga);
         DrawUtil.drawRoundedRect(m, x, y, cw, ch, BorderRadius.all(6.0F), new ColorRGBA(255, 255, 255, (7.0F + 6.0F * hv) * ga));
         if (act > 0.01F) {
            DrawUtil.drawShadow(m, x, y, cw, ch, 12.0F, BorderRadius.all(6.0F), a1.withAlpha(60.0F * act * ga));
         }

         DrawUtil.drawRoundedBorder(m, x, y, cw, ch, -0.5F, BorderRadius.all(6.0F), new ColorRGBA(255, 255, 255, 12.0F * ga).mix(a1.withAlpha(220.0F * ga), act));
         DrawUtil.drawRoundedRect(m, x + 5.0F, y + 5.0F, cw - 10.0F, 20.0F, BorderRadius.all(4.0F), Gradient.of(a1, a1, a2, a2));
         Font font = Fonts.MEDIUM.getFont(6.8F);
         ctx.drawText(font, fit(font, t.getName(), cw - 22.0F), x + 7.0F, y + 30.0F, GREY.mix(WHITE, Math.max(act, hv * 0.6F)).withAlpha(255.0F * ga));
         if (act > 0.01F) {
            DrawUtil.drawRoundedRect(m, x + cw - 12.0F, y + 30.5F, 5.0F, 5.0F, BorderRadius.all(2.5F), a1.withAlpha(255.0F * act * ga));
         }

         this.hits.add(new Hit(x, y, cw, ch, () -> {
            Theme cur = tm.getCurrentTheme();
            if (cur != t) {
               t.getAnimation().setValue(0.0F);
               t.startAnimation(cur.getColor1(), cur.getColor2());
               tm.setCurrentTheme(t);
            }
         }, null, null).clip(top, bottom));
      }

      ctx.disableScissor();
      this.scrollbar(m, tx + tw + 3.0F, top, view, content, shown, a);
      this.hits.add(new Hit(tx, top, tw, view, null, null, null).scroll("themes"));
   }

   private static List<String> wrap(Font font, String text, float max, int limit) {
      List<String> out = new ArrayList<>();
      String cur = "";
      boolean cut = false;

      for (String word : text.split(" ")) {
         String next = cur.isEmpty() ? word : cur + " " + word;
         if (font.width(next) > max && !cur.isEmpty()) {
            out.add(cur);
            cur = word;
            if (out.size() == limit) {
               cut = true;
               cur = "";
               break;
            }
         } else {
            cur = next;
         }
      }

      if (!cur.isEmpty()) {
         out.add(fit(font, cur, max));
      }

      if (cut) {
         int last = out.size() - 1;
         out.set(last, fit(font, out.get(last) + " ...", max));
      }

      return out;
   }

   @Override
   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      if (keyCode == GLFW.GLFW_KEY_TAB && this.editing == null && this.bindingModule == null && this.bindingKey == null) {
         Category[] all = Category.values();
         int dir = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1;
         this.selectTab(all[Math.floorMod(tab.ordinal() + dir, all.length)]);
         this.tabDir = dir;
         return true;
      }

      return super.keyPressed(keyCode, scanCode, modifiers);
   }

   @Override
   public boolean mouseReleased(double mx, double my, int button) {
      this.dragging = false;
      return super.mouseReleased(mx, my, button);
   }

   @Override
   public void close() {
      this.dragging = false;
      super.close();
   }
}
