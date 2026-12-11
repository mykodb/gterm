package cn.mykodb.gterm.block

import com.mojang.serialization.MapCodec
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.Mirror
import net.minecraft.world.level.block.Rotation
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.phys.BlockHitResult

/**
 * 最小终端方块：右键打开终端界面。
 *
 * 它不跑任何程序，只有内置 shell；宿主程序通过
 * [cn.mykodb.gterm.api.TerminalHost] / [cn.mykodb.gterm.GTerm.terminalAt] 接管它。
 */
class TerminalBlock(properties: Properties) : Block(properties), EntityBlock {

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(FACING)
    }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState =
        defaultBlockState().setValue(FACING, context.horizontalDirection.opposite)

    override fun rotate(state: BlockState, rotation: Rotation): BlockState =
        state.setValue(FACING, rotation.rotate(state.getValue(FACING)))

    override fun mirror(state: BlockState, mirror: Mirror): BlockState =
        state.rotate(mirror.getRotation(state.getValue(FACING)))

    override fun codec(): MapCodec<out Block> = MapCodec.unit(this)

    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity =
        TerminalBlockEntity(pos, state)

    public override fun useWithoutItem(
        state: BlockState,
        level: Level,
        pos: BlockPos,
        player: Player,
        hitResult: BlockHitResult,
    ): InteractionResult {
        if (level.isClientSide) return InteractionResult.SUCCESS
        val be = level.getBlockEntity(pos) as? TerminalBlockEntity ?: return InteractionResult.PASS
        if (player is ServerPlayer) be.sendView(player, open = true)
        return InteractionResult.CONSUME
    }

    companion object {
        val FACING = BlockStateProperties.HORIZONTAL_FACING
    }
}
