package tech.pain.client.modules.impl.combat;

import com.darkmagician6.eventapi.EventTarget;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext.ShapeType;
import tech.pain.Pain;
import tech.pain.base.events.impl.player.EventUpdate;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.MultiBooleanSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.component.RotationComponent;
import tech.pain.utility.game.player.RaytracingUtil;
import tech.pain.utility.game.player.rotation.HumanAim;
import tech.pain.utility.game.player.rotation.Rotation;
import tech.pain.utility.game.player.rotation.RotationUtil;
import tech.pain.utility.math.Timer;

@ModuleAnnotation(
   name = "AnchorAura",
   category = Category.COMBAT,
   description = "Ставит якорь возрождения, заряжает и подрывает"
)
public final class AnchorAura extends Module {
   public static final AnchorAura INSTANCE = new AnchorAura();
   private static final float PLACE_ANGLE_TOLERANCE = 30.0F;
   private static final float POWER = 5.0F;
   // «Человек»: настоящая камера, движения как у мыши, клик только когда прицел реально на якоре/грани
   private final tech.pain.client.modules.api.setting.impl.ModeSetting mode = new tech.pain.client.modules.api.setting.impl.ModeSetting("Режим", "Человек", "Обычный");
   private final NumberSetting hCps = new NumberSetting("КПС", 11.0F, 4.0F, 100.0F, 0.5F, (java.util.function.Supplier<Boolean>)() -> this.human());
   private final NumberSetting hReaction = new NumberSetting("Реакция на цель (мс)", 50.0F, 0.0F, 400.0F, 5.0F, (java.util.function.Supplier<Boolean>)() -> this.human());
   private final NumberSetting hAimSpeed = new NumberSetting("Скорость руки (°/с)", 650.0F, 100.0F, 1500.0F, 10.0F, (java.util.function.Supplier<Boolean>)() -> this.human());
   private final NumberSetting hTremor = new NumberSetting("Дрожание руки", 0.4F, 0.0F, 2.0F, 0.05F, (java.util.function.Supplier<Boolean>)() -> this.human());
   private final NumberSetting hOvershoot = new NumberSetting("Перелёт (%)", 6.0F, 0.0F, 30.0F, 1.0F, (java.util.function.Supplier<Boolean>)() -> this.human());
   private final NumberSetting hSwapDelay = new NumberSetting("Смена слота (мс)", 70.0F, 0.0F, 300.0F, 5.0F, (java.util.function.Supplier<Boolean>)() -> this.human());
   private final tech.pain.client.modules.api.setting.impl.BooleanSetting hPreAim = new tech.pain.client.modules.api.setting.impl.BooleanSetting("Преднаводка", true, () -> this.human());

   private final NumberSetting targetRange = new NumberSetting("Дистанция цели", 10.0F, 3.0F, 16.0F, 0.5F);
   private final NumberSetting placeRange = new NumberSetting("Дист. установки", 4.5F, 1.0F, 6.0F, 0.1F);
   private final NumberSetting hitRange = new NumberSetting("Дист. подрыва", 4.5F, 2.0F, 6.0F, 0.1F);
   private final NumberSetting minDamage = new NumberSetting("Мин. урон", 5.0F, 0.5F, 20.0F, 0.5F);
   private final NumberSetting maxSelfDamage = new NumberSetting("Макс. самоурон", 9.0F, 0.5F, 20.0F, 0.5F);
   private final NumberSetting actionDelay = new NumberSetting("Задержка", 0.0F, 0.0F, 1000.0F, 10.0F, (java.util.function.Supplier<Boolean>)() -> !this.human());
   private final NumberSetting rotSpeed = new NumberSetting("Скорость поворота", 180.0F, 20.0F, 360.0F, 5.0F, (java.util.function.Supplier<Boolean>)() -> !this.human());
   private final MultiBooleanSetting targets = new MultiBooleanSetting(
      "Цели",
      new MultiBooleanSetting.Value("Игроки", true),
      new MultiBooleanSetting.Value("Мобы", false)
   );
   private final MultiBooleanSetting options = new MultiBooleanSetting(
      "Опции",
      new MultiBooleanSetting.Value("Авто свап", true),
      new MultiBooleanSetting.Value("Игнор стен", true),
      new MultiBooleanSetting.Value("Без суицида", true),
      new MultiBooleanSetting.Value("Человечно", true),
      new MultiBooleanSetting.Value("Дебаг", false)
   );

