package com.suwako.northstarplanetaddon.industry.soul;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls;
import com.suwako.northstarplanetaddon.industry.entity.SulfurCloneEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import com.suwako.northstarplanetaddon.venus.registry.ModEffects;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(NorthstarPlanetAddon.MODID)
@PrefixGameTestTemplate(false)
public final class SulfurSoulGameTests {
    private static Player wearer(GameTestHelper h) {
        Player owner = h.makeMockPlayer(GameType.SURVIVAL);
        owner.setPos(h.absoluteVec(new Vec3(1.5, 12, 1.5)));
        var chest = new ItemStack(ModItems.COSMIC_ALLOY_CHESTPLATE.get());
        CosmicAlloySouls.setSoul(chest, new ItemStack(ModItems.SULFUR_FLAME_SOUL.get()));
        owner.setItemSlot(EquipmentSlot.CHEST, chest);
        owner.getAttribute(Attributes.ARMOR).setBaseValue(11);
        owner.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(4);
        owner.setHealth(13);
        return owner;
    }

    private static SulfurCloneEntity find(GameTestHelper h, Player owner) {
        var clones = h.getLevel().getEntities(ModEntities.SULFUR_CLONE.get(), c -> c.belongsTo(owner));
        h.assertTrue(clones.size() == 1, "expected one double, got " + clones.size());
        return clones.getFirst();
    }

    @GameTest(template = "dreamsleep_alter", batch = "sulfur_life", timeoutTicks = 620)
    public static void sulfurLifetime(GameTestHelper h) {
        var owner = wearer(h);
        var level = h.getLevel();
        var target = h.spawnWithNoFreeWill(EntityType.COW, new Vec3(2, 12, 1));
        target.hurt(level.damageSources().playerAttack(owner), 1);
        var clone = find(h, owner);
        clone.setNoGravity(true);
        h.assertTrue(!SulfurFlameSoulEffect.trySummon(level, owner), "duplicate");
        h.assertTrue(clone.getHealth() == 13 && clone.getMaxHealth() == owner.getMaxHealth()
                && clone.getArmorValue() == 11 && clone.getAttributeValue(Attributes.ARMOR_TOUGHNESS) == 4, "snapshot");
        owner.setHealth(18);
        owner.getAttribute(Attributes.ARMOR).setBaseValue(1);
        h.assertTrue(clone.getHealth() == 13 && clone.getArmorValue() == 11, "snapshot changed");
        h.assertFalse(clone.hurt(level.damageSources().playerAttack(owner), 6), "owner damaged clone");
        var arrow = EntityType.ARROW.create(level);
        arrow.setOwner(owner);
        h.assertFalse(clone.hurt(level.damageSources().arrow(arrow, owner), 6), "owner projectile damaged clone");
        h.assertFalse(owner.hurt(level.damageSources().indirectMagic(clone, clone), 6), "clone damaged owner");
        h.runAtTickTime(398, () -> h.assertTrue(clone.isAlive(), "expired early"));
        h.runAtTickTime(402, () -> h.assertTrue(clone.isRemoved(), "still alive at 20 seconds"));
        h.runAtTickTime(598, () -> h.assertFalse(SulfurFlameSoulEffect.trySummon(level, owner), "cooldown too short"));
        h.runAtTickTime(602, () -> {
            h.assertTrue(SulfurFlameSoulEffect.trySummon(level, owner), "cooldown too long");
            SulfurFlameSoulEffect.dismiss(owner);
            h.succeed();
        });
    }

