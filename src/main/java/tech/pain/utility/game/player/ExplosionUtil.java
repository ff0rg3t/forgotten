package tech.pain.utility.game.player;

import net.minecraft.client.MinecraftClient;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.RaycastContext.ShapeType;

/**
 * Урон от взрыва (кристалл, якорь) по тем же шагам, что у ванилы: сложность → броня и твёрдость →
 * Сопротивление → Защита/Взрывоустойчивость на броне. Видимость считается по трём лучам (ноги, центр, голова).
 */
public final class ExplosionUtil {
   private static final MinecraftClient mc = MinecraftClient.getInstance();

   private ExplosionUtil() {
   }

   public static float damage(LivingEntity target, Vec3d explosion, float power) {
      Box box = target.getBoundingBox();
      double radius = (double)power * 2.0;
      double dist = box.getCenter().distanceTo(explosion);
      if (dist >= radius) {
         return 0.0F;
      }

      double impact = (1.0 - dist / radius) * (double)exposure(explosion, box);
      float dmg = (float)((impact * impact + impact) / 2.0 * 7.0 * radius + 1.0);
      if (target instanceof PlayerEntity && mc.world != null) {
         Difficulty difficulty = mc.world.getDifficulty();
         if (difficulty == Difficulty.PEACEFUL) {
            dmg = 0.0F;
         } else if (difficulty == Difficulty.EASY) {
            dmg = Math.min(dmg / 2.0F + 1.0F, dmg);
         } else if (difficulty == Difficulty.HARD) {
            dmg = dmg * 3.0F / 2.0F;
         }
      }

      float armor = (float)target.getArmor();
      float toughness = (float)target.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS);
      float f = 2.0F + toughness / 4.0F;
      float g = MathHelper.clamp(armor - dmg / f, armor * 0.2F, 20.0F);
      dmg *= 1.0F - g / 25.0F;
      StatusEffectInstance resistance = target.getStatusEffect(StatusEffects.RESISTANCE);
      if (resistance != null) {
         dmg *= 1.0F - Math.min(1.0F, (float)((resistance.getAmplifier() + 1) * 5) / 25.0F);
      }

      int epf = protection(target);
      if (epf > 0) {
         dmg *= 1.0F - (float)Math.min(20, epf) / 25.0F;
      }

      return Math.max(0.0F, dmg);
   }

   /** Сумма «очков защиты» от зачарований брони против взрыва: Защита ×1, Взрывоустойчивость ×2. */
   private static int protection(LivingEntity target) {
      if (mc.world == null) {
         return 0;
      }

      try {
         Registry<Enchantment> registry = mc.world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);
         RegistryEntry<Enchantment> prot = registry.getOrThrow(Enchantments.PROTECTION);
         RegistryEntry<Enchantment> blast = registry.getOrThrow(Enchantments.BLAST_PROTECTION);
         int epf = 0;

         for (ItemStack stack : target.getArmorItems()) {
            if (!stack.isEmpty()) {
               epf += EnchantmentHelper.getLevel(prot, stack) + EnchantmentHelper.getLevel(blast, stack) * 2;
            }
         }

         return epf;
      } catch (Exception e) {
         return 0;
      }
   }

   private static float exposure(Vec3d explosion, Box box) {
      double cx = (box.minX + box.maxX) / 2.0;
      double cz = (box.minZ + box.maxZ) / 2.0;
      double[] ys = new double[]{box.minY + 0.1, (box.minY + box.maxY) / 2.0, box.maxY - 0.1};
      int open = 0;

      for (double y : ys) {
         BlockHitResult hit = RaytracingUtil.raycast(new Vec3d(cx, y, cz), explosion, ShapeType.COLLIDER);
         if (hit == null || hit.getType() == Type.MISS) {
            ++open;
         }
      }

      return (float)open / (float)ys.length;
   }
}
