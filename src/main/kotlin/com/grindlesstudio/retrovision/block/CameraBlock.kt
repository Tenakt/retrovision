package com.grindlesstudio.retrovision.block

import com.grindlesstudio.retrovision.blockentity.CameraBlockEntity
import com.grindlesstudio.retrovision.camera.CameraItemData
import com.grindlesstudio.retrovision.registry.ModBlocks
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.block.Block
import net.minecraft.world.InteractionResult
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockBehaviour
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape

class CameraBlock(properties: BlockBehaviour.Properties) : Block(properties), EntityBlock {

    init {
        registerDefaultState(
            stateDefinition.any().setValue(FACING, Direction.NORTH)
        )
    }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState? {
        val binding = CameraItemData.readBinding(context.itemInHand)
        if (binding == null) {
            showPlacementMessage(context, "message.retrovision.camera.not_linked")
            return null
        }

        val currentDimension = context.level.dimension().location().toString()
        if (binding.monitorDimension != currentDimension) {
            showPlacementMessage(context, "message.retrovision.camera.wrong_dimension")
            return null
        }

        if (binding.monitorPos.distSqr(context.clickedPos) > MAX_DISTANCE_SQUARED) {
            showPlacementMessage(context, "message.retrovision.camera.too_far")
            return null
        }

        // Do not load the monitor's chunk just to validate the link.
        // If that chunk is already loaded, reject stale bindings to a removed monitor.
        if (context.level.hasChunkAt(binding.monitorPos)) {
            val monitorState = context.level.getBlockState(binding.monitorPos)
            if (!monitorState.`is`(ModBlocks.MONITOR.get())) {
                showPlacementMessage(context, "message.retrovision.camera.monitor_missing")
                return null
            }
        }

        val facing = context.clickedFace
        if (!facing.axis.isHorizontal) return null

        val state = defaultBlockState().setValue(FACING, facing)
        return if (canSurvive(state, context.level, context.clickedPos)) state else null
    }

    private fun showPlacementMessage(context: BlockPlaceContext, key: String) {
        if (context.level.isClientSide) {
            context.player?.displayClientMessage(Component.translatable(key), true)
        }
    }

    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos): Boolean {
        val facing = state.getValue(FACING)
        val supportPos = pos.relative(facing.opposite)
        return level.getBlockState(supportPos).isFaceSturdy(level, supportPos, facing)
    }

    override fun updateShape(
        state: BlockState,
        direction: Direction,
        neighborState: BlockState,
        level: LevelAccessor,
        currentPos: BlockPos,
        neighborPos: BlockPos
    ): BlockState {
        return if (!canSurvive(state, level, currentPos)) {
            Blocks.AIR.defaultBlockState()
        } else {
            super.updateShape(state, direction, neighborState, level, currentPos, neighborPos)
        }
    }

    override fun useWithoutItem(
        state: BlockState,
        level: Level,
        pos: BlockPos,
        player: Player,
        hit: BlockHitResult
    ): InteractionResult {
        if (level.isClientSide) return InteractionResult.SUCCESS

        val camera = level.getBlockEntity(pos) as? CameraBlockEntity
            ?: return InteractionResult.PASS

        if (player.isShiftKeyDown) {
            camera.rotateViewPitch(1)
            player.displayClientMessage(
                Component.translatable(
                    "message.retrovision.camera.tilted",
                    camera.viewPitchSteps * 10
                ),
                true
            )
        } else {
            camera.rotateViewYaw(1)
            player.displayClientMessage(
                Component.translatable(
                    "message.retrovision.camera.rotated",
                    camera.viewYawSteps * 10
                ),
                true
            )
        }

        return InteractionResult.CONSUME
    }

    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity {
        return CameraBlockEntity(pos, state)
    }

    override fun setPlacedBy(
        level: Level,
        pos: BlockPos,
        state: BlockState,
        placer: LivingEntity?,
        stack: ItemStack
    ) {
        super.setPlacedBy(level, pos, state, placer, stack)

        val binding = CameraItemData.readBinding(stack) ?: return
        val blockEntity = level.getBlockEntity(pos) as? CameraBlockEntity ?: return
        val customName = if (stack.has(DataComponents.CUSTOM_NAME)) stack.hoverName.string else null
        blockEntity.applyItemBinding(binding, customName)
        level.sendBlockUpdated(pos, state, state, 3)
    }

    override fun getShape(
        state: BlockState,
        level: BlockGetter,
        pos: BlockPos,
        context: CollisionContext
    ): VoxelShape {
        return when (state.getValue(FACING)) {
            Direction.NORTH -> Shapes.box(
                6.0 / 16.0, 0.0, 10.0 / 16.0,
                12.0 / 16.0, 6.0 / 16.0, 1.0
            )

            Direction.EAST -> Shapes.box(
                0.0, 0.0, 6.0 / 16.0,
                6.0 / 16.0, 6.0 / 16.0, 12.0 / 16.0
            )

            Direction.SOUTH -> Shapes.box(
                4.0 / 16.0, 0.0, 0.0,
                10.0 / 16.0, 6.0 / 16.0, 6.0 / 16.0
            )

            Direction.WEST -> Shapes.box(
                10.0 / 16.0, 0.0, 4.0 / 16.0,
                1.0, 6.0 / 16.0, 10.0 / 16.0
            )

            else -> Shapes.block()
        }
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(FACING)
    }

    companion object {
        val FACING = BlockStateProperties.HORIZONTAL_FACING
        private const val MAX_DISTANCE_SQUARED = 200.0 * 200.0
    }
}
