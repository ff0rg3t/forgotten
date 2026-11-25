package tech.pain.base.comand.impl;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.command.CommandSource;
import tech.pain.base.comand.api.CommandAbstract;
import tech.pain.utility.game.other.MessageUtil;

/** Пасхалка: команда ^ff0rg3t показывает заветную надпись. */
public class EasterEggCommand extends CommandAbstract {
   public static final String TEXT = "ff0rg3t is usrarch";

   public EasterEggCommand() {
      super("ff0rg3t");
   }

   public void execute(LiteralArgumentBuilder<CommandSource> builder) {
      builder.executes((context) -> {
         MessageUtil.displayInfo(TEXT);
         return 1;
      });
   }
}
