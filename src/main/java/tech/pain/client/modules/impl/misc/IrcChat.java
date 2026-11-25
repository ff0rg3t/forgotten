package tech.pain.client.modules.impl.misc;

import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.client.modules.api.setting.impl.StringSetting;
import tech.pain.client.screens.irc.IrcScreen;

/** Чат IRC в игре. Включение открывает окно чата; соединение живёт, пока его не закроешь командой /quit. */
@ModuleAnnotation(
   name = "IRC",
   category = Category.MISC,
   description = "Чат IRC прямо в игре: сервер, порт, TLS, ник и канал в настройках"
)
public final class IrcChat extends Module {
   public static final IrcChat INSTANCE = new IrcChat();
   public final StringSetting server = new StringSetting("Сервер", "irc.libera.chat", 64);
   public final NumberSetting port = new NumberSetting("Порт", 6697.0F, 1.0F, 65535.0F, 1.0F);
   public final BooleanSetting tls = new BooleanSetting("TLS", true);
   public final StringSetting nick = new StringSetting("Ник", "ForgottenUser", 16);
   public final StringSetting channel = new StringSetting("Канал", "#pain", 48);

   private IrcChat() {
   }

   @Override
   public void onEnable() {
      super.onEnable();
      if (!(mc.currentScreen instanceof IrcScreen)) {
         mc.setScreen(new IrcScreen());
      }
   }

   @Override
   public void onDisable() {
      super.onDisable();
      if (mc.currentScreen instanceof IrcScreen) {
         mc.setScreen(null);
      }
   }
}