   private final java.util.Random rng = new java.util.Random();
   private final Timer actionTimer = new Timer();
   private final Timer debugTimer = new Timer();
   private LivingEntity currentTarget;
   private int restoreSlot = -1;

   private AnchorAura() {
   }

   @EventTarget
   public void onUpdate(EventUpdate event) {
      if (mc.player != null && mc.world != null && mc.interactionManager != null) {
         if (this.restoreSlot != -1 && mc.player.getInventory().selectedSlot != this.restoreSlot) {
            switchSlot(this.restoreSlot);
            this.restoreSlot = -1;
         }

         if (RespawnAnchorBlock.isNether(mc.world)) {
            this.aim.set(null);
            this.debug("в этом измерении якорь не взрывается (Nether)");
            return;
         }

         this.currentTarget = this.findTarget();
         if (this.human()) {
            this.humanTick();
         } else if (this.currentTarget == null) {
            this.debug("нет цели");
         } else if (this.actionTimer.finished((long)this.actionDelay.getCurrent())) {
            if (!this.handleExistingAnchor()) {
               this.placeAnchor();
            }
         }
      }
   }

   private boolean handleExistingAnchor() {
      int r = MathHelper.ceil(this.hitRange.getCurrent());
      BlockPos targetPos = this.currentTarget.getBlockPos();
      BlockPos bestAnchor = null;
      float bestDamage = Math.max(this.minDamage.getCurrent(), 0.0F);

      for (BlockPos pos : BlockPos.iterate(targetPos.add(-r, -2, -r), targetPos.add(r, 2, r))) {
         BlockState state = mc.world.getBlockState(pos);
         if (state.isOf(Blocks.RESPAWN_ANCHOR)) {
            Vec3d center = new Vec3d((double)pos.getX() + 0.5D, (double)pos.getY() + 0.5D, (double)pos.getZ() + 0.5D);
            double dist = mc.player.getEyePos().distanceTo(center);
            if (!(dist > (double)this.hitRange.getCurrent() + 1.0D)) {
               float selfDamage = explosionDamage(mc.player, center);
               if (this.selfDamageAllowed(selfDamage)) {
                  float damage = explosionDamage(this.currentTarget, center);
                  if (damage > bestDamage) {
                     bestAnchor = pos.toImmutable();
                     bestDamage = damage;
                  }
               }
            }
         }
      }

      if (bestAnchor == null) {
         return false;
      } else {
         Vec3d center = new Vec3d((double)bestAnchor.getX() + 0.5D, (double)bestAnchor.getY() + 0.5D, (double)bestAnchor.getZ() + 0.5D);
         this.rotate(center);
         if (angleTo(center) > PLACE_ANGLE_TOLERANCE) {
            return true;
         }

         int charges = mc.world.getBlockState(bestAnchor).get(RespawnAnchorBlock.CHARGES);
         Vec3d hit = new Vec3d((double)bestAnchor.getX() + 0.5D, (double)bestAnchor.getY() + 1.0D, (double)bestAnchor.getZ() + 0.5D);
         if (charges == 0) {
            int glow = findHotbar(Items.GLOWSTONE);
            if (glow != -1 && this.useSlotOnBlock(glow, bestAnchor, hit)) {
               this.actionTimer.reset();
               this.debug("заряжен якорь на " + bestAnchor.toShortString());
            }
         } else {
            int slot = this.detonateSlot();
            if (slot != -1 && this.useSlotOnBlock(slot, bestAnchor, hit)) {
               this.actionTimer.reset();
               this.debug("подрыв якоря, урон " + bestDamage);
            }
         }

         return true;
      }
   }

