package com.sumirelabs.quarryplus.gui.mui

import com.yogpc.qp.{QuarryPlus, QuarryPlusI}
import com.yogpc.qp.modules.{FuelModule, RepeatTickModule}
import com.yogpc.qp.tile.TileAdvQuarry
import net.minecraft.util.math.BlockPos
import net.minecraft.world.WorldServer

/** Runs the real construction path in an opt-in, disposable development world. */
object ChunkDestroyerFrameSmokeChecks {
  def verify(world: WorldServer): Unit = {
    val pos = new BlockPos(0, 100, 0)
    world.setBlockState(pos, QuarryPlusI.blockChunkDestroyer.getDefaultState)
    val tile = world.getTileEntity(pos).asInstanceOf[TileAdvQuarry]
    checkFuelLimits(tile)
    for (range <- List(
      TileAdvQuarry.DigRange(1, 100, 1, 256, 100, 256),
      TileAdvQuarry.DigRange(-144, 100, -144, 159, 100, 159)
    )) checkFrames(world, tile, range)
    QuarryPlus.LOGGER.info("Chunk Destroyer frame smoke passed")
  }

  private def checkFrames(world: WorldServer, tile: TileAdvQuarry, range: TileAdvQuarry.DigRange): Unit = {
    val frames = TileAdvQuarry.getFramePoses(range).filterNot(_ == tile.getPos)
    frames.foreach(world.setBlockToAir)
    tile.digRange = range
    tile.framePoses = Nil
    tile.chunks = Nil
    tile.modules = List(new FuelModule(FuelModule.Creative), new RepeatTickModule(64))
    tile.mode.set(TileAdvQuarry.MAKE_FRAME)
    tile.setStoredEnergy(tile.getMaxStored * 31 / 100)
    var ticks = 0
    while (ticks < 20 && tile.mode.is(TileAdvQuarry.MAKE_FRAME)) {
      tile.update()
      ticks += 1
    }
    val built = frames.count(p => world.getBlockState(p).getBlock == QuarryPlusI.blockFrame)
    QuarryPlus.LOGGER.info(s"Frame smoke: ticks=$ticks, built=$built/${frames.size}, energy=${tile.getStoredEnergy}, target=${tile.target}, ${tile.mode}")
    assert(tile.mode.is(TileAdvQuarry.BREAK_BLOCK), "Creative fuel plus repeat modules stalled during frame construction")
    assert(built == frames.size, "Frame construction skipped positions")
    tile.mode.set(TileAdvQuarry.NONE)
  }

  private def checkFuelLimits(tile: TileAdvQuarry): Unit = {
    tile.mode.set(TileAdvQuarry.NONE)
    tile.configure(2000000L, 10000000L)
    tile.setStoredEnergy(0L)
    tile.modules = List(new FuelModule(FuelModule.Normal))
    tile.update()
    assert(tile.getStoredEnergy == 0L, "Fuel generation must retain its next-tick timing")
    tile.modules = Nil
    tile.update()
    assert(tile.getStoredEnergy == 2000000L, "Normal fuel must still respect the receive limit")

    tile.setStoredEnergy(0L)
    assert(tile.receiveEnergy(10, false) == 10, "External energy setup failed")
    tile.modules = List(new FuelModule(FuelModule.Creative))
    tile.update()
    tile.modules = Nil
    tile.update()
    assert(tile.getStoredEnergy == tile.getMaxStored, "Creative refill must include pending external energy without overflowing")
    tile.modules = List(new FuelModule(FuelModule.Creative))
    tile.update()
    tile.modules = Nil
    tile.update()
    assert(tile.getStoredEnergy == tile.getMaxStored, "Creative refill overflowed a full buffer")
    QuarryPlus.LOGGER.info("Frame smoke: normal fuel receive limit, refill timing and creative capacity checks passed")
  }
}
