# CIVITAS 答辩速查

## 开场白（约 30 秒）

我做的是一个基于 Java 21 和 Swing 的社会治理仿真系统。玩家从三个虚构国家中选择一个，在 16 个季度内安排预算、实施政策和处理事件。系统有 13 项国家指标、6 类社会群体、28 项政策和 44 个事件。我想展示的是，同一场港口故障，花钱维修和调整班次会带来怎样的差异。通过存档和事件触发依据，可以复现两种选择并解释结果。

## 现场演示（约 3 分钟）

在项目目录运行 `java -jar target/civitas.jar`。选岚湾共和国，种子填 6。以下结果用当前 JAR 实测。

1. **首季直接结算。** 点击「新建模拟」和「结束季度」。进入第 2 季度后，指向左下角的上季收支。税收 40.48 亿，支出 33.80 亿，还本 6.67 亿。储备从 120 亿变成 120.01 亿，债务降到 73.33 亿。
2. **解释港口故障。** 点击右上角「触发依据」。五个事件权重合计 21，加上无事件的权重 10，总权重为 31。港口故障占 1–6，概率为 6 ÷ 31 ≈ 19.35%。抽签数是 2，所以命中它。
3. **保存分支起点。** 点击「保存」，记下文件名。点击「处理事件」并选「紧急维修」。总览显示本季已付 5 亿。结束季度后，点击「触发依据」，指出码头复查来自上季的紧急维修。
4. **比较另一条路线。** 返回主菜单，读取刚才的存档。改选「调整运输班次」，结束季度。查看第 3 季度的触发依据，这次是加权抽取。用下方时间轴回看第 1 季度，再返回当前季度。
5. **演示延迟政策。** 在第 3 季度打开「政策管理」，筛选医疗，实施「乡村诊所」。通过费 12 亿，本季预计维护费为 0，执行期 Q5–Q8。若时间紧，展示费用区即可。

| 第 2 季度的选项 | 结算后储备（亿） | 经济指数 | 基础设施 | 第 3 季度事件 |
|---|---:|---:|---:|---|
| 紧急维修 | 116.51 | 55.33 | 55.70 | 码头复查，连锁触发 |
| 调整运输班次 | 119.71 | 54.31 | 54.70 | 电网检修，抽签数 44 |

讲解时强调，维修的 5 亿在选择时就扣了。两条路线的期末储备只差 3.20 亿，因为税收和还本金额也随决策变化。电网检修是这一局的抽签结果，调整班次本身没有指定后续事件。

## 老师要求打开源码时

**先打开 [SimulationEngine.java](src/main/java/civitas/engine/SimulationEngine.java)，记住四个入口。**

- [adopt](src/main/java/civitas/engine/SimulationEngine.java:144) 检查政策资格，立即扣费，登记通过季度。延迟政策也在通过时付费。
- [choose](src/main/java/civitas/engine/SimulationEngine.java:157) 检查事件与选项，执行效果。紧急维修会把后续事件编号、原事件标题和选项名放进 followUp。
- [apply](src/main/java/civitas/engine/SimulationEngine.java:176) 复制指标与群体数据，应用变化量，限制数值范围，重新计算公众支持度，生成新状态。
- [endQuarter](src/main/java/civitas/engine/SimulationEngine.java:206) 检查任期和待办事件，计算本季有效政策，结算财政，更新社会指标，保存快照，清空本季费用。任期未结束时再选下一季事件。

**一个容易被问到的细节**。结算时，财政引擎用 current 计算税收，社会引擎用叠加了周期效果的 updated 更新指标。因此，临时减税可以影响当季税收，岗位培训的周期效果会在本季结算中改变失业率，进而影响下季税收。

## 每个源文件的职责

项目有 22 个主程序 Java 文件和 1 个测试文件。点击文件名可直接定位。主程序位于 `src/main/java/civitas`。

### 程序入口与仿真引擎

