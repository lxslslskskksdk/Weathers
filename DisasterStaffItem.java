package com.wrathofnature;

import java.util.List;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Right-click: unleash the selected disaster where you are looking (up to 160 blocks).
 * Sneak + right-click: cycle through the 20 presets (4 types x power 1..5). Needs creative mode or permission level 2.
 */
public class DisasterStaffItem extends Item {
    private static final String KEY = "wrath_state";
    private static final int STATES = DisasterType.values().length * 5;

    public DisasterStaffItem(Properties props) {
        super(props);
    }

    private static int state(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        int s = cd == null ? 0 : cd.copyTag().getInt(KEY);
        return Math.floorMod(s, STATES);
    }

    private static void setState(ItemStack stack, int s) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = cd == null ? new CompoundTag() : cd.copyTag();
        tag.putInt(KEY, Math.floorMod(s, STATES));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static DisasterType typeOf(int s) {
        return DisasterType.values()[s / 5];
    }

    private static int powerOf(int s) {
        return s % 5 + 1;
    }

    private static Component describe(int s) {
        return Component.translatable("item." + WrathOfNature.MODID + ".disaster_staff.selected",
                Component.translatable("disaster." + WrathOfNature.MODID + "." + typeOf(s).key), powerOf(s));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(player instanceof ServerPlayer sp)) return InteractionResultHolder.success(stack);

        if (!(sp.isCreative() || sp.hasPermissions(2))) {
            sp.displayClientMessage(Component.translatable("item." + WrathOfNature.MODID + ".disaster_staff.denied"), true);
            return InteractionResultHolder.fail(stack);
        }

        int s = state(stack);
        if (sp.isShiftKeyDown()) {
            s = (s + 1) % STATES;
            setState(stack, s);
            sp.displayClientMessage(describe(s), true);
            return InteractionResultHolder.success(stack);
        }

        HitResult hit = sp.pick(160.0, 1.0f, false);
        if (hit.getType() == HitResult.Type.MISS) {
            sp.displayClientMessage(Component.translatable("item." + WrathOfNature.MODID + ".disaster_staff.no_target"), true);
            return InteractionResultHolder.fail(stack);
        }

        double yaw = Math.toRadians(sp.getYRot());
        Vec3 dir = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Disaster d = DisasterManager.start((ServerLevel) level, typeOf(s), powerOf(s), hit.getLocation(), dir);
        if (d == null) {
            sp.displayClientMessage(Component.translatable("cmd." + WrathOfNature.MODID + ".limit"), true);
            return InteractionResultHolder.fail(stack);
        }
        sp.getCooldowns().addCooldown(this, 60);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tips, TooltipFlag flag) {
        tips.add(describe(state(stack)));
        tips.add(Component.translatable("item." + WrathOfNature.MODID + ".disaster_staff.tip1"));
        tips.add(Component.translatable("item." + WrathOfNature.MODID + ".disaster_staff.tip2"));
    }
}