   private void placeAnchor() {
      int anchorSlot = findHotbar(Items.RESPAWN_ANCHOR);
      if (anchorSlot == -1) {
         this.debug("нет якоря в хотбаре");
         return;
      }

      BlockPos base = this.findBestBase();
      if (base == null) {
         this.debug("нет позиции для якоря");
      } else {
         BlockHitResult hit = tech.pain.utility.game.player.PlaceUtil.getPlaceResult(base);
         if (hit != null) {
            this.rotate(hit.getPos());
            if (!(angleTo(hit.getPos()) > PLACE_ANGLE_TOLERANCE)) {
               if (this.useSlotOnBlock(anchorSlot, hit)) {
                  this.actionTimer.reset();
                  this.debug("поставлен якорь на " + base.toShortString());
               }
            }
         }
      }
   }

   private BlockPos findBestBase() {
      LivingEntity target = this.currentTarget;
      int r = MathHelper.ceil(this.placeRange.getCurrent());
      BlockPos targetPos = target.getBlockPos();
      boolean ignoreWalls = this.options.isEnable("Игнор стен");
      BlockPos best = null;
      float bestDamage = Math.max(this.minDamage.getCurrent(), 0.0F);

      for (BlockPos pos : BlockPos.iterate(targetPos.add(-r, -2, -r), targetPos.add(r, 2, r))) {
         BlockPos base = pos.toImmutable();
         BlockState state = mc.world.getBlockState(base);
         if ((state.isAir() || state.isReplaceable()) && tech.pain.utility.game.player.PlaceUtil.getPlaceResult(base) != null) {
            Vec3d center = new Vec3d((double)base.getX() + 0.5D, (double)base.getY() + 0.5D, (double)base.getZ() + 0.5D);
            double dist = mc.player.getEyePos().distanceTo(center);
            if (!(dist > (double)this.placeRange.getCurrent() + 1.0D) && (ignoreWalls || this.isVisible(center))) {
               float selfDamage = explosionDamage(mc.player, center);
               if (this.selfDamageAllowed(selfDamage)) {
                  float damage = explosionDamage(target, center);
                  if (damage > bestDamage) {
                     best = base;
                     bestDamage = damage;
                  }
               }
            }
         }
      }

      return best;
   }

   private int detonateSlot() {
      int totem = findHotbar(Items.TOTEM_OF_UNDYING);
      if (totem != -1) {
         return totem;
      }

      for (int slot = 0; slot < 9; ++slot) {
         net.minecraft.item.ItemStack stack = mc.player.getInventory().getStack(slot);
         if (!stack.isEmpty() && !stack.isOf(Items.GLOWSTONE)) {
            return slot;
         }
      }

      return -1;
   }

   private boolean useSlotOnBlock(int slot, BlockPos block, Vec3d hitVec) {
      return this.useSlotOnBlock(slot, new BlockHitResult(hitVec, Direction.UP, block, false));
   }

   private boolean useSlotOnBlock(int slot, BlockHitResult hit) {
      boolean holding = mc.player.getInventory().selectedSlot == slot;
      if (!holding) {
         if (!this.options.isEnable("Авто свап")) {
            return false;
         }

         this.restoreSlot = mc.player.getInventory().selectedSlot;
         switchSlot(slot);
      }

      mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
      mc.player.swingHand(Hand.MAIN_HAND);
      if (!holding && this.restoreSlot != -1) {
         switchSlot(this.restoreSlot);
         this.restoreSlot = -1;
      }

      return true;
   }

   private LivingEntity findTarget() {
      boolean players = this.targets.isEnable("Игроки");
      boolean mobs = this.targets.isEnable("Мобы");
      LivingEntity best = null;
      double bestDist = Double.MAX_VALUE;
      double rangeSq = this.targetRange.getCurrent() * this.targetRange.getCurrent();

      for (Entity entity : mc.world.getEntities()) {
         if (entity != mc.player && entity instanceof LivingEntity living && living.isAlive()) {
            if (living instanceof PlayerEntity player) {
               if (!players || player.isSpectator() || player.isCreative()
                  || Pain.getInstance().getFriendManager().isFriend(player.getName().getString())) {
                  continue;
               }
            } else if (!mobs) {
               continue;
            }

            double distSq = mc.player.squaredDistanceTo(living);
            if (distSq <= rangeSq && distSq < bestDist) {
               best = living;
               bestDist = distSq;
            }
         }
      }

      return best;
   }

