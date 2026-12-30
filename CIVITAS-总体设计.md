# CIVITAS 总体设计评审稿

基于 Java 的社会治理决策与动态资源管理仿真系统的设计与实现

建议采用 Java 21、Swing、Maven 和 Jackson JSON，单机运行。一个季度为一回合，任期四年。第一条可演示路径是新建国家、实施政策、处理事件、结算、存档、读档、查看趋势和任期总结。下列参数是首轮试算值，三人确认后作为共同开发基线。

## 1. 世界观与模拟规则

岚湾共和国由沿海工业带、内陆农业区和一座大学城组成。港口扩建带来订单，也加重了污染。内陆人口流向城市，乡村医疗和养老支出逐年增加。玩家接手一届政府，议会授权其每季度推出至多两项新政策，已有政策按约定期限执行。全国采用一套指标，地区差异通过事件和群体诉求体现。

新建时填写模拟名称和整数种子，默认种子由系统生成并显示。相同配置版本、种子和决策顺序应产生相同结果。玩家可以在一次关键决策前另存一份，比较不同方案。允许空过季度，必须处理当前事件。任期结束后保留完整历史，可继续查看和另存。

初始状态记作 Q0。开局进入 Q1，先检查开局事件。状态分为 DECISION 和 FINISHED。DECISION 内允许实施政策、选择事件方案、保存和结束季度。结算在一次调用中完成，失败时保留原状态。Q16 结算后进入 FINISHED，停止抽取新事件。

## 2. 国家状态与季度演算

### 2.1 统一指标

| Metric | 含义 | 初值 | 单位与范围 |
|---|---|---:|---|
| TREASURY | 财政储备 T | 120 | 亿湾元，≥0 |
| DEBT | 国家债务 D | 80 | 亿湾元，≥0 |
| POPULATION | 人口 P | 1000 | 万人，≥1 |
| ECONOMY | 经济 E | 55 | 0～100 |
| UNEMPLOYMENT | 失业率 U | 8 | 0～100%，变化按百分点 |
| STABILITY | 稳定 S | 65 | 0～100 |
| SUPPORT | 公众支持 A | 60 | 0～100 |
| EDUCATION | 教育 L | 58 | 0～100 |
| HEALTH | 医疗 H | 60 | 0～100 |
| ENVIRONMENT | 环境 V | 62 | 0～100 |
| INFRASTRUCTURE | 基建 I | 55 | 0～100 |
| INEQUALITY | 收入差距 G | 35 | 0～100，越低越好 |
| TAX_RATE | 综合税率 R | 20 | 5～40%，变化按百分点 |

财政金额用 BigDecimal，按分项四舍五入至 0.01 亿。人口和指数用 double，按阶段限幅并保留两位小数，采用 HALF_UP。公式中的百分数直接使用 20、8 等数值。每个阶段先读同一份输入，再统一写入结果。配置中的变化量使用原单位。

### 2.2 六类群体

人口权重固定，影响力用于稳定度计算。每类群体有独立的支持度、诉求指标和按政策领域配置的敏感系数。初始支持度均为 60。

| GroupId | 人口权重 | 影响力 | 主要诉求 | 敏感系数示例 |
|---|---:|---:|---|---|
| WORKERS 劳动者 | 35% | 1.2 | 失业率下降 | 就业 1.3 |
| OWNERS 企业主 | 10% | 1.5 | 经济增长 | 财政 1.4 |
| EXPERTS 知识群体 | 15% | 1.1 | 教育提升 | 教育 1.5 |
| CIVIL 公务体系 | 10% | 1.3 | 稳定提升 | 财政 1.2 |
| FARMERS 农业人口 | 15% | 0.9 | 环境改善 | 环境 1.3 |
| RETIREES 退休人口 | 15% | 0.8 | 医疗提升 | 医疗 1.5 |

未指定的敏感系数为 1。政策对某群体的直接支持变化 = 配置基值 × 该领域敏感系数。事件直接使用配置基值。每次直接变化后重新计算公众支持，供下一次决策判断。

### 2.3 结算顺序

