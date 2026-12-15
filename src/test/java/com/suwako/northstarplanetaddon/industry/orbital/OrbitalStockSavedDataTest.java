package com.suwako.northstarplanetaddon.industry.orbital;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link OrbitalStockSavedData}（按载荷分槽）与 {@link OrbitalSiloStatus} 单元测试。
 */
class OrbitalStockSavedDataTest {

    private static final ResourceLocation ROD = OrbitalStockSavedData.PAYLOAD_PIERCE_ROD;
    private static final ResourceLocation FLARE = OrbitalStockSavedData.PAYLOAD_FLARE_POD;

    @Test
    void depositConsumeAndCapacityBounds() {
        OrbitalStockSavedData stock = new OrbitalStockSavedData();
        assertEquals(0, stock.getCount(ROD));
        assertEquals(0, stock.getCount(FLARE));
        assertEquals(64, stock.getMaxCapacity());

        // 非法入参拒绝
        assertFalse(stock.tryDeposit(ROD, 0));
        assertFalse(stock.tryDeposit(ROD, -3));
        assertFalse(stock.tryConsume(ROD, 0));
        assertFalse(stock.tryConsume(ROD, -1));
        assertFalse(stock.tryConsume(ROD, 1));
        assertFalse(stock.tryDeposit(null, 1));
        assertFalse(stock.tryConsume(null, 1));

        // 正常存入与消耗
        assertTrue(stock.tryDeposit(ROD, 1));
        assertEquals(1, stock.getCount(ROD));
        assertTrue(stock.isDirty());

        assertTrue(stock.tryDeposit(ROD, 63));
        assertEquals(64, stock.getCount(ROD));
        // 满容拒绝溢出
        assertFalse(stock.tryDeposit(ROD, 1));
        assertEquals(64, stock.getCount(ROD));

        assertTrue(stock.tryConsume(ROD, 10));
        assertEquals(54, stock.getCount(ROD));
        // 余量不足拒绝消耗且不修改库存
        assertFalse(stock.tryConsume(ROD, 55));
        assertEquals(54, stock.getCount(ROD));

        assertTrue(stock.tryConsume(ROD, 54));
        assertEquals(0, stock.getCount(ROD));
    }

    @Test
    void payloadsAreStoredInSeparateSlots() {
        OrbitalStockSavedData stock = new OrbitalStockSavedData();
        assertTrue(stock.tryDeposit(ROD, 2));
        assertTrue(stock.tryDeposit(FLARE, 5));

        assertEquals(2, stock.getCount(ROD));
        assertEquals(5, stock.getCount(FLARE));
        assertEquals(2, stock.snapshot().get(ROD));
        assertEquals(5, stock.snapshot().get(FLARE));
        assertEquals(2, stock.snapshot().size());

        // 扣减一个弹种不得影响另一个弹种
        assertTrue(stock.tryConsume(FLARE, 5));
        assertEquals(0, stock.getCount(FLARE));
        assertEquals(2, stock.getCount(ROD));
        assertFalse(stock.tryConsume(FLARE, 1));
    }

    @Test
    void nbtRoundTripAndClamping() {
        OrbitalStockSavedData original = new OrbitalStockSavedData();
        original.tryDeposit(ROD, 27);
        original.tryDeposit(FLARE, 9);

        CompoundTag saved = original.save(new CompoundTag(), null);
        OrbitalStockSavedData loaded = OrbitalStockSavedData.load(saved, null);
        assertEquals(27, loaded.getCount(ROD));
        assertEquals(9, loaded.getCount(FLARE));

        // 旧版单弹种存档（StoredRods）读档时迁移进穿甲弹头分槽
        CompoundTag legacy = new CompoundTag();
        legacy.putInt("StoredRods", 12);
        assertEquals(12, OrbitalStockSavedData.load(legacy, null).getCount(ROD));
        assertEquals(0, OrbitalStockSavedData.load(legacy, null).getCount(FLARE));

        // 越界 NBT 读档时自动限幅到 [0, maxCapacity]
        CompoundTag negative = new CompoundTag();
        negative.putInt("StoredRods", -99);
        assertEquals(0, OrbitalStockSavedData.load(negative, null).getCount(ROD));

        CompoundTag overflow = new CompoundTag();
        overflow.putInt("StoredRods", 9999);
        assertEquals(original.getMaxCapacity(), OrbitalStockSavedData.load(overflow, null).getCount(ROD));
    }

    @Test
    void siloStatusOrdinalAndWarningFlags() {
        assertEquals(OrbitalSiloStatus.NO_POWER, OrbitalSiloStatus.byOrdinal(-1));
        assertEquals(OrbitalSiloStatus.NO_POWER, OrbitalSiloStatus.byOrdinal(999));
        for (OrbitalSiloStatus status : OrbitalSiloStatus.values()) {
            assertEquals(status, OrbitalSiloStatus.byOrdinal(status.ordinal()));
            assertTrue(status.translationKey().startsWith("northstar_planet_addon.industry.goggles.orbital_silo.status."));
        }
        assertTrue(OrbitalSiloStatus.NO_POWER.isWarning());
        assertTrue(OrbitalSiloStatus.INCOMPLETE_STRUCTURE.isWarning());
        assertTrue(OrbitalSiloStatus.SKY_BLOCKED.isWarning());
        assertTrue(OrbitalSiloStatus.STOCK_FULL.isWarning());
        assertFalse(OrbitalSiloStatus.IDLE.isWarning());
        assertFalse(OrbitalSiloStatus.LAUNCHING.isWarning());
    }
}