   private static int findHotbar(net.minecraft.item.Item item) {
      for (int slot = 0; slot < 9; ++slot) {
         if (mc.player.getInventory().getStack(slot).isOf(item)) {
            return slot;
         }
      }

      return -1;
   }

   private boolean isVisible(Vec3d point) {
      BlockHitResult result = RaytracingUtil.raycast(mc.player.getEyePos(), point, ShapeType.COLLIDER);
      return result == null || result.getType() == Type.MISS;
   }

   private void rotate(Vec3d point) {
      Rotation rotation = RotationUtil.calculateAngle(point);
      if (this.options.isEnable("Человечно")) {
         float jitterYaw = (this.rng.nextFloat() - 0.5F) * 1.6F;
         float jitterPitch = (this.rng.nextFloat() - 0.5F) * 1.0F;
         rotation = new Rotation(rotation.getYaw() + jitterYaw, rotation.getPitch() + jitterPitch);
         float speed = this.rotSpeed.getCurrent();
         RotationComponent.update(rotation, speed, speed, 360.0F, 360.0F, 2, 2, false);
      } else {
         RotationComponent.update(rotation, 360.0F, 360.0F, 360.0F, 360.0F, 1, 2, false);
      }
   }

   private static float angleTo(Vec3d point) {
      Rotation target = RotationUtil.calculateAngle(point);
      return RotationUtil.getClientRotation().getDelta(target);
   }

   private static void switchSlot(int slot) {
      if (slot >= 0 && slot <= 8 && mc.player.getInventory().selectedSlot != slot) {
         mc.player.getInventory().selectedSlot = slot;
         mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
      }
   }

   private boolean selfDamageAllowed(float selfDamage) {
      if (selfDamage > this.maxSelfDamage.getCurrent()) {
         return false;
      } else {
         return !this.options.isEnable("Без суицида") || selfDamage < mc.player.getHealth() - 0.5F;
      }
   }

   private static float explosionDamage(LivingEntity target, Vec3d explosion) {
      return tech.pain.utility.game.player.ExplosionUtil.damage(target, explosion, POWER);
   }

   private void debug(String message) {
      if (this.options.isEnable("Дебаг") && this.debugTimer.finished(1000L)) {
         System.out.println("[AnchorAura] " + message);
         this.debugTimer.reset();
      }
   }

   public void onDisable() {
      super.onDisable();
      this.currentTarget = null;
      this.restoreSlot = -1;
      this.aim.reset();
      this.hLastTarget = null;
   }

   // ---------------- режим «Человек» ----------------
   private final HumanAim aim = new HumanAim();
   private LivingEntity hLastTarget;
   private long hEngageAt;
   private long hNextClick;
   private long hSwapAt;
   private int hSwapSlot = -1;

   private boolean human() {
      return this.mode.is("Человек");
   }

   /** Якорь рядом, до которого дотягивается рука, который виден и бьёт цель достаточно сильно. */
   private BlockPos humanAnchor() {
      double reach = Math.min(mc.player.getBlockInteractionRange(), (double)this.hitRange.getCurrent());
      int r = MathHelper.ceil(reach) + 1;
      BlockPos from = mc.player.getBlockPos();
      Vec3d eye = mc.player.getEyePos();
      BlockPos best = null;
      float bestScore = -Float.MAX_VALUE;

      for (BlockPos pos : BlockPos.iterate(from.add(-r, -3, -r), from.add(r, 3, r))) {
         if (!mc.world.getBlockState(pos).isOf(Blocks.RESPAWN_ANCHOR)) {
            continue;
         }

         BlockPos anchor = pos.toImmutable();
         Vec3d center = Vec3d.ofCenter(anchor);
         if (eye.distanceTo(center) > reach || !HumanAim.clickable(anchor, center)) {
            continue;
         }

         if (!this.selfDamageAllowed(explosionDamage(mc.player, center))) {
            continue;
         }

         float damage = explosionDamage(this.currentTarget, center);
         if (damage < this.minDamage.getCurrent()) {
            continue;
         }

         float score = damage - HumanAim.lookDelta(center) * 0.03F;
         if (score > bestScore) {
            best = anchor;
            bestScore = score;
         }
      }

      return best;
   }