1. **决策阶段**。政策和事件选项立即扣费，应用即时效果，写入本季度决策日志。费用超过现有储备时拒绝操作。每个事件至少有一个免费方案。
2. **财政**。以决策后的指标计算收入和基础支出，另计本季到期的政策维护费。季度报表把已扣的决策费用计入总支出一次。

   - 税收 = 0.04 × P × (E / 50) × (R / 20) × (1 − U / 100)
   - 公共服务 = 0.025 × P
   - 失业救助 = 0.001 × P × U
   - 利息 = 0.01 × D
   - 可用余额 = 当前储备 + 税收 − 公共服务 − 失业救助 − 利息 − 维护费
   - 余额为负时自动借入缺口，储备归零。余额超过 100 时，用超出部分的 25% 还本，最多偿清现有债务。借款和还本单列。

3. **政策**。汇总本季到期的首次效果和周期效果，统一应用。记此时的状态为 X。以下公式右侧全部取 X，左侧为本季自然变化量。

   | 指标 | 自然变化量 |
   |---|---|
   | 经济 | 0.30 + 0.02 × (I − 55) + 0.015 × (L − 58) + 0.01 × (S − 65) − 0.08 × (R − 20) − 0.002 × D |
   | 失业率 | 0.04 × (55 − E) + 0.02 × (58 − L) − 0.10 |
   | 人口 | P × (0.001 + 0.00005 × (H − 60) − 0.00005 × (U − 8)) |
   | 环境 | −0.10 − 0.02 × (E − 55) |
   | 医疗 | 0.02 × (V − 62) − 0.01 × (U − 8) |
   | 基建 | −0.15 |
   | 教育 | −0.05 |
   | 收入差距 | 0.04 × (U − 8) − 0.02 × (L − 58) |

4. **群体**。以本季更新后指标与上季快照之差计算诉求变化。失业率取下降量，其余取上升量。各群体支持度在直接效果的基础上再加 0.5 × 诉求变化 − 0.03 × (G − 35)，限幅到 0～100。公务体系使用上季稳定度与本季决策后稳定度之差，方向为本季减上季，避免循环依赖。
5. **综合指标**。A = Σ(人口权重 × 群体支持度)。影响加权支持 B = Σ(人口权重 × 影响力 × 支持度) / Σ(人口权重 × 影响力)。稳定度在 X 的基础上增加 0.08 × (B − 60) − 0.20 × (U − 8) − 0.05 × (G − 35)，这里 U、G 取本季更新值。
6. **交接**。封存本季快照、收支、决策与群体状态。若还有下一季，推进季度并用刚封存的状态筛选事件。新事件归入下一季日志。

### 2.4 手算验收

以初始状态、无事件和无政策为测试输入。Q1 税收为 40.48，公共服务 25.00，救助 8.00，利息 0.80，经营结余 6.68。还本 6.67 后储备 120.01，债务 73.33。经济 55.15，失业率 7.90，人口 1001.00，环境 61.90，基建 54.85，教育 57.95。劳动者支持度 60.05，公众支持 60.02，稳定度 65.02。

### 2.5 任期评价

总结页显示 Q0 与 Q16 的差值、任期收支、债务峰值、各群体支持最低点及关键决策。四个维度各 0～100，分别限幅后取等权平均。保留分项，方便比较不同治理路线。

- 财政 = 50 + 0.25 × 储备变化 − 0.25 × 债务变化。
- 就业与经济 = (E + 100 − 5 × U) / 2。
- 公共服务 = (L + H + I + V) / 4。
- 社会凝聚 = (S + A + 100 − G) / 3。

## 3. 政策、事件与配置

### 3.1 政策执行

政策定义与执行记录分开。定义由 policies.json 提供，执行记录只保留政策 ID、通过季度和已执行次数。通过前校验编号、条件、余额、本季名额、重复和互斥。已通过的政策在等待期和执行期内禁止实施与其互斥的政策，结束后解除限制。即时政策在通过当季保持互斥。每项政策每届只可通过一次。

通过季度为 q，首次结算季度为 q + delay，最后为 q + delay + duration − 1。duration 为 0 时仅执行即时效果，delay 必须为 0。持续政策若无法在任期内完整执行，界面显示最晚通过季度并禁用。首次结算应用 onStart，所有执行季度均应用 periodic 并收取 upkeep。

