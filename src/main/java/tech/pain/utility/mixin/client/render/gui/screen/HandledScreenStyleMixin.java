package tech.pain.utility.mixin.client.render.gui.screen;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.CraftingScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.pain.client.screens.title.MenuStyle;
import tech.pain.utility.mixin.accessors.HandledScreenAccessor;

/**
 * Ванильные контейнеры — в стиле главного меню клиента: стеклянная панель со скруглением
 * и скруглённые ячейки слотов вместо серых текстур. Экраны со своей отрисовкой
 * (наковальня, торговец, печь и т.п.) не трогаем, чтобы не потерять их элементы.
 */
@Mixin({InventoryScreen.class, GenericContainerScreen.class, ShulkerBoxScreen.class, CraftingScreen.class, HopperScreen.class})
public abstract class HandledScreenStyleMixin {
   @Inject(method = {"drawBackground"}, at = {@At("HEAD")}, cancellable = true)
   private void forgotten$glassBackground(DrawContext context, float delta, int mouseX, int mouseY, CallbackInfo ci) {
      if (!MenuStyle.enabled()) {
         return;
      }

      HandledScreenAccessor screen = (HandledScreenAccessor)(Object)this;
      int x = screen.getX();
      int y = screen.getY();
      MenuStyle.screenPanel(context, (float)x, (float)y, (float)screen.getBackgroundWidth(), (float)screen.getBackgroundHeight());

      for (Slot slot : ((net.minecraft.client.gui.screen.ingame.HandledScreen<?>)(Object)this).getScreenHandler().slots) {
         MenuStyle.slotCell(context, (float)(x + slot.x - 1), (float)(y + slot.y - 1), 18.0F);
      }

      ci.cancel();
   }
}