   /** Куда поставить новый якорь: свободная клетка, грань соседа видна и в досягаемости. */
   private BlockPos humanSpot() {
      LivingEntity target = this.currentTarget;
      double reach = Math.min(mc.player.getBlockInteractionRange(), (double)this.placeRange.getCurrent());
      int r = MathHelper.ceil(reach) + 1;
      BlockPos from = mc.player.getBlockPos();
      Vec3d eye = mc.player.getEyePos();
      BlockPos best = null;
      float bestScore = -Float.MAX_VALUE;

      for (BlockPos pos : BlockPos.iterate(from.add(-r, -3, -r), from.add(r, 2, r))) {
         BlockPos spot = pos.toImmutable();
         BlockState state = mc.world.getBlockState(spot);
         if (!state.isAir() && !state.isReplaceable()) {
            continue;
         }

         Vec3d center = Vec3d.ofCenter(spot);
         if (target.getPos().distanceTo(center) > 5.0 || eye.distanceTo(center) > reach + 0.5) {
            continue;
         }

         // клетку не должен занимать ни я, ни цель — иначе блок не встанет
         if (!mc.world.canPlace(Blocks.RESPAWN_ANCHOR.getDefaultState(), spot, net.minecraft.block.ShapeContext.absent())) {
            continue;
         }

         BlockHitResult hit = tech.pain.utility.game.player.PlaceUtil.getPlaceResult(spot);
         if (hit == null) {
            continue;
         }

         Vec3d click = HumanAim.facePoint(hit, Vec3d.ZERO);
         if (eye.distanceTo(click) > reach || !HumanAim.clickable(hit.getBlockPos(), click)) {
            continue;
         }

         if (!this.selfDamageAllowed(explosionDamage(mc.player, center))) {
            continue;
         }

         float damage = explosionDamage(target, center);
         if (damage < this.minDamage.getCurrent()) {
            continue;
         }

         float score = damage - HumanAim.lookDelta(click) * 0.03F;
         if (score > bestScore) {
            best = spot;
            bestScore = score;
         }
      }

      return best;
   }

   private void humanTick() {
      LivingEntity target = this.currentTarget;
      long now = System.currentTimeMillis();
      if (target != this.hLastTarget) {
         this.hLastTarget = target;
         this.hEngageAt = now + this.aim.gauss(this.hReaction.getCurrent(), 0.3F);
      }

      if (target == null || mc.currentScreen != null) {
         this.aim.set(null);
         this.hAnchor = null;
         this.hSpot = null;
         return;
      }

      BlockPos anchor = this.humanAnchor();
      BlockPos spot = anchor == null && findHotbar(Items.RESPAWN_ANCHOR) != -1 ? this.humanSpot() : null;
      BlockHitResult spotHit = spot == null ? null : tech.pain.utility.game.player.PlaceUtil.getPlaceResult(spot);
      int charges = anchor == null ? 0 : mc.world.getBlockState(anchor).get(RespawnAnchorBlock.CHARGES);
      // цикл как у игрока: якорь → светокамень → тотем (или любой не светокамень) — прицел всё время на одной клетке
      int needSlot = -1;
      if (anchor != null) {
         Vec3d off = this.aim.offset(anchor, 0.25);
         this.aim.set(Vec3d.ofCenter(anchor).add(off));
         needSlot = charges == 0 ? findHotbar(Items.GLOWSTONE) : this.detonateSlot();
      } else if (spotHit != null) {
         this.aim.set(HumanAim.facePoint(spotHit, this.aim.offset(spot, 0.2)));
         needSlot = findHotbar(Items.RESPAWN_ANCHOR);
      } else if (this.hPreAim.isEnabled()) {
         this.debug("нет точки в досягаемости (мин. урон " + this.minDamage.getCurrent() + ", макс. самоурон " + this.maxSelfDamage.getCurrent() + ") — держу прицел у цели");
         // цель ещё далеко — заранее держим прицел у её ног и якорь в руке
         Vec3d off = this.aim.offset(target, 0.25);
         this.aim.set(target.getPos().add(off.x, -0.2, off.z));
         needSlot = findHotbar(Items.RESPAWN_ANCHOR);
      } else {
         this.aim.set(null);
      }

      // слот меняем как человек: с задержкой и без возврата назад
      if (needSlot != -1 && mc.player.getInventory().selectedSlot != needSlot && this.options.isEnable("Авто свап")) {
         if (this.hSwapSlot != needSlot) {
            this.hSwapSlot = needSlot;
            this.hSwapAt = now + this.aim.gauss(this.hSwapDelay.getCurrent(), 0.3F);
         } else if (now >= this.hSwapAt) {
            mc.player.getInventory().selectedSlot = needSlot;
            this.hSwapSlot = -1;
         }
      } else {
         this.hSwapSlot = -1;
      }

      this.hAnchor = anchor;
      this.hSpot = spot;
   }