| 样例 | 通过费 | 延迟 | 期限 | 作用 |
|---|---:|---:|---:|---|
| P01 临时减税 | 0 | 0 | 0 | 税率立即下降 2 点，企业主支持基值 +2 |
| P02 岗位培训 | 6 | 0 | 3 | 每季维护 1，失业率 −0.4，劳动者支持基值 +1 |
| P03 乡村诊所 | 12 | 2 | 4 | 首次医疗 +3，每季医疗 +0.5，维护 2 |
| P04 财政增收 | 0 | 0 | 0 | 税率 +2，企业主支持基值 −2，与 P01 当季互斥 |

P03 在 Q2 通过时立即支付 12，Q4 首次增加医疗 3.5，Q4～Q7 共付维护费 8。界面同时显示等待时间、费用和预计生效区间。

配置示例采用统一的 Effect 结构。条件数组按 AND 处理，支持 GE、LE、EQ、GT、LT。缺省效果为空，缺省费用为零。

```json
{
  "id": "P02",
  "name": "岗位培训",
  "description": "补贴企业为失业居民提供培训岗位",
  "domain": "EMPLOYMENT",
  "conditions": [{"metric": "UNEMPLOYMENT", "op": "GE", "value": 5}],
  "cost": 6,
  "upkeep": 1,
  "delay": 0,
  "duration": 3,
  "immediate": {},
  "onStart": {},
  "periodic": {
    "metrics": {"UNEMPLOYMENT": -0.4},
    "groups": {"WORKERS": 1}
  },
  "excludes": []
}
```

### 3.2 事件筛选

每季度最多展示一个事件。定时与连锁事件使用待办队列，按到期季度、连锁优先、事件 ID 排序。逾期项目顺延，过期条件失效时移除。配置校验须保证必达事件有足够的任期窗口。普通事件只有在队列为空时参与抽取。

| 类型 | 规则 | 示例 |
|---|---|---|
| TIMED | 指定季度进入队列 | Q4 年度预算听证 |
| CHAIN | 选项指定后续事件和至少一季的延迟 | 港口修复后复查 |
| CONDITIONAL | 指标或历史条件满足后参与抽取 | 失业率 ≥10 且未通过 P02 |
| RANDOM | 按权重参与抽取 | 港口设备故障 |

筛选时检查触发条件、已通过政策、历史选项、冷却期和出现次数。默认每个事件仅出现一次。普通候选按 ID 排序，加入权重 10 的空事件，再按累计权重抽一次。候选权重为 3 和 7 时，出现概率分别为 15% 和 35%，空事件为 50%。每季度使用 new Random(seed + quarter) 生成一次抽签值，读取存档直接恢复当前事件。

事件示例中 E02 为连锁事件，只有选择 REPAIR 才进入队列。若后续事件超出任期，界面显示本届无法复查，仍允许处理当前故障。

```json
{
  "id": "E01",
  "type": "RANDOM",
  "title": "港口设备故障",
  "description": "两台装卸设备停机，出口订单开始积压。",
  "weight": 3,
  "conditions": [],
  "options": [
    {
      "id": "REPAIR",
      "label": "紧急维修",
      "cost": 5,
      "effect": {"metrics": {"INFRASTRUCTURE": 1}},
      "followUp": {"eventId": "E02", "delay": 1}
    },
    {
      "id": "WAIT",
      "label": "调整运输班次",
      "cost": 0,
      "effect": {"metrics": {"ECONOMY": -1}, "groups": {"OWNERS": -2}}
    }
  ]
}
```

groups.json 记录 id、name、weight、influence、concern、sensitivity 和 initialSupport。启动时统一检查 ID 唯一、引用有效、人口权重合计为 1、费用和时间合法、选项可用、连锁无环。禁止配置直接修改 TREASURY、DEBT 和 SUPPORT，分别由费用、财政和群体公式管理。

## 4. Java 类结构与模块接口

应用入口 Main 负责加载配置、组装服务和启动 Swing。统一包名 civitas，目录使用 Maven 标准布局。以下为接口约定和类图，供三人先评审。

