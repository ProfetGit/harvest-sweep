package io.github.profetgit.harvestsweep.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.harvest.CropKind;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** /harvestsweep reload | tune &lt;key&gt; &lt;value&gt; | grow [radius]. Operators only (level 2). */
public final class HarvestCommand {
    private HarvestCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        //? if <26.4 {
        d.register(Commands.literal("harvestsweep").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
        //?} else {
        /*d.register(Commands.literal("harvestsweep").requires(Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS))
        *///?}
            .then(Commands.literal("reload").executes(c -> {
                Config.load();
                return say(c.getSource(), "Config reloaded");
            }))
            .then(Commands.literal("tune")
                .then(Commands.argument("key", word())
                    .then(Commands.argument("value", word()).executes(c -> {
                        String err = Config.tune(StringArgumentType.getString(c, "key"), StringArgumentType.getString(c, "value"));
                        return say(c.getSource(), err == null ? "Set " + StringArgumentType.getString(c, "key") + " = " + StringArgumentType.getString(c, "value") : err);
                    }))))
            .then(Commands.literal("grow")
                .executes(c -> grow(c.getSource(), 5))
                .then(Commands.argument("radius", radius()).executes(c -> grow(c.getSource(), IntegerArgumentType.getInteger(c, "radius"))))));
    }

    // 26.4 refuses brigadier's own argument types: it has its own wrappers
    private static com.mojang.brigadier.arguments.ArgumentType<String> word() {
        //? if <26.4 {
        return StringArgumentType.word();
        //?} else {
        /*return net.minecraft.commands.arguments.StringArgument.word();
        *///?}
    }

    private static com.mojang.brigadier.arguments.ArgumentType<Integer> radius() {
        //? if <26.4 {
        return IntegerArgumentType.integer(1, 32);
        //?} else {
        /*return net.minecraft.commands.arguments.IntegerArgument.integer(1, 32);
        *///?}
    }

    private static int say(CommandSourceStack src, String text) {
        src.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    /** Ripens the crops within {@code radius} blocks of the sender (+-2 in Y). */
    public static int grow(CommandSourceStack src, int radius) {
        ServerLevel level = src.getLevel();
        BlockPos c = BlockPos.containing(src.getPosition());
        int n = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                for (int y = -2; y <= 2; y++) {
                    m.set(c.getX() + x, c.getY() + y, c.getZ() + z);
                    BlockState grown = CropKind.grown(level.getBlockState(m));
                    if (grown != null) {
                        level.setBlock(m, grown, Block.UPDATE_ALL);
                        n++;
                    }
                }
            }
        }
        return say(src, "Ripened " + n + " crops");
    }
}
