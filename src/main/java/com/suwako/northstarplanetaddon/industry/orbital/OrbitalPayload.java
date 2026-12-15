package com.suwako.northstarplanetaddon.industry.orbital;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 轨道载荷的行为接口（扩展点，见 {@link OrbitalPayloads}）。
 *
 * <p>一个「轨道载荷」由三部分组成：</p>
 * <ol>
 *   <li><b>物品</b>：注册进 {@code ModItems}，并加入物品标签
 *       {@code #northstar_planet_addon:orbital_payloads}（发射井只接收这个标签内的物品）；</li>
 *   <li><b>库存分槽</b>：载荷的 {@link #id()} 就是它的库存分槽键；
 *       只要调用 {@link OrbitalPayloads#register(OrbitalPayload)} 注册，就会自动出现在
 *       轨道发射井的库存（{@link OrbitalStockSavedData}）与定位信标的切弹循环里；</li>
 *   <li><b>派发行为</b>：{@link #dispatch(ServerLevel, Vec3, ServerPlayer)} 在玩家用
 *       轨道定位信标杆呼该载荷时执行——生成实体、放特效、加状态都在这里做。</li>
 * </ol>
 *
 * <p>新增/替换载荷行为：实现本接口并在 {@code IndustryModule.init} 里调用
 * {@link OrbitalPayloads#register(OrbitalPayload)}（同 id 后注册覆盖前者）。</p>
 */
public interface OrbitalPayload {

    /**
     * 载荷注册名，必须与对应物品的注册名一致（如 {@code northstar_planet_addon:orbital_piercer_rod}）。
     * 它同时是 {@link OrbitalStockSavedData} 的库存分槽键。
     */
    ResourceLocation id();

    /** 定位信标呼叫该载荷后的冷却时长（tick），默认 200（10 秒）。 */
    default int cooldownTicks() {
        return 200;
    }

    /**
     * 服务端：定位信标杆呼该载荷时调用（库存的 1 枚已由信标扣除，失败会被信标退回）。
     *
     * @param level  所在服务端世界
     * @param target 信标解析出的落点（地面/命中点坐标）
     * @param player 呼叫的玩家
     * @return {@code true} 表示已成功派发（信标上冷却并播报）；{@code false} 表示拒绝（不消耗、不上冷却）
     */
    boolean dispatch(ServerLevel level, Vec3 target, ServerPlayer player);
}