   private BlockPos hAnchor;
   private BlockPos hSpot;
   private final java.util.Map<BlockPos, Long> hUsed = new java.util.HashMap<>();

   /** Клики идут каждый кадр, а не раз в тик — так КПС может быть выше 20. Не больше 4 кликов за кадр. */
   private void humanClicks() {
      if (!this.human() || mc.player == null || mc.world == null || mc.interactionManager == null || this.currentTarget == null || mc.currentScreen != null || this.aim.get() == null) {
         return;
      }

      long now = System.currentTimeMillis();
      if (now < this.hEngageAt) {
         return;
      }

      this.hNextClick = Math.max(this.hNextClick, now - 20L);

      for (int i = 0; i < 4 && now >= this.hNextClick; ++i) {
         if (!this.humanClickOnce(now)) {
            break;
         }

         this.hNextClick += Math.max(1L, this.aim.gauss(1000.0F / this.hCps.getCurrent(), 0.18F));
      }

      if (this.hUsed.size() > 64) {
         this.hUsed.values().removeIf(t -> now - t > 2000L);
      }
   }

   /** Один клик по тому, что реально под прицелом. false — кликать не во что. */
   private boolean humanClickOnce(long now) {
      if (!(mc.crosshairTarget instanceof BlockHitResult bhr) || bhr.getType() != Type.BLOCK) {
         return false;
      }

      BlockPos hitPos = bhr.getBlockPos();
      // одно и то же действие по одной клетке — не чаще раза в 80 мс, пока сервер не ответил
      if (now - this.hUsed.getOrDefault(hitPos, 0L) < 80L) {
         return false;
      }

      net.minecraft.item.ItemStack hand = mc.player.getMainHandStack();
      BlockState state = mc.world.getBlockState(hitPos);
      boolean onAnchor = this.hAnchor != null && hitPos.equals(this.hAnchor) && state.isOf(Blocks.RESPAWN_ANCHOR);
      int charges = onAnchor ? state.get(RespawnAnchorBlock.CHARGES) : 0;
      boolean charge = onAnchor && charges == 0 && hand.isOf(Items.GLOWSTONE);
      boolean detonate = onAnchor && charges > 0 && !hand.isOf(Items.GLOWSTONE) && !mc.player.getOffHandStack().isOf(Items.GLOWSTONE);
      boolean place = this.hSpot != null && hitPos.offset(bhr.getSide()).equals(this.hSpot) && hand.isOf(Items.RESPAWN_ANCHOR);
      if (!charge && !detonate && !place) {
         return false;
      }

      net.minecraft.util.ActionResult result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, bhr);
      if (result.isAccepted()) {
         mc.player.swingHand(Hand.MAIN_HAND);
      }

      this.hUsed.put(hitPos.toImmutable(), now);
      this.debug((place ? "якорь" : charge ? "заряд" : "подрыв") + " (человек) " + (place ? this.hSpot : hitPos).toShortString());
      return true;
   }

   /** Каждый кадр: доводим настоящую камеру к точке, как рука с мышью. */
   @EventTarget
   public void onMouse(tech.pain.base.events.impl.player.EventLook event) {
      this.aim.onMouse(event, this.human(), this.hAimSpeed.getCurrent(), this.hTremor.getCurrent(), this.hOvershoot.getCurrent());
      this.humanClicks();
   }
}
