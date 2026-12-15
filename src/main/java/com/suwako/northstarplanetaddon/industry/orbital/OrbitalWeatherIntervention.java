package com.suwako.northstarplanetaddon.industry.orbital;

import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.mars.world.Sandstorm;
import com.suwako.northstarplanetaddon.mercury.world.SolarStormManager;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * 轨道气象干预弹的天气驱散逻辑：把当前维度上所有进行中的天气系统一次性收掉。
 *
 * <ul>
 *   <li><b>原版天气</b>（主世界）：{@code setWeatherParameters} 放晴；</li>
 *   <li><b>火星沙尘暴</b>：{@link Sandstorm#stop(ServerLevel)}；</li>
 *   <li><b>水星太阳风暴</b>：{@link SolarStormManager#stop(MinecraftServer)}；</li>
 *   <li><b>金星硫酸季风</b>：{@link AcidMonsoonManager#stop(ServerLevel)}。</li>
 * </ul>
 *
 * <p>沙尘暴 / 太阳风暴 / 酸雨都是本附属自己管理的维度级状态（不借用原版 {@code isRaining}），
 * 所以必须分别调用各自的状态机停止接口，不能只调 {@code setWeatherParameters}。</p>
 *
 * <p>本类只在服务端调用。</p>
 */
public final class OrbitalWeatherIntervention {

    /** 被驱散的天气种类（每种的提示文案键）。 */
    public enum ClearedWeather {
        /** 原版雷雨（主世界）。 */
        VANILLA_RAIN("message.northstar_planet_addon.orbital_weather_cleared"),
        /** 火星沙尘暴（含强化沙尘暴）。 */
        SANDSTORM("message.northstar_planet_addon.orbital_weather_cleared_sandstorm"),
        /** 水星太阳风暴。 */
        SOLAR_STORM("message.northstar_planet_addon.orbital_weather_cleared_solar_storm"),
        /** 金星硫酸季风（酸雨）。 */
        ACID_MONSOON("message.northstar_planet_addon.orbital_weather_cleared_acid_monsoon");

        public final String messageKey;

        ClearedWeather(String messageKey) {
            this.messageKey = messageKey;
        }
    }

    private OrbitalWeatherIntervention() {
    }

    /**
     * 把当前维度上所有进行中的天气驱散掉。
     *
     * @return 本次实际驱散的天气种类（空列表 = 当前本来就没天气可驱散）
     */
    public static List<ClearedWeather> clear(ServerLevel level) {
        List<ClearedWeather> cleared = new ArrayList<>();
        MinecraftServer server = level.getServer();

        // 原版天气只存在于主世界：非主世界维度的 setWeatherParameters 落在 DerivedLevelData 上是空实现，
        // 而它的 isRaining() 还会代理主世界，所以这里必须限定维度，避免在别的星球上误清主世界的雨。
        // 注意读的是 levelData 的权威标志位，而不是 Level.isRaining()——后者读的是 1 秒缓动的
        // rainLevel 渲染插值（刚下雨时还是 false，会漏判）。
        if (Level.OVERWORLD.equals(level.dimension())
                && (level.getLevelData().isRaining() || level.getLevelData().isThundering())) {
            level.setWeatherParameters(IndustryConfig.orbitalWeatherClearTicks(), 0, false, false);
            cleared.add(ClearedWeather.VANILLA_RAIN);
        }

        // 火星沙尘暴：维度级状态机（Sandstorm 只接受 northstar:mars 的 ServerLevel）。
        if (Sandstorm.isMars(level) && Sandstorm.isActive(level)) {
            Sandstorm.stop(level);
            cleared.add(ClearedWeather.SANDSTORM);
        }

        // 水星太阳风暴：全局状态，存放在主世界 SavedData 里，停止时按 server 操作。
        if (SolarStormManager.MERCURY.equals(level.dimension())
                && SolarStormManager.state(server).isActive()) {
            if (SolarStormManager.stop(server)) {
                cleared.add(ClearedWeather.SOLAR_STORM);
            }
        }

        // 金星硫酸季风（northstar:venus 与 northstar_planet_addon:venus_clouds 两个维度共用一份状态）。
        if (AcidMonsoonManager.isVenusDimension(level) && AcidMonsoonManager.isActive(level)) {
            if (AcidMonsoonManager.stop(level)) {
                cleared.add(ClearedWeather.ACID_MONSOON);
            }
        }
        return cleared;
    }
}
