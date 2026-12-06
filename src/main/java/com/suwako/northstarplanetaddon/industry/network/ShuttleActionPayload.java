package com.suwako.northstarplanetaddon.industry.network;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 客户端 → 服务端 的操作请求。
 *
 * <p>所有请求都带目标方块坐标；服务端会重新校验玩家是否真的能操作该方块，
 * 客户端不能直接写路线数据。{@code text} 用于携带结构化参数
 * （端点接口的 {@code dim|x|y|z}、火箭 UUID、接口别名）。</p>
 */
public record ShuttleActionPayload(BlockPos pos, int action, int value, String text) implements CustomPacketPayload {

    /** 控制器：启用 / 暂停自动往返。 */
    public static final int ACTION_TOGGLE_ENABLE = 0;
    /** 控制器：清除错误并重新走预检。 */
    public static final int ACTION_RETRY = 3;
    /** 控制器：调整停靠等待时间，value 为秒增量。 */
    public static final int ACTION_ADJUST_DWELL = 4;
    /** 控制器：调整应急余量，value 为百分点增量（+5 / -5）。 */
    public static final int ACTION_ADJUST_RESERVE = 5;
    /** 任意：请求刷新一次状态快照。 */
    public static final int ACTION_REQUEST_STATUS = 6;
    /** 加注接口：解除本端与航线的绑定。 */
    public static final int ACTION_DOCK_UNBIND = 7;
    /** 控制器：请求重新下发“可选接口 / 可选火箭”列表。 */
    public static final int ACTION_REQUEST_OPTIONS = 8;
    /** 控制器：把某个加注接口绑定为端点。value=0 → A，value=1 → B；text = dim|x|y|z。 */
    public static final int ACTION_BIND_DOCK = 9;
    /** 控制器：绑定火箭核心（即一艘已组装火箭）。text = 火箭实体 UUID。 */
    public static final int ACTION_BIND_ROCKET = 10;
    /** 加注接口：保存别名。text = 新别名。 */
    public static final int ACTION_SET_ALIAS = 11;
    /** 装卸平台：切换装货 / 卸货模式。 */
    public static final int ACTION_LOADING_PLATFORM_TOGGLE_MODE = 12;
    /** 装卸平台：直接设置模式。value = {@code LoadingPlatformMode} 序号。 */
    public static final int ACTION_LOADING_PLATFORM_SET_MODE = 13;
    /** 装卸平台：调整装卸等待时长（秒增量，正负 5）。 */
    public static final int ACTION_LOADING_PLATFORM_ADJUST_WAIT = 14;
    /** 装卸平台：请求刷新一次状态快照（复用通用 ACTION_REQUEST_STATUS，这里只是留位）。 */
    public static final int ACTION_LOADING_PLATFORM_REQUEST_STATUS = 15;

    public static final Type<ShuttleActionPayload> TYPE = new Type<>(IndustryModule.id("shuttle_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShuttleActionPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeBlockPos(payload.pos);
                        buf.writeVarInt(payload.action);
                        buf.writeVarInt(payload.value);
                        buf.writeUtf(payload.text, 128);
                    },
                    buf -> new ShuttleActionPayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(),
                            buf.readUtf(128)));

    public ShuttleActionPayload(BlockPos pos, int action, int value) {
        this(pos, action, value, "");
    }

    @Override
    public Type<ShuttleActionPayload> type() {
        return TYPE;
    }
}
