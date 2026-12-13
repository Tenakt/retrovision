package com.grindlesstudio.retrovision.block

import com.grindlesstudio.retrovision.blockentity.MonitorBlockEntity
import com.grindlesstudio.retrovision.camera.CameraItemData
import com.grindlesstudio.retrovision.network.payload.OpenMonitorScreenPayload
import com.grindlesstudio.retrovision.registry.ModItems
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.ItemInteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockBehaviour
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import net.neoforged.neoforge.network.PacketDistributor

class MonitorBlock(properties: BlockBehaviour.Properties) : Block(properties), EntityBlock {

    init {
        registerDefaultState(
            stateDefinition.any().setValue(FACING, Direction.NORTH)
        )
    }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState? {
        if (context.clickedFace != Direction.UP) return null

        val facing = context.horizontalDirection.opposite
        val state = defaultBlockState().setValue(FACING, facing)
        return if (canSurvive(state, context.level, context.clickedPos)) state else null
    }

    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos): Boolean {
        val supportPos = pos.below()
        return level.getBlockState(supportPos).isFaceSturdy(level, supportPos, Direction.UP)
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

    /** Holding a camera and right-clicking links that exact item to this monitor. */
    override fun useItemOn(
        stack: ItemStack,
        state: BlockState,
        level: Level,
        pos: BlockPos,
        player: Player,
        hand: InteractionHand,
        hit: BlockHitResult
    ): ItemInteractionResult {
        if (!stack.`is`(ModItems.CAMERA.get())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
        }

        if (level.isClientSide) {
            return ItemInteractionResult.sidedSuccess(true)
        }

        val monitor = level.getBlockEntity(pos) as? MonitorBlockEntity
            ?: return ItemInteractionResult.FAIL

        val existingBinding = CameraItemData.readBinding(stack)
        val currentDimension = level.dimension().location().toString()

        if (existingBinding != null &&
            (existingBinding.monitorPos != pos || existingBinding.monitorDimension != currentDimension)
        ) {
            player.displayClientMessage(
                Component.translatable("message.retrovision.camera.bound_to_other_monitor"),
                true
            )
            return ItemInteractionResult.FAIL
        }

        val cameraId = CameraItemData.readCameraId(stack) ?: java.util.UUID.randomUUID()
        val cameraName = if (stack.has(DataComponents.CUSTOM_NAME)) {
            stack.hoverName.string.take(MAX_CAMERA_NAME_LENGTH)
        } else {
            ""
        }

        when (monitor.addCamera(cameraId, cameraName)) {
            MonitorBlockEntity.AddCameraResult.ADDED -> {
                CameraItemData.bindToMonitor(stack, cameraId, pos, currentDimension)
                player.displayClientMessage(
                    Component.translatable("message.retrovision.camera.linked"),
                    true
                )
            }

            MonitorBlockEntity.AddCameraResult.ALREADY_LINKED -> {
                monitor.updateCameraName(cameraId, cameraName)
                CameraItemData.bindToMonitor(stack, cameraId, pos, currentDimension)
                player.displayClientMessage(
                    Component.translatable("message.retrovision.camera.already_linked"),
                    true
                )
            }

            MonitorBlockEntity.AddCameraResult.FULL -> {
                player.displayClientMessage(
                    Component.translatable(
                        "message.retrovision.monitor.full",
                        MonitorBlockEntity.MAX_CAMERAS
                    ),
                    true
                )
                return ItemInteractionResult.FAIL
            }
        }

        return ItemInteractionResult.sidedSuccess(false)
    }

    /** Empty-hand right-click opens the monitor's camera control screen. */
    override fun useWithoutItem(
        state: BlockState,
        level: Level,
        pos: BlockPos,
        player: Player,
        hit: BlockHitResult
    ): InteractionResult {
        if (level.isClientSide) return InteractionResult.SUCCESS

        val monitor = level.getBlockEntity(pos) as? MonitorBlockEntity
            ?: return InteractionResult.PASS

        val serverPlayer = player as? ServerPlayer ?: return InteractionResult.CONSUME
        PacketDistributor.sendToPlayer(
            serverPlayer,
            OpenMonitorScreenPayload(pos.immutable(), monitor.getCameraEntries())
        )
        return InteractionResult.CONSUME
    }

    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity {
        return MonitorBlockEntity(pos, state)
    }

    override fun getShape(
        state: BlockState,
        level: BlockGetter,
        pos: BlockPos,
        context: CollisionContext
    ): VoxelShape = MONITOR_SHAPE

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(FACING)
    }

    companion object {
        val FACING = BlockStateProperties.HORIZONTAL_FACING
        private const val MAX_CAMERA_NAME_LENGTH = 64

        private val MONITOR_SHAPE: VoxelShape = Shapes.box(
            3.0 / 16.0, 0.0, 3.0 / 16.0,
            13.0 / 16.0, 8.0 / 16.0, 12.0 / 16.0
        )
    }
}
