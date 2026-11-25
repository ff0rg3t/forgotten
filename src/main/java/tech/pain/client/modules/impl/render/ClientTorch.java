package tech.pain.client.modules.impl.render;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.WallTorchBlock;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.ModeSetting;

/**
 * Клиентский факел: по бинду ставится блок факела только на твоём экране — setBlockState на клиентском мире,
 * на сервер не уходит ничего, у других его нет. Что стояло в ячейке до факела — запоминается,
 * при выключении возвращается. Свет считается клиентским движком локально.
 */
@ModuleAnnotation(
   name = "ClientTorch",
   category = Category.RENDER,
   description = "Клиентский факел: по бинду ставится факел только на твоём экране, при выключении убирается"
)
public final class ClientTorch extends Module {
   public static final ClientTorch INSTANCE = new ClientTorch();

   private final ModeSetting place = new ModeSetting("Место", "Взгляд", "Под ногами");

   /** что мы поставили и что стояло до нас — чтобы вернуть, если ячейку никто не тронул */
   private record Torch(ClientWorld world, BlockPos pos, BlockState placed, BlockState prev) {
   }

   private final List<Torch> placed = new ArrayList<>();

   private ClientTorch() {
   }

   @Override
   public void onEnable() {
      super.onEnable();
      this.placeTorch();
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.removeTorches();
   }

   private void placeTorch() {
      if (mc.world == null || mc.player == null) {
         return;
      }

      BlockPos pos = this.findSpot();
      if (pos == null) {
         return;
      }

      BlockState state = this.stateFor(mc.world, pos);
      if (state == null || !state.canPlaceAt(mc.world, pos)) {
         // некуда встать — не ставим, чтобы фактел не отскочил первым же тиком
         return;
      }

      BlockState prev = mc.world.getBlockState(pos);
      mc.world.setBlockState(pos, state, 3);
      this.placed.add(new Torch((ClientWorld)mc.world, pos, state, prev));
   }

   private void removeTorches() {
      for (Torch torch : this.placed) {
         // возвращаем только в живом мире и только если ячейку после нас не перезаписали
         if (torch.world() == mc.world && mc.world.getBlockState(torch.pos()) == torch.placed()) {
            mc.world.setBlockState(torch.pos(), torch.prev(), 3);
         }
      }

      this.placed.clear();
   }

   /** ячейка для факела: взгляд — на грань в прицеле, ноги — ячейка, где стоят стопы */
   private BlockPos findSpot() {
      if (this.place.is("Под ногами")) {
         return mc.player.getBlockPos();
      }

      if (mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
         return hit.getBlockPos().offset(hit.getSide());
      }

      return mc.player.getBlockPos();
   }

   /** напольный факел, если есть опора снизу; иначе стенной на любуюupported грань */
   private BlockState stateFor(ClientWorld world, BlockPos pos) {
      BlockState floor = Blocks.TORCH.getDefaultState();
      if (floor.canPlaceAt(world, pos)) {
         return floor;
      }

      for (Direction dir : Direction.values()) {
         BlockState wall = Blocks.WALL_TORCH.getDefaultState().with(WallTorchBlock.FACING, dir);
         if (wall.canPlaceAt(world, pos)) {
            return wall;
         }
      }

      return null;
   }
}