| 路径 | 类型与职责 | 负责人 |
|---|---|---|
| src/main/java/civitas/model | 国家、群体、政策、事件、快照与存档数据 | A 负责状态与快照，B 负责配置与执行记录 |
| engine | SimulationEngine、FiscalEngine、SocietyEngine、PolicyEngine、EventEngine | A 负责前三个，B 负责后两个 |
| service | CatalogLoader、SaveService、StatisticsService | B 负责前两个，A 负责统计 |
| ui | MainFrame、DashboardPanel、PolicyPanel、EventPanel、HistoryPanel、SavePanel、SummaryPanel | C |
| src/main/resources | policies.json、events.json、groups.json、initial-state.json | B 维护前三个，A 维护初始状态 |
| saves | 本地存档目录，按用户运行目录定位 | B |

### 4.1 公共数据契约

| 类型 | 约定字段 |
|---|---|
| CountryState | treasury、debt 为 BigDecimal，其他指标为 double，按 Metric 读取。仅引擎持有可变状态 |
| GroupState | GroupId id、double support。权重和敏感系数来自 GroupDef |
| Effect | Map<Metric, Double> metrics、Map<GroupId, Double> groups |
| PolicyRun | String policyId、int adoptedQuarter、int appliedCount |
| PendingEvent | String eventId、int dueQuarter |
| Decision | int quarter、DecisionType type、String sourceId、String optionId、BigDecimal cost。政策的 optionId 为空 |
| Budget | revenue、service、relief、interest、upkeep、decisionCost、borrowed、repaid，均为 BigDecimal |
| Snapshot | int quarter、国家指标副本、群体支持副本、List<Decision> decisions、Budget budget、List<String> activePolicyIds |
| SimulationState | name、seed、quarter、phase、country、groups、policyRuns、pendingEvents、currentEventId、currentDecisions、history |
| GameView | 季度、阶段、指标、群体、可用政策及禁用原因、当前事件及选项、当季决策、历史、任期评价 |

Snapshot 和 GameView 使用不可变 record，嵌套集合也复制。Q0 的预算各项为零，决策列表为空。已通过政策、事件次数、冷却期和选项历史从 history 与 currentDecisions 推导。currentEventId 为空表示本季无待处理事件，已解决事件由决策记录展示。

### 4.2 UML 类图

```mermaid
classDiagram
    direction TB
    class Simulation {
        <<interface>>
        +newGame(String name, long seed) GameView
        +view() GameView
        +adopt(String policyId) GameView
        +choose(String eventId, String optionId) GameView
        +endQuarter() GameView
        +exportState() SimulationState
        +restore(SimulationState state) GameView
    }
    class SimulationEngine
    class SimulationState
    class CountryState
    class GroupState
    class Snapshot
    class PolicyRun
    class PendingEvent
    class GameView
    class FiscalEngine
    class SocietyEngine
    class PolicyEngine
    class EventEngine
    class Catalog
    class PolicyDef
    class EventDef
    class EventOption
    class GroupDef
    class Effect
    class CatalogLoader
    class SaveService
    class StatisticsService
    class MainFrame
    class ScreenPanel {
        <<abstract>>
        +render(GameView view) void
    }
    class DashboardPanel
    class HistoryPanel
    Simulation <|.. SimulationEngine
    MainFrame --> Simulation
    MainFrame --> SaveService
    MainFrame *-- "1..*" ScreenPanel
    ScreenPanel <|-- DashboardPanel
    ScreenPanel <|-- HistoryPanel
    ScreenPanel ..> GameView
    SimulationEngine *-- SimulationState
    SimulationEngine ..> GameView
    SimulationEngine --> FiscalEngine
    SimulationEngine --> SocietyEngine
    SimulationEngine --> PolicyEngine
    SimulationEngine --> EventEngine
    SimulationEngine --> StatisticsService
    SimulationState *-- CountryState
    SimulationState *-- "6" GroupState
    SimulationState *-- "1..17" Snapshot
    SimulationState *-- "0..*" PolicyRun
    SimulationState *-- "0..*" PendingEvent
    PolicyEngine --> Catalog
    EventEngine --> Catalog
    CatalogLoader ..> Catalog
    Catalog *-- "0..*" PolicyDef
    Catalog *-- "0..*" EventDef
    Catalog *-- "6" GroupDef
    EventDef *-- "2..*" EventOption
    EventOption --> Effect
    PolicyDef --> Effect
    SaveService ..> SimulationState
    StatisticsService ..> Snapshot
```

