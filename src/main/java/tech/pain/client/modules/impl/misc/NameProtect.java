package tech.pain.client.modules.impl.misc;

import java.util.Collection;
import java.util.Iterator;
import tech.pain.Pain;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.StringSetting;

@ModuleAnnotation(
   name = "NameProtect",
   category = Category.MISC,
   description = "Защищает имена игроков"
)
public final class NameProtect extends Module {
   public static final NameProtect INSTANCE = new NameProtect();
   private final StringSetting customName = new StringSetting("Свой ник", "forgotten", 24);
   private final BooleanSetting hideFriends = new BooleanSetting("Скрыть друзей", false);

   private NameProtect() {
   }

   /** Ник, которым подменяем настоящий: по умолчанию forgotten, но можно вписать свой. */
   public String customNameValue() {
      String value = this.customName.get().trim();
      return value.isEmpty() ? "forgotten" : value;
   }

   public static String getCustomName() {
      Module module = INSTANCE;
      return module != null && module.isEnabled() ? INSTANCE.customNameValue() : mc.player.getNameForScoreboard();
   }

   public static String getCustomName(String originalName) {
      Module module = INSTANCE;
      if (module != null && module.isEnabled() && mc.player != null) {
         String me = mc.player.getNameForScoreboard();
         String shown = INSTANCE.customNameValue();
         if (originalName.contains(me)) {
            return originalName.replace(me, shown);
         } else {
            if (module instanceof NameProtect) {
               NameProtect nameProtect = (NameProtect)module;
               if (nameProtect.hideFriends.isEnabled()) {
                  Collection<String> friends = Pain.getInstance().getFriendManager().getItems();
                  Iterator var5 = friends.iterator();

                  while(var5.hasNext()) {
                     String friend = (String)var5.next();
                     if (originalName.contains(friend)) {
                        return originalName.replace(friend, shown);
                     }
                  }
               }
            }

            return originalName;
         }
      } else {
         return originalName;
      }
   }
}