| 文件 | 答辩时怎么讲 |
|---|---|
| [Main.java](src/main/java/civitas/Main.java) | 程序入口。main 通过 SwingUtilities.invokeLater 在事件分派线程创建并显示主窗口。 |
| [Simulation.java](src/main/java/civitas/engine/Simulation.java) | 仿真接口，定义 16 季度的任期、查询和决策方法。内部 Action 记录操作编号与选项编号。 |
| [SimulationEngine.java](src/main/java/civitas/engine/SimulationEngine.java) | 实现 Simulation，协调四个子引擎。current 是当前状态，history 是结算快照，actions 用于读档重放，triggers 保存每季筛选依据。 |
| [PolicyEngine.java](src/main/java/civitas/engine/PolicyEngine.java) | availability 检查重复实施、每季两项上限、剩余任期、余额、指标条件和互斥。upkeep 汇总本季生效政策的维护费。 |
| [EventEngine.java](src/main/java/civitas/engine/EventEngine.java) | select 优先处理连锁事件，再检查到期事件，最后对符合条件的普通事件加权抽签。condition 生成入选条件说明。 |
| [FiscalEngine.java](src/main/java/civitas/engine/FiscalEngine.java) | settle 计算税收、公共服务、失业救助、利息和维护费。资金不足自动借款，余额超过 100 亿时用超额部分的 25% 还本，最多还清债务。 |
| [SocietyEngine.java](src/main/java/civitas/engine/SocietyEngine.java) | update 根据经济、教育、医疗等指标和群体诉求更新状态。publicSupport 按人口权重计算公众支持度。 |

### 数据模型

| 文件 | 答辩时怎么讲 |
|---|---|
| [Scenario.java](src/main/java/civitas/model/Scenario.java) | 三个国家的初始参数。先设置共同基线，再覆盖各国差异。青岭失业率高，临汐债务高、环境指数低。 |
| [Metric.java](src/main/java/civitas/model/Metric.java) | 枚举统一 13 项国家指标的标识、中文名和单位，供计算和界面共同使用。 |
| [GroupId.java](src/main/java/civitas/model/GroupId.java) | 定义六类群体的人口占比、影响力和主要诉求。劳动者占 35%，关注失业率。 |
| [Catalog.java](src/main/java/civitas/model/Catalog.java) | 定义政策、事件、选项、条件和效果。Policy 的 firstQuarter、lastQuarter、activeIn 统一计算执行区间。 |
| [Snapshot.java](src/main/java/civitas/model/Snapshot.java) | 季度状态记录。用 Map.copyOf 和 List.copyOf 固定集合内容。value 统一读取财政金额和其他指标。 |
| [Budget.java](src/main/java/civitas/model/Budget.java) | 保存收支明细。spending 汇总公共服务、救助、利息、维护费和决策费。借款和还本单列。 |
| [EventTrigger.java](src/main/java/civitas/model/EventTrigger.java) | 保存触发类型、原因、候选项、总权重和抽签数。Candidate.contains 判断抽签数是否落在该项区间内。 |

### 服务与图形界面

| 文件 | 答辩时怎么讲 |
|---|---|
| [CatalogLoader.java](src/main/java/civitas/service/CatalogLoader.java) | 用 Jackson 从类路径读取 JSON，检查编号、费用、时间、政策引用和事件选项，要求每个事件至少有一个免费方案。 |
| [SaveService.java](src/main/java/civitas/service/SaveService.java) | save 写入临时文件后原子移动到正式路径。load 按配置版本、国家、种子和操作顺序重建模拟。 |
| [StatisticsService.java](src/main/java/civitas/service/StatisticsService.java) | evaluate 读取开局和期末快照，计算财政、就业与经济、公共服务、社会凝聚四项得分。各项限制在 0–100，综合分取平均值。 |
| [MainFrame.java](src/main/java/civitas/ui/MainFrame.java) | 主窗口。CardLayout 切换菜单与总览。render 刷新界面，renderCosts 显示费用和执行期，displayQuarter 区分当前决策季度与历史季度。 |
| [DecisionDialog.java](src/main/java/civitas/ui/DecisionDialog.java) | 政策和事件弹窗。按领域筛选政策，显示费用、效果和禁用原因，按钮调用 adopt 或 choose。 |
| [TriggerDialog.java](src/main/java/civitas/ui/TriggerDialog.java) | 根据触发类型展示计划季度、连锁来源或候选概率表。高亮命中项，读取引擎保存的结果。 |
| [TrendPanel.java](src/main/java/civitas/ui/TrendPanel.java) | 重写 paintComponent，将季度映射到横坐标，将指标值按最小值和最大值缩放到纵坐标，连线绘制趋势。 |
| [Theme.java](src/main/java/civitas/ui/Theme.java) | 集中管理配色、标签、按钮和数字格式，统一界面风格。 |