### 4.3 调用约定

| 调用 | 输入与返回 | 责任 |
|---|---|---|
| CatalogLoader.load() | 资源文件 → Catalog | B 校验配置，错误定位到文件、ID 和字段 |
| PolicyEngine.adopt(state, id) | 工作副本、政策 ID → Decision | B 校验、扣费、应用即时效果、登记执行计划 |
| PolicyEngine.due(state) | 当前季度 → DueEffects | B 返回维护费、汇总效果与到期记录，供 A 结算 |
| EventEngine.choose(state, eventId, optionId) | 工作副本、事件与选项 ID → Decision | B 校验、扣费、应用效果、安排后续 |
| EventEngine.select(state) | 新季度状态 → Optional<String> | B 处理队列和抽签 |
| FiscalEngine.settle(state, upkeep) | 当前状态和维护费 → Budget | A 更新储备和债务 |
| SocietyEngine.update(state, previous) | 当前状态、上季快照 → void | A 更新自然变化、群体和综合指标 |
| StatisticsService.evaluate(history) | 完整历史 → Evaluation | A 计算任期评价 |
| SaveService.save(slotId, state) | 档位 ID、状态副本 → void | B 写入存档 |
| SaveService.load(slotId) / list() | 档位 ID → SimulationState，或全部档位 → List<SaveInfo> | B 校验并读取 |

SimulationEngine 是唯一的状态提交入口。每次操作先在副本上完成，成功后替换当前状态并返回 GameView。A 统一追加 Decision、推进 PolicyRun、清理到期记录和封存快照。B 通过 A 提供的国家与群体更新方法应用 Effect。界面只调用 Simulation 和 SaveService。非法操作抛出 RuleException，读取或配置错误使用带上下文的异常，界面显示原因并保留当前画面。

存档包含 schemaVersion、catalogVersion、slotId、savedAt 和完整 SimulationState。档位使用 UUID 文件名，展示名可重复。存档先写同目录临时文件，校验后原子替换。读取前检查版本、状态范围、历史连续性和所有引用。配置版本变化时明确提示版本不匹配。恢复时保留本季已扣费用、待处理事件和等待中的政策。

## 5. 三人协同开发

### 5.1 首次联调前

三人共同确认 Metric、GroupId、Simulation、GameView、Effect、Snapshot 和 JSON 字段。A 先提交公共接口与初始状态，B 提交一项政策和一个事件的合法配置，C 用固定 GameView 验证界面布局。统一使用 Java 21、UTF-8、Maven 和 JUnit 5。依赖版本由一人维护在 pom.xml 中。

| 时间窗口 | A | B | C |
|---|---|---|---|
| 前 2 小时 | 确认状态和结算接口 | 确认配置和存档格式 | 确认视图字段及交互 |
| 第一天剩余时间 | 财政、自然变化、群体、快照 | 加载器、政策、事件、存档 | 主菜单、总览、政策与事件交互 |
| 第二天前半 | 接通完整结算和统计 | 接通延迟、连锁和读档 | 接入真实引擎、图表与总结 |
| 第二天后半 | 校准数值 | 扩充配置 | 完善反馈与布局 |
| 最后可用时段 | 三人一起回归、打包、演练答辩，预留至少 3 小时 |

首轮内容采用 8 项政策、12 个事件，覆盖全部机制。完整流程通过后，按领域扩充至 28 项政策和 44 个事件。政策分配为经济 4、财政 4、教育 4、医疗 4、环境 4、就业 4、保障 4。事件分配为随机 16、条件 16、定时 4、连锁 8。扩展功能仅在回归完成后安排。

### 5.2 Git 协作

- main 保持可运行。分支使用 feature/engine、feature/rules、feature/ui，按可运行的小功能提交，合并前由另一名成员检查。
- 公共契约变更先在群里发字段、调用示例和影响范围，三人同步更新。JSON 由 B 统一合并，避免同一文件反复冲突。
- 每次合并执行 mvn test，至少每天联调一次。提交前排除 target、IDE 私有配置和 saves。交付时验证打包后的 JAR 可从新目录启动并读取内置配置。