    @GameTest(template = "dreamsleep_alter", batch = "sulfur_combat", timeoutTicks = 345)
    public static void sulfurCombat(GameTestHelper h) {
        var level = h.getLevel();
        var owner = wearer(h);
        h.assertTrue(SulfurFlameSoulEffect.trySummon(level, owner), "spawn failed");
        var clone = find(h, owner);
        clone.setNoGravity(true);
        // Keep both targets ticking in the clone's chunk even when the template borders another chunk.
        int direction = (clone.getBlockZ() & 15) < 8 ? 1 : -1;
        Vec3 origin = h.relativeVec(clone.position());
        var enemy = h.spawnWithNoFreeWill(EntityType.HUSK, origin.add(0, 0, direction * 4.5));
        enemy.setNoGravity(true);
        enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        enemy.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        enemy.setHealth(200);
        var animal = h.spawnWithNoFreeWill(EntityType.COW, origin.add(0, 0, direction * 2.5));
        animal.setNoGravity(true);
        var neutral = h.spawnWithNoFreeWill(EntityType.ENDERMAN, origin.add(0, 0, direction * 3.5));
        neutral.setNoGravity(true);
        h.runAtTickTime(7, () -> h.assertTrue(clone.getTarget() == enemy, "no hostile target"));
        h.runAtTickTime(10, () -> h.assertTrue(clone.castRelease() > 0, "missing acid pose"));
        h.runAtTickTime(70, () -> h.assertTrue(clone.castRelease() < 0, "missing barrage pose"));
        h.runAtTickTime(25, () -> {
            h.assertTrue(neutral.getHealth() == neutral.getMaxHealth() && !neutral.hasEffect(ModEffects.CORROSION),
                    "provoked neutral enderman");
            neutral.discard();
            h.assertTrue(enemy.hasEffect(ModEffects.CORROSION), "vent missed");
            // Do not let a later corrosion tick overwrite the damage source of the barrage.
            enemy.removeEffect(ModEffects.CORROSION);
            h.assertTrue(animal.getHealth() == animal.getMaxHealth() && !animal.hasEffect(ModEffects.CORROSION), "neutral hit");
        });
        h.runAtTickTime(75, () -> h.assertTrue(enemy.tickCount > 15 && enemy.invulnerableTime == 0,
                "target not ticking or still invulnerable after acid"));
        var hit = new java.util.concurrent.atomic.AtomicBoolean();
        for (int tick = 75; tick < 104; tick++) {
            h.runAtTickTime(tick, () -> {
                var damage = enemy.getLastDamageSource();
                if (damage != null && damage.getEntity() == clone
                        && damage.is(net.minecraft.world.damagesource.DamageTypes.INDIRECT_MAGIC)) hit.set(true);
            });
        }
        h.runAtTickTime(104, () -> {
            h.assertTrue(hit.get(), "no star barrage hit, hp=" + enemy.getHealth() + ", target=" + clone.getTarget());
            owner.setLastHurtByMob(animal);
        });
        h.runAtTickTime(107, () -> {
            h.assertTrue(clone.getTarget() == animal, "owner defense");
            owner.setLastHurtByMob(null);
            clone.hurt(level.damageSources().mobAttack(animal), 1);
        });
        h.runAtTickTime(110, () -> {
            h.assertTrue(clone.getTarget() == animal, "self defense");
            h.assertTrue(MoltenCoreSoulEffect.trySummonAllyMoth(level, owner), "moth spawn");
            var moth = level.getEntities(com.suwako.northstarplanetaddon.mars.registry.ModEntities.DEMON_MOTH.get(),
                    e -> owner.getUUID().equals(e.getAllyOwnerUuid())).getFirst();
            h.assertFalse(moth.doHurtTarget(owner) || moth.doHurtTarget(clone), "friendly dive");
            h.assertFalse(moth.shouldBeSaved() || moth.save(new net.minecraft.nbt.CompoundTag())
                    || clone.save(new net.minecraft.nbt.CompoundTag()), "temporary summon persisted");
            var idle = EntityType.HUSK.create(level);
            idle.setPos(clone.position());
            idle.hurt(level.damageSources().indirectMagic(clone, clone), 4);
            h.assertTrue(idle.getTarget() == clone, "idle enemy ignored clone damage");
            moth.discard();
            clone.kill();
        });
        h.runAtTickTime(308, () -> h.assertFalse(SulfurFlameSoulEffect.trySummon(level, owner), "death cooldown short"));
        h.runAtTickTime(312, () -> {
            h.assertTrue(SulfurFlameSoulEffect.trySummon(level, owner), "death cooldown long");
            SulfurFlameSoulEffect.dismiss(owner);
            h.succeed();
        });
    }
}
