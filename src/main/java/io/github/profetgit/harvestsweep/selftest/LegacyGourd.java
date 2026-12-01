package io.github.profetgit.harvestsweep.selftest;

//? if <1.20.5 {
/*import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.StemGrownBlock;

// the test gourd of TestMods: before 1.20.5 a stem grows a block of this kind only
final class LegacyGourd extends StemGrownBlock {
    LegacyGourd(Properties p) {
        super(p);
    }

    @Override
    public StemBlock getStem() {
        return (StemBlock) Blocks.MELON_STEM;
    }

    @Override
    public AttachedStemBlock getAttachedStem() {
        return (AttachedStemBlock) TestMods.gourdStem;
    }
}
*///?}
