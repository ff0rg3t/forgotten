package tech.pain.client.screens.irc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import tech.pain.Pain;
import tech.pain.base.font.Font;
import tech.pain.base.font.Fonts;
import tech.pain.base.irc.IrcConnection;
import tech.pain.base.irc.IrcConnection.IrcLine;
import tech.pain.base.theme.Theme;
import tech.pain.client.modules.impl.misc.IrcChat;
import tech.pain.utility.render.display.base.BorderRadius;
import tech.pain.utility.render.display.base.CustomDrawContext;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * Окно IRC: история канала, строка ввода и команды /join, /nick, /clear, /quit.
 * Esc закрывает окно, но соединение остаётся — вернуться можно тем же модулем.
 */
public class IrcScreen extends Screen {
   private static final float MAX_W = 560.0F;
   private static final float MAX_H = 340.0F;
   private static final float HEADER = 26.0F;
   private static final float INPUT_H = 20.0F;
   private static final float LINE_H = 9.0F;
   private static final int MAX_INPUT = 400;
   private final StringBuilder input = new StringBuilder();
   private final long openedAt = System.currentTimeMillis();
   private int scroll;

   public IrcScreen() {
      super(Text.of("IRC"));
   }

   @Override
   protected void init() {
      IrcConnection irc = IrcConnection.INSTANCE;
      IrcChat cfg = IrcChat.INSTANCE;
      // подключаемся, если ещё не подключены и не подключаемся сейчас
      if (!irc.connected() && !irc.state().startsWith("подключение")) {
         irc.connect(cfg.server.get(), (int)cfg.port.getCurrent(), cfg.tls.isEnabled(), cfg.nick.get(), cfg.channel.get());
      }
   }