### 5.3 联调验收

| 场景 | 通过条件 |
|---|---|
| Q1 空过 | 与第 2.4 节一致，收支和期末余额可核对 |
| 政策边界 | 余额不足、同季第三项、互斥、超出任期均拒绝，状态保持原值 |
| 延迟和持久化 | Q2 通过 P03，Q3 存档再读取，Q4～Q7 各收一次维护费 |
| 事件分支 | E01 维修触发 E02，等待分支不触发。重复提交只生效一次 |
| 重放 | 同种子、同决策的连续运行与中途读档逐季一致 |
| 历史隔离 | 修改当前状态后，Q0 与历史快照保持原值 |
| 任期结束 | Q16 后共有 17 个快照，显示四项评分，禁止继续推进 |
| 故障恢复 | 损坏档案或非法配置指出具体错误，当前模拟仍可使用 |

## 6. UI 布局与交互

采用 Swing 的 BorderLayout、CardLayout 和自绘 JPanel 图表。默认窗口 1280 × 800，最小 1024 × 680。低饱和深蓝灰背景，浅色文字，青色表示可操作项，琥珀色提示待处理事项。指标变化同时显示符号和文字，失业率下降标为改善。

```text
┌─────────────────────────────────────────────────────────────────────┐
│ CIVITAS   岚湾共和国   第 1 年 · 第 2 季度   任期 2/16    保存   菜单 │
├──────────┬──────────────────────────────────────────────────────────┤
│ 国家总览 │ 财政储备 120.01    经济 55.15    失业 7.90%    支持 60.02 │
│ 政策管理 ├───────────────────────────────┬──────────────────────────┤
│ 社会事件 │ 经济趋势    指标选择 ▾          │ 当前事件  港口设备故障   │
│ 社会群体 │       折线图与季度刻度          │ 查看事件与方案           │
│ 历史统计 ├───────────────────────────────┼──────────────────────────┤
│ 存档管理 │ 六类群体支持度横向条形图        │ 本季政策 1/2             │
│          │ 劳动者、企业主、知识群体等      │ 岗位培训  剩余 3 季       │
├──────────┴───────────────────────────────┴──────────────────────────┤
│ 本季已付 6 亿    预计维护费 1 亿        查看收支          结束季度   │
└─────────────────────────────────────────────────────────────────────┘
```

主菜单提供新建、继续最近存档、存档管理和退出。新建时显示国家背景、种子和任期。首次进入总览时展示 Q0 基线，图表随结算增加数据点。

- **政策管理**按领域筛选，左侧列出可用政策，右侧展示成本、条件、群体反应和执行区间。点击实施后刷新余额与剩余名额。禁用项显示具体原因。
- **事件决策**展示背景、可选费用和直接变化。提交后显示结果并回到总览。存在待处理事件时，底栏按钮显示“处理事件”，点击进入事件页。
- **社会群体**展示权重、影响力、诉求和支持度走势。选中群体可查看本季政策、事件及诉求贡献。
- **历史统计**提供单指标折线图和季度详情。点击数据点展开当季收支、决策、群体与政策列表。财政图单列借款和还本。
- **存档管理**显示名称、季度、保存时间和种子。支持新档、覆盖、读取。覆盖已有档位前确认。
- **任期总结**给出四项评分、起止变化和关键季度。可回看历史、保存或返回主菜单。

按钮监听器统一调用 Simulation，成功后用返回的 GameView 刷新各页。切换页面保留筛选项。存取文件通过 SwingWorker 执行，完成后在事件分派线程更新界面。结算期间禁用推进按钮，避免重复提交。

## 7. 评审时需要确认的参数

1. 是否采用岚湾共和国、16 季度、每季两项新政策及一次事件的节奏。
2. 是否接受自动借款与超额储备还本、四维等权评价及第 2 节初始参数。
3. 是否采用 Swing、Maven、Jackson 和本地 JSON 存档。若课程明确要求 MySQL，可在 SaveService 边界替换存储实现。
4. 是否以 8 项政策和 12 个事件作为首轮联调规模，再按剩余时间扩充。
