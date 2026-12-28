# NativeParkourGenerator

Minecraft Java 原生跑酷地图生成器。使用可复现的随机种子生成真实原版方块，不依赖游戏外的方块渲染器、图像合成或预录制轨迹。

## 功能

- 面向 Minecraft Java **26.3** 与 Fabric，服务器端生成实际方块。
- 可重复种子、6–160 组平台、1–12 并行通道；每六组设置共同落点，便于群体跑酷与镜头编排。
- 三档难度，逐级调整空隙和高差；实际能否通过仍取决于玩家或所用寻路模组。
- 生成前检查目标位置，不覆盖已有方块。按游戏 tick 分批放置，避免一次性提交整张地图。
- 独立 Java 路线规划核心；不依赖 Eric 的模组即可生成地图。

## 使用

安装 Minecraft Java 26.3、Fabric Loader 和对应 Fabric API，从 [Release](https://github.com/xingwangzhe/native-parkour-generator/releases) 下载或自行构建 `nativeparkour-0.1.0.jar` 并放入独立实例的 `mods` 目录。开发阶段建议使用新创造模式世界，远离已有建筑，在足够大的空中区域执行。

```text
/execute positioned 0 151 0 run nativeparkour generate 721 60 6 normal
/nativeparkour status
/nativeparkour cancel
```

生成方向为世界 +Z，起点为执行者脚下的方块，起始高度由执行位置决定，平台组数、车道数和难度可调。难度为 `easy`、`normal` 或 `advanced`。`cancel` 停止生成，不撤销已放置方块。请留好存档备份；预检遇到非空气方块会停止，不会强制覆盖。

## 从源码构建

使用 JDK 25、Python 3（仅构建时解包 Fabric API 内嵌依赖）、已授权安装的 Minecraft 26.3 和 Fabric API/Loader JAR。设置：

```bash
export JAVA_HOME=/path/to/jdk25
export MC_JAR=/path/to/minecraft-26.3.jar
export FABRIC_API_JAR=/path/to/fabric-api-for-26.3.jar
export FABRIC_LOADER_JAR=/path/to/fabric-loader.jar
export MC_LIB_DIR=/path/to/minecraft/libraries
./build-local.sh
```

输出 `build/nativeparkour-0.1.0.jar`。无需安装 Eric 大规模战斗模组。单独验证路线规划：

```bash
mkdir -p build/core
javac -d build/core src/main/java/io/github/xingwangzhe/nativeparkour/CoursePlan.java src/test/java/io/github/xingwangzhe/nativeparkour/CoursePlanTest.java
java -cp build/core io.github.xingwangzhe.nativeparkour.CoursePlanTest
```

本地 Java 测试已通过 1848 组确定性/边界案例与 4 项非法参数拒绝测试。示例种子 721 生成约 360 格长、6 道、10,820 个原版方块。代码测试证明几何约束及确定性，不代表所有真实玩家或第三方虚拟单位一定能够跑完整条路线。已在 Minecraft Java 26.3 / Fabric 隔离世界实测 `seed=721, sections=60, lanes=6, normal`，服务端完成日志 `NATIVE_PARKOUR_COMPLETE blocks=10820`。群体第三方寻路与多皮肤显示属于独立兼容试验，不属于本生成器的通用保证。

## 参考与许可证

- 设计灵感：[PadaCS/MCParkour_Generator](https://github.com/PadaCS/MCParkour_Generator)（原作者 PadaCS / padaAI）。本仓库独立实现 Java 规划器和 Minecraft 方块写入，不复制原项目代码、贴图或二进制文件；原项目无明确统一代码许可，不将其重新许可为 MIT。
- 可选个人试验：[Eric 表哥](https://space.bilibili.com/262531142) 的大规模战斗模组。该模组不是本仓库的依赖，不随本仓库分发；它的文件、着色器和材质不受本仓库 MIT 许可覆盖。
- 本仓库原创代码使用 [MIT License](LICENSE)。Minecraft 属于 Mojang/Microsoft；本项目与其无隶属关系。