   @Override
   public void render(DrawContext context, int mouseX, int mouseY, float delta) {
      CustomDrawContext ctx = CustomDrawContext.of(context);
      MatrixStack m = ctx.getMatrices();
      Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
      IrcConnection irc = IrcConnection.INSTANCE;
      float sw = (float)this.width;
      float sh = (float)this.height;
      float open = Math.min(1.0F, (float)(System.currentTimeMillis() - this.openedAt) / 200.0F);
      float pw = Math.min(MAX_W, sw - 40.0F);
      float ph = Math.min(MAX_H, sh - 40.0F);
      float px = (sw - pw) / 2.0F;
      float py = (sh - ph) / 2.0F + (1.0F - open) * 8.0F;
      float a = open;

      DrawUtil.drawRect(m, 0.0F, 0.0F, sw, sh, new ColorRGBA(0, 0, 0, 110.0F * a));
      BorderRadius r = BorderRadius.all(4.0F);
      DrawUtil.drawShadow(m, px, py + 3.0F, pw, ph, 24.0F, r, new ColorRGBA(0, 0, 0, 150.0F * a));
      DrawUtil.drawRoundedRect(m, px, py, pw, ph, r, new ColorRGBA(12, 12, 17, 236.0F * a));
      DrawUtil.drawRoundedBorder(m, px, py, pw, ph, -0.5F, r, new ColorRGBA(255, 255, 255, 24.0F * a));

      // шапка: название, канал и состояние подключения
      Font title = Fonts.MEDIUM.getFont(8.5F);
      Font small = Fonts.REGULAR.getFont(6.0F);
      ctx.drawText(title, "IRC", px + 12.0F, py + 8.5F, new ColorRGBA(246, 246, 250, 255.0F * a));
      String channel = irc.channel().isEmpty() ? "канал не выбран" : irc.channel();
      String sub = channel + "  ·  " + irc.state();
      float subX = px + 12.0F + title.width("IRC") + 8.0F;
      String hint = "Esc — закрыть";
      ctx.drawText(small, fit(small, sub, pw - (subX - px) - small.width(hint) - 24.0F), subX, py + 10.0F, new ColorRGBA(160, 160, 176, 230.0F * a));
      ctx.drawText(small, hint, px + pw - 12.0F - small.width(hint), py + 10.0F, new ColorRGBA(120, 120, 136, 220.0F * a));
      DrawUtil.drawRect(m, px + 8.0F, py + HEADER, pw - 16.0F, 0.6F, new ColorRGBA(255, 255, 255, 18.0F * a));

      // история: строки собираются снизу вверх, scroll — сколько строк прокручено от низа
      float top = py + HEADER + 6.0F;
      float inputY = py + ph - INPUT_H - 8.0F;
      float bottom = inputY - 6.0F;
      float areaH = bottom - top;
      int maxRows = Math.max(1, (int)(areaH / LINE_H));
      List<Row> rows = rows(irc.history(), small, pw - 24.0F);
      this.scroll = Math.max(0, Math.min(this.scroll, Math.max(0, rows.size() - maxRows)));
      int end = rows.size() - this.scroll;
      int start = Math.max(0, end - maxRows);
      float y = top;
      for (int i = start; i < end; ++i) {
         Row row = rows.get(i);
         float x = px + 12.0F;
         if (!row.prefix.isEmpty()) {
            ctx.drawText(small, row.prefix, x, y, row.prefixColor.withAlpha(255.0F * a));
            x += small.width(row.prefix);
         }

         ctx.drawText(small, row.body, x, y, row.bodyColor.withAlpha(255.0F * a));
         y += LINE_H;
      }

      if (rows.isEmpty()) {
         ctx.drawText(small, "Пусто. Напиши что-нибудь или введи /join #канал", px + 12.0F, top, new ColorRGBA(130, 130, 146, 220.0F * a));
      }

      // строка ввода
      float ix = px + 8.0F;
      float iw = pw - 16.0F;
      boolean cursor = System.currentTimeMillis() % 1000L < 520L;
      DrawUtil.drawRoundedRect(m, ix, inputY, iw, INPUT_H, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, 12.0F * a));
      DrawUtil.drawRoundedBorder(m, ix, inputY, iw, INPUT_H, -0.5F, BorderRadius.all(5.0F), theme.getColor().withAlpha(150.0F * a));
      Font inputFont = Fonts.REGULAR.getFont(6.8F);
      String text = this.input.toString();
      if (text.isEmpty()) {
         ctx.drawText(inputFont, "Сообщение или /join, /nick, /clear, /quit", ix + 7.0F, inputY + 6.0F, new ColorRGBA(120, 120, 136, 220.0F * a));
      } else {
         String shown = tail(inputFont, text, iw - 14.0F) + (cursor ? "_" : "");
         ctx.drawText(inputFont, shown, ix + 7.0F, inputY + 6.0F, new ColorRGBA(240, 240, 246, 255.0F * a));
      }
   }

   /** Строка для вывода: префикс (ник) и текст, перенесённый по ширине. */
   private static final class Row {
      final String prefix;
      final ColorRGBA prefixColor;
      final String body;
      final ColorRGBA bodyColor;

      Row(String prefix, ColorRGBA prefixColor, String body, ColorRGBA bodyColor) {
         this.prefix = prefix;
         this.prefixColor = prefixColor;
         this.body = body;
         this.bodyColor = bodyColor;
      }
   }

   private static List<Row> rows(List<IrcLine> history, Font font, float maxW) {
      List<Row> out = new ArrayList<>();
      int from = Math.max(0, history.size() - 300);
      for (IrcLine line : history.subList(from, history.size())) {
         if (line.system) {
            for (String part : wrap(font, line.text, maxW)) {
               out.add(new Row("", null, part, new ColorRGBA(130, 130, 146)));
            }

            continue;
         }

         String prefix = line.who + ": ";
         ColorRGBA nameColor = line.mine ? Pain.getInstance().getThemeManager().getCurrentTheme().getColor() : nickColor(line.who);
         float first = Math.max(40.0F, maxW - font.width(prefix));
         List<String> parts = wrap(font, line.text, first);
         for (int i = 0; i < parts.size(); ++i) {
            if (i == 0) {
               out.add(new Row(prefix, nameColor, parts.get(i), new ColorRGBA(228, 228, 236)));
            } else {
               out.add(new Row("", null, parts.get(i), new ColorRGBA(228, 228, 236)));
            }
         }
      }

      return out;
   }

   /** Цвет ника — стабильный по имени, чтобы собеседников было видно. */
   private static ColorRGBA nickColor(String nick) {
      float hue = (float)((nick.hashCode() & 0x7FFFFFFF) % 360) / 360.0F;
      return ColorRGBA.fromHSB(hue, 0.5F, 1.0F);
   }

   private static List<String> wrap(Font font, String text, float maxW) {
      List<String> out = new ArrayList<>();
      StringBuilder cur = new StringBuilder();
      for (int i = 0; i < text.length(); ++i) {
         char c = text.charAt(i);
         cur.append(c);
         if (font.width(cur.toString()) > maxW && cur.length() > 1) {
            cur.setLength(cur.length() - 1);
            out.add(cur.toString());
            cur.setLength(0);
            cur.append(c);
         }
      }

      if (cur.length() > 0 || out.isEmpty()) {
         out.add(cur.toString());
      }

      return out;
   }

   private static String fit(Font font, String text, float max) {
      if (font.width(text) <= max) {
         return text;
      }

      String t = text;
      while (t.length() > 1 && font.width(t + "...") > max) {
         t = t.substring(0, t.length() - 1);
      }

      return t + "...";
   }

   /** Хвост строки, который помещается в ширину: при вводе видно то, что печатаешь. */
   private static String tail(Font font, String text, float max) {
      String t = text;
      while (t.length() > 1 && font.width(t) > max) {
         t = t.substring(1);
      }

      return t;
   }

   @Override
   public boolean charTyped(char chr, int modifiers) {
      if (chr >= ' ' && chr != 127 && this.input.length() < MAX_INPUT) {
         this.input.append(chr);
      }

      return true;
   }

   @Override
   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
         this.close();
         return true;
      }

      if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
         if (this.input.length() > 0) {
            this.input.setLength(this.input.length() - 1);
         }

         return true;
      }

      if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
         this.submit();
         return true;
      }

      return super.keyPressed(keyCode, scanCode, modifiers);
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
      this.scroll += (int)Math.round(vertical * 3.0);
      if (this.scroll < 0) {
         this.scroll = 0;
      }

      return true;
   }

   private void submit() {
      String text = this.input.toString().trim();
      this.input.setLength(0);
      this.scroll = 0;
      if (text.isEmpty()) {
         return;
      }

      IrcConnection irc = IrcConnection.INSTANCE;
      if (!text.startsWith("/")) {
         irc.say(text);
         return;
      }

      String[] parts = text.split(" ", 2);
      String arg = parts.length > 1 ? parts[1].trim() : "";
      switch (parts[0].toLowerCase(java.util.Locale.ROOT)) {
         case "/join":
            if (arg.isEmpty()) {
               irc.add(IrcLine.system("пример: /join #pain"));
            } else {
               irc.join(arg.startsWith("#") || arg.startsWith("&") ? arg : "#" + arg);
            }
            break;
         case "/nick":
            if (arg.isEmpty()) {
               irc.add(IrcLine.system("пример: /nick new_name"));
            } else {
               irc.changeNick(arg);
            }
            break;
         case "/clear":
            irc.clear();
            break;
         case "/quit":
            irc.disconnect();
            irc.add(IrcLine.system("отключен"));
            break;
         default:
            irc.add(IrcLine.system("неизвестная команда: " + parts[0]));
      }
   }

   @Override
   public void close() {
      IrcChat.INSTANCE.setEnabled(false);
      super.close();
   }

   @Override
   public boolean shouldPause() {
      return false;
   }
}
