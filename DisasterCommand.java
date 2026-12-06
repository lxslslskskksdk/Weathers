package com.wrathofnature;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /disaster start <tornado|earthquake|tsunami|storm> [power 1-5] [x y z], /disaster stop, /disaster list */
@EventBusSubscriber(modid = WrathOfNature.MODID)
public final class DisasterCommand {
    private DisasterCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("disaster")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("start")
                        .then(Commands.argument("type", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(DisasterType.keys(), b))
                                .executes(c -> start(c, 3, null))
                                .then(Commands.argument("power", IntegerArgumentType.integer(1, 5))
                                        .executes(c -> start(c, IntegerArgumentType.getInteger(c, "power"), null))
                                        .then(Commands.argument("pos", Vec3Argument.vec3())
                                                .executes(c -> start(c, IntegerArgumentType.getInteger(c, "power"),
                                                        Vec3Argument.getVec3(c, "pos")))))))
                .then(Commands.literal("stop").executes(c -> {
                    int n = DisasterManager.stopAll();
                    c.getSource().sendSuccess(() -> Component.translatable("cmd." + WrathOfNature.MODID + ".stopped", n), true);
                    return n;
                }))
                .then(Commands.literal("list").executes(c -> {
                    var list = DisasterManager.active();
                    c.getSource().sendSuccess(() -> Component.translatable("cmd." + WrathOfNature.MODID + ".list_header", list.size()), false);
                    for (Disaster x : list) {
                        String line = "#" + x.id + " " + x.type.key + " power " + x.power
                                + " at " + (int) x.position().x + " " + (int) x.position().z
                                + " (" + (x.duration() - x.age()) / 20 + "s left)";
                        c.getSource().sendSuccess(() -> Component.literal(line), false);
                    }
                    return list.size();
                })));
    }

    private static int start(CommandContext<CommandSourceStack> ctx, int power, Vec3 at) {
        CommandSourceStack src = ctx.getSource();
        DisasterType type = DisasterType.byKey(StringArgumentType.getString(ctx, "type"));
        if (type == null) {
            src.sendFailure(Component.translatable("cmd." + WrathOfNature.MODID + ".unknown_type"));
            return 0;
        }
        Vec3 pos = at != null ? at : src.getPosition();
        Vec2 rot = src.getRotation(); // x = pitch, y = yaw
        double yaw = Math.toRadians(rot.y);
        Vec3 dir = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));

        Disaster started = DisasterManager.start(src.getLevel(), type, power, pos, dir);
        if (started == null) {
            src.sendFailure(Component.translatable("cmd." + WrathOfNature.MODID + ".limit"));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable("cmd." + WrathOfNature.MODID + ".started", type.key, started.power), true);
        return 1;
    }
}
