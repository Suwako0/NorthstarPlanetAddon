package com.suwako.northstarplanetaddon.industry;

/**
 * 骨架冒烟检查桩（D 阶段跑 {@code mc_gradle build} 时会一起编译）。
 *
 * <p>刻意做成<b>自包含</b>：不依赖 JUnit，也不引用主源集里带 Minecraft 类型的类 ——
 * 当前工程的 {@code compileTestJava} 类路径上没有 Minecraft / NeoForge 依赖，
 * 引用它们会编不过。这里只保留恒真断言，作为「测试源集可编译」的锚点；
 * 等 C 阶段有纯逻辑（矿池权重、转速→容量换算等）后，再把它们搬进来做真断言。</p>
 */
public final class IndustrySkeletonSmokeTest {

    private IndustrySkeletonSmokeTest() {
    }

    public static void main(String[] args) {
        // 恒真断言：骨架阶段的唯一目的是让测试源集有东西可编译。
        check(true, "skeleton smoke assertion");
        System.out.println("[industry] skeleton smoke test passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