### 配置、测试与其他文件

| 文件或目录 | 用途 |
|---|---|
| [catalog.json](src/main/resources/catalog.json) | 新局配置。P03 是乡村诊所，E01 是港口故障，紧急维修的 followUp 指向 E02 码头复查。 |
| [catalog-v1.json](src/main/resources/catalog-v1.json) | 旧版 8 项政策、12 个事件。旧存档用它恢复原有抽签范围。 |
| [SimulationTest.java](src/test/java/civitas/SimulationTest.java) | 10 项 JUnit 测试，覆盖首季手算、政策限制、事件分支、触发依据、存档恢复、历史隔离和完整任期。 |
| [pom.xml](pom.xml) | Maven 构建配置，指定 Java 21、Jackson 和 JUnit。Shade 插件把运行依赖打入 JAR。 |
| [.gitignore](.gitignore) | 指定 Git 忽略的构建目录、IDE 文件和本地存档。 |
| `saves/*.json` | 用户手动保存的独立文件。文件名含国家、已结算季度和 UUID。 |
| [target/civitas.jar](target/civitas.jar) | 可运行的打包产物。target 还包含编译结果和测试报告。 |
| [README.md](README.md) | 运行说明、演示路线和功能介绍。 |
| [CIVITAS-总体设计.md](CIVITAS-总体设计.md) | 早期设计方案。实际类名和存档方式以源码为准。 |
| [报告.docx](报告.docx) | 课程报告模板。 |
| [CIVITAS课程设计报告.docx](CIVITAS课程设计报告.docx) | 完成稿。正文第 8 页起是测试，第 14 页起是源码清单。 |

## 常见追问

**为什么用多种集合？**  
ArrayList 保留季度和操作顺序，按下标查历史。HashSet 快速判断事件是否处理过。LinkedHashMap 记录政策和通过季度，并保持实施顺序。EnumMap 用枚举作键，适合按指标或群体查值。

**怎么保证同一局能重现？**  
每季用 seed + quarter 构造 Random，候选按事件编号排序。存档记录版本、国家、种子和操作序列。读取时依次重放。给定相同规则和操作顺序，抽签和状态变化可复现。规则变更时要保留对应版本，否则旧档可能出现偏差。

**为什么第 2 季度看的是第 1 季度收支？**  
Q0 是开局，history 下标 1 是第 1 季度结算快照。第 2 季度尚在决策，费用区显示本季已付和预计维护费。事件记录从第 1 季度开始，因此 trigger(q) 读取下标 q − 1。

**如何避免重复扣费？**  
通过政策或选择事件时，apply 已经扣除费用。decisionCost 只用于报表汇总。结算时只再扣公共支出、利息和维护费。结算完成后清零。

**公众支持度怎么算？为什么用 BigDecimal？**  
六类群体支持度乘以各自人口权重再求和。首季加权结果是 60.015，浮点累加曾使结果显示为 60.01。改用 BigDecimal 累加，最后按 HALF_UP 保留两位，得到 60.02。

**面向对象体现在哪里？**  
Simulation 定义接口，SimulationEngine 实现接口并组合四个子引擎。MainFrame 通过接口调用业务逻辑。TrendPanel 继承 JPanel 并重写绘图方法。Snapshot 用 record 和不可修改的集合保护历史数据。

**模型有哪些局限？**  
人口权重固定，经济和社会变化采用简化公式，评分适合比较模拟路线。六类群体是仿真对象，系统由一名决策者操作。存档依赖规则版本和重放顺序。

## 上台前记住这三个数字

**16** 个季度，**17** 个快照（含 Q0），**10** 项自动测试通过。演示时优先讲清楚一次抽签、一次决策和一次读档。
