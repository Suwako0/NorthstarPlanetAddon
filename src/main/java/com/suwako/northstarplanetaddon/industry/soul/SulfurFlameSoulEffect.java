package com.suwako.northstarplanetaddon.industry.soul;

import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls;
import com.suwako.northstarplanetaddon.industry.entity.SulfurCloneEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

/** 同一玩家的所有硫火魂灵共用一个分身和冷却，换装或重登不重置。 */
public final class SulfurFlameSoulEffect {
    public static final int LIFETIME = 400;
    public static final int COOLDOWN = 200;
    private static final String KEY = "northstar_planet_addon.sulfur_flame";

    private SulfurFlameSoulEffect() {}

    private static CompoundTag state(Player owner) {
        var root = owner.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static boolean trySummon(ServerLevel level, Player owner) {
        if (!owner.isAlive() || owner.isSpectator() || owner.level() != level
                || !CosmicAlloySouls.wearsSoul(owner, ModItems.SULFUR_FLAME_SOUL.get())) return false;
        var persisted = state(owner);
        var data = persisted.getCompound(KEY);
        if (level.getGameTime() < data.getLong("Ready")) return false;
        var clone = ModEntities.SULFUR_CLONE.get().create(level);
        if (clone == null) return false;
        clone.bind(owner);
        double angle = Math.toRadians(owner.getYRot());
        for (int i = 0; i < 9; i++, angle += Math.PI / 4) {
            double distance = i == 8 ? 0 : 1.4;
            clone.moveTo(owner.getX() + Math.cos(angle) * distance, owner.getY(),
                    owner.getZ() + Math.sin(angle) * distance, owner.getYRot(), 0);
            if (!level.noCollision(clone) || !level.getWorldBorder().isWithinBounds(clone.getBoundingBox())) continue;
            if (!level.addFreshEntity(clone)) return false;
            data.putUUID("Active", clone.getUUID());
            data.putLong("Ready", level.getGameTime() + LIFETIME + COOLDOWN);
            persisted.put(KEY, data);
            return true;
        }
        return false;
    }

    // Death, early discard, logout or chunk unload: restart from actual disappearance.
    public static void ended(Player owner, SulfurCloneEntity clone) {
        var data = state(owner).getCompound(KEY);
        if (!data.hasUUID("Active") || !clone.getUUID().equals(data.getUUID("Active"))) return;
        data.remove("Active");
        data.putLong("Ready", clone.level().getGameTime() + COOLDOWN);
    }

    /** 即使分身的实体 tick 被其他模组暂停，仍按服务器游戏时间到期。 */
    public static void checkExpiry(Player owner) {
        if (!(owner.level() instanceof ServerLevel level)) return;
        var root = owner.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) return;
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY)) return;
        var data = persisted.getCompound(KEY);
        if (data.hasUUID("Active") && level.getGameTime() >= data.getLong("Ready") - COOLDOWN) {
            dismiss(owner);
        }
    }

    public static void dismiss(Player owner) {
        if (!(owner.level() instanceof ServerLevel level)) return;
        dismiss(owner, level);
    }

    public static void dismiss(Player owner, ServerLevel level) {
        if (level == null) return;
        var data = owner.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(KEY);
        if (data.hasUUID("Active") && level.getEntity(data.getUUID("Active")) instanceof SulfurCloneEntity clone) {
            clone.discard();
        }
    }
}
