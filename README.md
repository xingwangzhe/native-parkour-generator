# NativeParkourGenerator

Minecraft Java 原生跑酷地图生成器。使用可复现的随机种子生成真实原版方块，不依赖游戏外的方块渲染器、图像合成或预录制轨迹。

## 功能

- 面向 Minecraft Java **26.3** 与 Fabric，服务器端生成实际方块。
- 可重复种子、6–160 组平台、1–12 并行通道；每六组设置共同落点，便于群体跑酷与镜头编排。
- 独立立体分支布局：限制实际横纵占地，指定主路线跳数和净爬升，多段折返、分流和汇合。
- 三档常规难度，另有 `crowd` 群体模式：14–18 格平坦落台、7 格宽独立车道、1 格纵向空隙、无高差和左右偏移；实际能否通过仍取决于玩家或所用寻路模组。
- 生成前检查目标位置，不覆盖已有方块。按游戏 tick 分批放置，避免一次性提交整张地图。
- 独立 Java 路线规划核心；不需要第三方群体寻路或渲染模组即可生成地图。

## 使用

安装 Minecraft Java 26.3、Fabric Loader 和对应 Fabric API，从 [Release](https://github.com/xingwangzhe/native-parkour-generator/releases) 下载或自行构建 `nativeparkour-0.3.0.jar` 并放入独立实例的 `mods` 目录。开发阶段建议使用新创造模式世界，远离已有建筑，在足够大的空中区域执行。

```text
/execute positioned 0 151 0 run nativeparkour generate 721 60 6 normal
/nativeparkour status
/nativeparkour cancel
```

生成方向为世界 +Z，起点为执行者脚下的方块，起始高度由执行位置决定，平台组数、车道数和难度可调。难度为 `easy`、`normal`、`advanced` 或 `crowd`。群体模式适合长直线寻路实验，例如 `/execute positioned 0 151 0 run nativeparkour generate 721 6 6 crowd`；并不保证第三方单位能自动跳跃和完赛。`cancel` 停止生成，不撤销已放置方块。请留好存档备份；预检遇到非空气方块会停止，不会强制覆盖。

### 立体分支布局（可选）

```text
/execute positioned 0 151 0 run nativeparkour spatial 721 20 55 79 12 3
```

`spatial <seed> <steps> <width> <depth> <height> <paths>`

| 参数 | 约束与含义 |
|---|---|
| seed | 可复现随机种子；决定镜像方向、爬升分布和材质 |
| steps | 主路线准确跳跃次数，6–160 |
| width | X 向占地上限，31–255 格；不强制铺满 |
| depth | Z 向占地上限，7–255 格；须容纳所选分支 |
| height | 相对起点的精确净爬升，0–min(80, steps) 格 |
| paths | 每个分岔段的可选路径数，1–4（包括主路线） |

从命令位置脚下开始，按 X 轴来回折返、沿 +Z 转向，并逐级爬升。分支之间共用入口和出口，所有连接都是 7×7 原版平台、1 格真实空隙、至多 1 格高差。空间不足时直接拒绝，不悄悄扩大尺寸或生成断链。高度仅代表连续上升范围，不代表整座地形的随机起伏。原版玩家和不同导航模组的实际通过能力仍需要实测。

可直接生成机器可读的路线清单，例如上述短布局的 JSON：

```bash
java -cp build/nativeparkour-0.3.0.jar io.github.xingwangzhe.nativeparkour.SpatialCoursePlan 721 6 55 23 0 3 > course.json
```

`tiles` 坐标均相对起点中心（实际方块坐标 = 执行位置向下取整后减 1 格 Y，再加清单相对坐标）；`y` 表示平台方块层，`standY` 表示平台上站立高度；`minX/maxX/minZ/maxZ` 为含端点的方块包围盒。`spine` 和 `edges` 引用 tile ID，`forks` 中各条 `paths` 包括该路线所经节点和专属验证用 `marker`。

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

输出 `build/nativeparkour-0.3.0.jar`。无需安装第三方群体寻路或渲染模组。单独验证路线规划：

```bash
mkdir -p build/core
javac -d build/core src/main/java/io/github/xingwangzhe/nativeparkour/{CoursePlan,SpatialCoursePlan}.java src/test/java/io/github/xingwangzhe/nativeparkour/{CoursePlanTest,SpatialCoursePlanTest}.java
java -cp build/core io.github.xingwangzhe.nativeparkour.CoursePlanTest
java -cp build/core io.github.xingwangzhe.nativeparkour.SpatialCoursePlanTest
```

本地 Java 测试已通过 2464 组常规/群体路线测试、1225 组立体分叉布局测试与 12 项非法参数拒绝测试。示例种子 721 生成约 360 格长、6 道、10,820 个原版方块。代码测试证明几何约束及确定性，不代表所有真实玩家或第三方虚拟单位一定能够跑完整条路线。已在 Minecraft Java 26.3 / Fabric 隔离世界实测 `seed=721, sections=60, lanes=6, normal`，服务端完成日志 `NATIVE_PARKOUR_COMPLETE blocks=10820`。立体样例 `seed=721, steps=20, width=55, depth=79, height=12, paths=3` 已在独立 Minecraft Java 26.3 / Fabric 世界实际生成：占地 55×71 格、净爬升 12 格、51 个平台、3 处分流汇合、2499 个方块（独立兼容试验中的自动单位曾到达三条路径的落点，尚未出现全程完赛）。本生成器不包含实体寻路、批量实体渲染或皮肤资源。

## 参考与许可证

- 设计灵感：[PadaCS/MCParkour_Generator](https://github.com/PadaCS/MCParkour_Generator)（原作者 PadaCS / padaAI）。本仓库独立实现 Java 规划器和 Minecraft 方块写入，不复制原项目代码、贴图或二进制文件；原项目无明确统一代码许可，不将其重新许可为 MIT。
- 本仓库原创代码使用 [MIT License](LICENSE)。Minecraft 属于 Mojang/Microsoft；本项目与其无隶属关系。
