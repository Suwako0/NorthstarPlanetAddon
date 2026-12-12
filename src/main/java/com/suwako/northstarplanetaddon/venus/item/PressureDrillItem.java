package com.suwako.northstarplanetaddon.venus.item;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 高压钻（设计草案 6.3 节）：挖掘速度 10 / 耐久 2400；
 * 对金星石、熔管玄武岩之类额外 +50%。
 *
 * <p><b>3×3 连锁已从 {@code useOn}（右键）改为 {@link com.suwako.northstarplanetaddon.venus.event.PressureDrillEvents}
 * 的 {@code BlockEvent.BreakEvent}（WP-6.2）</b>：右键瞬挖会破坏原版右键语义（放置/交互被吞），
 * 而且服务端在客户端只发一次右键包的情况下容易与方块更新打架。现在改成「左键挖掉中心块后
 * 连锁同平面 3×3」，行为与手感都更接近工业钻头。</p>
 *
 * <p>因为编译期不依赖 Northstar，这里用「注册名包含 venus / basalt」判断金星岩与玄武岩，
 * 不用硬引用对方的方块类。</p>
 */
public class PressureDrillItem extends PickaxeItem {

    private static final float BONUS_MULTIPLIER = 1.5F;

    public PressureDrillItem(Properties properties) {
        super(PressureDrillTier.INSTANCE, properties);
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        float speed = super.getDestroySpeed(stack, state);
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (path.contains("venus") || path.contains("basalt") || path.contains("sulfur")) {
            return speed * BONUS_MULTIPLIER;
        }
        return speed;
    }
}
