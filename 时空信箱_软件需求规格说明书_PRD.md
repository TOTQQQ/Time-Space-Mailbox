# 《时空信箱（Time-Space Mailbox）》软件需求规格说明书（PRD v2.1.1）

> **课程名称**：《移动软件开发》课程设计  
> **文档版本**：v2.1.1（评审全闭环 · 接口冻结基准版）  
> **小组成员**：5 人小组（严雯琪、徐诗涵、张贝贝、吴思蓉、刘思琪），周期 12 天  
> **锁定技术栈**：Android（Java + XML + ViewBinding + Material 3 + Retrofit2 + OkHttp3 + Glide + Room + WorkManager + **高德地图与定位 SDK**） + 服务端（**Spring Boot 3.2.x + MyBatis-Plus + MySQL 8.0**）

---

## 01. 项目概述

### 1.1 项目背景与定位
**时空信箱**是一款融合“时间胶囊”与“个人成长档案”理念的个人记录类移动应用。用户可以写下寄往未来的信件（文字 + 单张配图），通过**固定时间**、**指定地点**、**时间+地点**或充满未知惊喜的**随机未来盲盒**将其封存。条件未达成前严格封印并禁止查看正文与附件；解锁后不仅可播放仪式感拆封动画，还能**给过去的自己回信**（支持附带今昔对比照）及**继续写给下一阶段的自己**，从而形成一条连续的个人成长时间轴。

### 1.2 产品边界声明
- **聚焦单人长期价值**：第一阶段仅支持“写给未来的自己”，不包含好友互寄、漂流瓶、社交广场或后台运营系统，确保 5 人小组在 12 天内做出高质量闭环。
- **隐私与防剧透边界**：应用的防剧透范围限定在**应用内部存储、客户端界面展示与服务端接口/文件访问控制**；用户手机本地相册中原图的所有权仍归用户本人。
- **位置判定边界**：服务端基于客户端上报的坐标与精度数据进行业务条件判断，课程设计版本不承诺绝对硬件级防 GPS 作弊。

---

## 02. 产品定位与用户使用场景

### 2.1 目标用户
- 希望记录阶段性目标、心情与心愿的高校学生与年轻群体。
- 期望在未来特定节点（如毕业、生日、重回某地）收获惊喜与自我对话体验的用户。

### 2.2 核心使用场景

| 场景编号 | 场景名称 | 用户典型行为与价值 |
| :--- | :--- | :--- |
| **SC-01** | 毕业/目标立 Flag（时间/时空胶囊） | 大一新生在图书馆写信约定“大三期末”或“大四毕业且回到图书馆时”开启，形成跨年约定。 |
| **SC-02** | 普通日子里的惊喜（随机未来盲盒） | 用户选择“未来半年内随机一天”，封存后完全不知哪天开启；某天收到通知拆封，收获来自过去的鼓励。 |
| **SC-03** | 跨时间自我对话（回信与延续） | 拆开 2026 年的信后，2030 年的自己回复当年愿望实现情况并拍下对比照，同时一键写给下一个 5 年后的自己。 |
| **SC-04** | 回溯成长轨迹（成长时光轴） | 在“成长时光轴”Tab 按年份回顾过往封存、开启与回信节点，形成个人成长档案。 |
| **SC-05** | 课程答辩现场演示（独立沙盒模式） | 使用专用演示账号在教室内安全模拟时间快进、地点抵达与盲盒到期，4 分钟内完整演示产品闭环。 |

---

## 03. 团队分工与职责边界

采用 **5 人均衡并行分工**，每人均有独立代码模块与可展示成果：

| 成员 | 姓名 | 角色定位 | 核心代码与交付职责 | 独立答辩亮点 |
| :--- | :--- | :--- | :--- | :--- |
| **成员 A** | **严雯琪** | Android 基础架构与写信主程 | 搭建 Android 工程与深色星空 Theme、Retrofit/OkHttp 封装、`HomeFragment`（胶囊舱列表/4态筛选/倒计时）、三步写信流程（Step 1~3）、草稿恢复、图片压缩上传 | 胶囊舱卡片交互、三步向导写信与草稿保护 |
| **成员 B** | **徐诗涵** | Android 详情、动效与档案主程 | `CapsuleDetailActivity`、拆封动画（Lottie/属性动画）、时光对话轴（回信 + 对比照）、一键写给下一阶段、`TimelineFragment`（成长时光轴） | 仪式感拆封动效、跨时间对话与成长轴 |
| **成员 C** | **张贝贝** | Android 地图、定位、离线与通知 | **高德地图与定位 SDK** 集成、`MapPickerActivity`、动态定位权限与精度过滤、Room 离线库（`serverUrl + userId` 隔离）、WorkManager 通知巡检与 ACK 去重 | 地图选点与测距算法、Room 隔离缓存与盲盒提醒 |
| **成员 D** | **吴思蓉** | Spring Boot 服务端与数据库 | MySQL 8.0 建库建表、Token 鉴权、胶囊/回信/时光轴 REST API、随机盲盒生成、鉴权文件流（`fileId` 校验防剧透）、演示模式服务端接口 | 防剧透权限校验、鉴权文件流与盲盒随机引擎 |
| **成员 E** | **刘思琪** | 客户端认证/沙盒开发与测试统筹 | `LoginActivity`（注册/登录/动态服务器 IP）、`ProfileFragment`（生日设置/缓存清理/演示模式前端控制面板）、Git 规范、接口联调与 AC 验收测试、PPT/报告 | 登录与沙盒演示面板、全链路验收报告 |

---

## 04. 系统总体架构

### 4.1 锁定技术选型总览

| 层级 | 锁定选型方案 | 说明 |
| :--- | :--- | :--- |
| **Android 语言与 UI** | Java + XML + ViewBinding + Material Components | 深色星空主题规范，5 人均可快速上手协作 |
| **客户端架构** | 简化 MVVM（Activity/Fragment + ViewModel + Repository） | 统一状态封装 `UiState<T>`，降低多成员代码耦合 |
| **网络与图片加载** | Retrofit2 + OkHttp3 + Gson + **Glide** | 统一 Token 拦截器（含 Glide `GlideUrl` 携带 Token 访问受保护文件流） |
| **本地缓存** | Room + SharedPreferences | 按 **`serverUrl + userId`** 双重维度隔离缓存；未解锁正文与盲盒时间严禁落库 |
| **定位与地图** | **高德地图 SDK + 高德定位 SDK** | 统一 **GCJ-02** 坐标系，仅在前台主动触发定位更新 |
| **通知与后台巡检** | WorkManager + NotificationCompat | 固定时间提醒 + 盲盒巡检与两阶段 ACK 确认去重 |
| **服务端** | **Spring Boot 3.2.x（Java 17）+ MyBatis-Plus + MySQL 8.0** | REST API + 受保护文件流接口 + 独立演示沙盒配置 |

### 4.2 系统架构图

```mermaid
flowchart LR
    subgraph Android["Android 客户端 (Java + XML)"]
        UI["深色星空 UI (胶囊舱 / 3步写信 / 详情回信 / 时光轴 / 我的)"]
        VM["ViewModel + LiveData"]
        Repo["CapsuleRepository"]
        Room["Room (按 serverUrl + userId 隔离缓存)"]
        Net["Retrofit2 + Glide (携带 Token)"]
        Loc["高德地图 SDK / 前台定位 (GCJ-02)"]
        Notify["WorkManager 巡检 + ACK 去重通知"]
        DemoUI["演示沙盒控制面板 (仅演示账号可见)"]
    end

    subgraph Server["Spring Boot 3.2.x 服务端"]
        Auth["Token 拦截器 + 演示账号权限校验"]
        FileSvc["鉴权文件服务 (fileId 校验权限后输出流)"]
        CoreSvc["胶囊 / 解锁校验 / 盲盒 / 回信 / 时光轴"]
        DemoSvc["演示沙盒服务 (时间偏移 / 模拟坐标 / 触发盲盒)"]
        DB[("MySQL 8.0 (MyBatis-Plus)")]
        Disk[("受保护私有文件目录")]
    end

    UI --> VM --> Repo
    Repo --> Room
    Repo --> Net
    UI --> Loc
    DemoUI -.-> Net
    VM --> Notify
    Net <-->|"JSON + Multipart + Token鉴权图片流"| Auth
    Auth --> FileSvc --> Disk
    Auth --> CoreSvc --> DB
    Auth --> DemoSvc --> DB
```

---

## 05. 功能需求与优先级（双级交付标准）

为确保团队在工期紧张时有明确取舍边界，定义两级交付标准：
- **基础交付版**：所有 **P0** 功能完成，P0 级验收用例全部通过（可完成核心答辩演示）。
- **完整答辩版**：**P0** 全部完成 + **P1** 全部完成，全量 AC 用例通过。

| 优先级 | 模块 | 功能清单 | 所属交付版 |
| :--- | :--- | :--- | :--- |
| **P0** | 账号与基础 | 用户名+密码注册/登录、Token 持久化、动态配置服务端 IP | 基础交付版 |
| **P0** | 胶囊舱首页 | 待开启提醒横幅、**4 态筛选（全部 / 封印中 / 待开启 / 已开启）**、深色星空卡片、浮动写信按钮 | 基础交付版 |
| **P0** | 三步写信封存 | Step1 记录此刻（文字+单图上传 `fileId`+心情+草稿恢复）→ Step2 约定重逢（固定时间/指定地点/时空双重/30天·半年·一年随机盲盒+高德选点）→ Step3 封存确认 | 基础交付版 |
| **P0** | 时空解锁引擎 | 服务端时间校验、定位精度/新鲜度/距离校验、严格防剧透（隐藏正文、`fileId` 与盲盒日期）、原子幂等拆封 | 基础交付版 |
| **P0** | 拆封与详情 | 基础拆封动画、受保护图片流展示（`GET /api/files/{fileId}`）、原信详情 | 基础交付版 |
| **P0** | 跨时间成长 | 给过去的自己回信（纯文字时光对话轴，支持幂等防重）、成长时光轴 Tab（事件时间线按年份倒序） | 基础交付版 |
| **P0** | 安全与销毁 | 封存后不可修改、二次确认销毁胶囊（含清理附件与解除子胶囊关联） | 基础交付版 |
| **P0** | 答辩演示沙盒 | **独立演示账号体系**、服务端时间快进、模拟坐标、盲盒一键到期、一键重置演示数据 | 基础交付版 |
| **P1** | 扩展惊喜与对比 | **生日盲盒**（未来 3 个生日随机）、**回信附带“现在对比照”**、**一键继续写给下一阶段**（`parentCapsuleId`） | 完整答辩版 |
| **P1** | 离线与通知 | **Room 按 `serverUrl+userId` 隔离离线阅读**、**WorkManager 巡检与 ACK 去重系统通知**（含前台补查） | 完整答辩版 |
| **P1** | 视觉进阶 | **多套信封/胶囊皮肤**（3 套）、精细星空粒子 / Lottie 拆封动画 | 完整答辩版 |
| **P2** | 远期演进 | 多图上传、语音胶囊、心情统计图表、记忆足迹地图、数据导出、多人共同胶囊 | 课后扩展 |

---

## 06. 全局业务规则

### 6.1 胶囊状态机（存储状态 vs 展示状态）

严格区分**数据库存储状态**、**前端动态展示状态**与**业务衍生属性**：

| 数据库存储状态 (`status`) | 动态判定条件 | 页面展示状态 | 首页归属筛选 | 是否允许查看正文/图片 | 是否允许销毁 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `0 (SEALED)` | 未满足全部解锁条件 | **封印中** | 封印中 | **否** | 是 |
| `0 (SEALED)` | 已满足当前全部解锁条件（`canOpen = true`） | **待开启** | 待开启 | **否**（需主动点击拆封） | 是 |
| `1 (UNLOCKED)` | 服务端已记录 `unlocked_at` | **已开启** | 已开启 | **是**（永久可读） | 是 |
| 物理删除 | — | **不展示** | 不展示 | 否 | — |

> **关键规则**：
> 1. **回信不改变胶囊状态**：通过 `replyCount` 表示回信数量，不设立 `REPLIED` 状态。
> 2. **“待开启”动态回退**：地点或双重条件胶囊若进入范围后未拆封即离开，下次刷新列表时 `canOpen` 变为 `false`，展示回退为“封印中”。
> 3. **永久可读**：一旦 `status = 1`，后续任何时间、地点打开均永久可读。

```mermaid
stateDiagram-v2
    [*] --> 封印中: 创建并封存 (status=0)
    封印中 --> 待开启: 实时判定条件全部满足 (canOpen=true)
    待开启 --> 封印中: 未拆封前离开目标半径 (仅地点/双重胶囊)
    待开启 --> 已开启: 用户主动点击拆封 -> 服务端原子校验通过 (status=1)
    已开启 --> 已开启: 追加回信 (replyCount+1) / 衍生下一阶段胶囊
    封印中 --> 已删除: 用户确认销毁
    待开启 --> 已删除: 用户确认销毁
    已开启 --> 已删除: 用户确认销毁
    已删除 --> [*]
```

### 6.2 四种解锁模式与定位采集规则矩阵

| 判断维度 | 1. 固定时间胶囊 | 2. 指定地点胶囊 | 3. 时空双重胶囊 | 4. 随机未来盲盒 |
| :--- | :--- | :--- | :--- | :--- |
| **必须设置时间** | 是 | 否 | 是 | 系统随机生成 |
| **必须设置地点** | 否 | 是 | 是 | 否 |
| **必须获取定位** | 否 | 是 | 是 | 否 |
| **时间达到要求** | 必须 | 不需要 | 必须 | 必须 |
| **进入目标半径要求** | 不需要 | 必须 | 必须 | 不需要 |
| **创建时已在目标范围内** | 无影响 | **需离开后再次进入**（`has_left_since_create=0`） | 时间满足后即可开启 | 无影响 |
| **倒计时展示** | 是 | 否 | 是 | **否（严格隐藏）** |
| **首次解锁后永久可读** | 是 | 是 | 是 | 是 |

#### 定位数据结构、有效性及缺失处理规则
1. **统一定位上报结构**：所有涉及位置的请求均携带：
   ```json
   {
     "currentLat": 30.123456,
     "currentLng": 120.123456,
     "accuracy": 18.5,
     "locationTime": 1797753600000,
     "coordinateType": "GCJ02"
   }
   ```
2. **服务端有效性校验**：`coordinateType` 必须为 `GCJ02`；`accuracy <= 50.0`（米）；`locationTime` 与服务端当前时间差 `<= 60` 秒（演示沙盒模拟坐标除外）。
3. **地点离开感知边界说明**：
   > 地点胶囊仅依据应用实际获取的有效定位记录判断是否离开（打开应用、下拉刷新或主动点击校验时上报）。若用户在应用关闭期间完成离开与返回，系统无法自动识别，需在目标范围外打开应用或刷新定位一次。
4. **定位缺失时的降级显示**：
   - 固定时间胶囊与随机盲盒：正常使用，不受影响；
   - 地点胶囊：卡片状态提示“需要定位”（点击引导开启定位或刷新）；
   - 双重胶囊：仍正常展示时间倒计时与时间达成状态，地点部分提示“待定位判断”。

### 6.3 随机盲盒定稿规则

| 场景 | 明确规则 |
| :--- | :--- |
| **未来 30 天内 (`RANDOM_30_DAYS`)** | 创建次日起 30 个自然日内均匀随机选一天（`[D+1, D+30]`） |
| **未来半年内 (`RANDOM_180_DAYS`)** | 创建次日起 180 个自然日内均匀随机选一天（`[D+1, D+180]`） |
| **未来一年内 (`RANDOM_365_DAYS`)** | 创建次日起 365 个自然日内均匀随机选一天（`[D+1, D+365]`） |
| **未来某个生日 (`RANDOM_BIRTHDAY`, P1)** | 读取个人资料生日，从**接下来的 3 个生日**中随机选 1 个；未设生日时引导前往“我的”设置，未设置前禁止提交 |
| **闰年生日处理** | 生日为 2 月 29 日时，非闰年统一按 **2 月 28 日**计算 |
| **封存后修改生日** | 不影响已封存并生成的胶囊解锁时间 |
| **随机开启时刻** | 统一在选中日期的 **08:00 ~ 22:00** 之间随机取整分时刻 |
| **时间基准与逾期** | 以**服务端北京时间（Asia/Shanghai）**为准；错过开启当天后，开启资格**永久保留** |

### 6.4 回信与成长链规则
- 仅 `status = 1`（已开启）的胶囊支持写回信；每次回信提交文字（P0），可选附带 **1 张“现在对比照”**（P1，同样走 `fileId` 鉴权存储）。
- 详情页“写给下一阶段的自己”（P1）自动携带 `parentCapsuleId`；该关联仅作脉络引用，不影响新胶囊自身解锁条件。
- **成长时光轴事件规则**：仅收录**已开启**胶囊产生的历史事件，按**事件发生年份倒序**、同一年份内按**事件时间倒序**排列（含 `封存记忆`、`开启来信`、`写下回信` 三类事件）。未开启胶囊不出现在成长时光轴中，彻底杜绝剧透。

### 6.5 销毁与数据清理规则
- **父子胶囊删除**：删除父胶囊时，**保留所有后续子胶囊**，服务端将子胶囊 `parent_capsule_id` 置为 `NULL`。
- **附件与缓存清理**：
  - 销毁胶囊时，服务端级联删除 `capsule_replies`、关联 `media_files` 记录及磁盘物理文件；客户端同步清理对应 Room 记录与 Glide 缓存。
  - 未绑定的 `TEMP` 临时上传文件由服务端定时任务每晚清理超过 24 小时的孤儿文件。
  - 封存成功后立即清除客户端写信草稿与临时压缩图片。

### 6.6 沙盒模式隔离规则

| 维度 | 正常模式 | 答辩演示模式 |
| :--- | :--- | :--- |
| **准入账号** | 所有普通注册账号 | **仅限服务端标记 `is_demo_account = 1` 的专用演示账号** |
| **普通账号调用 `/api/demo/**`** | 服务端直接返回 `4030 无权限` | 允许操作 |
| **服务端时间基准** | 真实系统时间 `NOW()` | `NOW() + demo_time_offset_seconds` |
| **定位来源** | 客户端真实定位（含精度校验） | `demo_sessions` 中设置的模拟坐标（若已设置） |
| **盲盒提前到期** | **严禁** | 允许调用 `/api/demo/trigger-blindbox` 将指定盲盒置为到期 |
| **影响真实用户数据** | 允许本人操作 | **禁止触碰非演示账号数据** |
| **UI 状态提示** | 无 | 顶部全局显示醒目橙色“演示模式运行中”角标 + 支持一键重置演示数据 |

---

## 07. 页面与详细交互设计

### 7.1 页面清单与 30 种页面状态原型矩阵

开发前先按以下 **10 个核心页面、30 种状态** 输出高保真可交互原型，确保 5 人视觉与交互完全对齐：

| 编号 | 页面/组件 | 优先级 | 需设计覆盖的页面状态 | 状态数 |
| :--- | :--- | :--- | :--- | :---: |
| PG-01 | 登录注册页 | P0 | 登录态、注册态、服务器 IP 设置弹窗 | 3 |
| PG-02 | 胶囊舱首页 | P0 | 正常列表态、首次空状态、顶部待开启提醒态、4 态筛选切换态 | 4 |
| PG-03 | 写信 Step 1（记录此刻） | P0 | 默认空白态（含草稿恢复弹窗）、已填写态、图片上传中/失败/完成态 | 3 |
| PG-04 | 写信 Step 2（约定重逢） | P0 | 固定时间态、指定地点态、时空双重态、随机盲盒态 | 4 |
| PG-05 | 地图选点页 | P0 | 高德地图拖动选点态、解锁半径圆圈切换态 | 2 |
| PG-06 | 写信 Step 3（封存确认） | P0 | 样式预览态、二次确认弹窗态、封存成功反馈态 | 3 |
| PG-07 | 解锁校验弹窗 | P0 | 时间未到态、地点未到/需先离开态、双重条件未满足态、盲盒封印态 | 4 |
| PG-08 | 拆封与详情页 | P0 | 拆封动画播映态、已开启原文态、时光对话轴回信态 | 3 |
| PG-09 | 成长时光轴 | P0 | 年份事件时间线正常态、无已开启记录空状态 | 2 |
| PG-10 | 我的与演示设置 | P0 | 普通账号视图态、专用演示账号沙盒控制面板态 | 2 |
| **合计** | | | | **30** |

### 7.2 页面跳转关系

```mermaid
flowchart TD
    Splash["启动页"] -->|"无有效Token"| PG01["PG-01 登录/注册页"]
    Splash -->|"Token有效"| Main["MainActivity (3个底部Tab)"]
    PG01 --> Main

    Main --> PG02["PG-02 Tab1: 胶囊舱"]
    Main --> PG09["PG-09 Tab2: 成长时光轴"]
    Main --> PG10["PG-10 Tab3: 我的与沙盒"]

    PG02 -->|"点击浮动 + 按钮"| PG03["PG-03 Step1 记录此刻"]
    PG03 --> PG04["PG-04 Step2 约定重逢"]
    PG04 -->|"选择地点"| PG05["PG-05 地图选点页"]
    PG05 -->|"返回坐标与地名"| PG04
    PG04 --> PG06["PG-06 Step3 封存记忆"]
    PG06 -->|"封存成功返回"| PG02

    PG02 -->|"点击封印中胶囊"| PG07["PG-07 未解锁校验弹窗"]
    PG02 -->|"点击待开启胶囊"| Check["服务端解锁校验"]
    Check -->|"不通过"| PG07
    Check -->|"通过"| PG08["PG-08 拆封动画 & 详情页"]
    PG02 -->|"点击已开启胶囊"| PG08
    PG09 -->|"点击时光轴节点"| PG08
    PG08 -->|"点击继续写给下一阶段"| PG03
```

### 7.3 页面核心字段规范

| 字段名称 | 所属页面 | 是否必填 | 输入规则与长度限制 | 默认值 | 校验提示 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 用户名 | PG-01 | 是 | 3~20 位字母/数字/下划线，不允许空格 | 空 | “请输入 3~20 位有效用户名” |
| 密码 | PG-01 | 是 | 6~20 位字符，不允许纯空格 | 空 | “密码长度需为 6~20 位” |
| 胶囊标题 | PG-03 | 是 | 1~30 个字符，禁止纯空格，超限截断并实时红字计数 | 空 | “请填写胶囊标题（1~30字）” |
| 胶囊正文 | PG-03 | 是 | 1~5000 个字符，禁止纯空格，实时字数统计 | 空 | “请写下想对未来说的话” |
| 胶囊配图 | PG-03 | 否 | 最多 1 张；压缩后 `<= 5MB`（目标 `<= 300KB`）；支持重传与移除 | 无 | 上传失败显示红色重试遮罩 |
| 心情标签 | PG-03 | 是 | 单选枚举：`期许` / `快乐` / `迷茫` / `坚定` / `秘密` | `期许` | — |
| 解锁类型 | PG-04 | 是 | 单选：`固定时间` / `指定地点` / `时间+地点` / `随机盲盒` | `固定时间` | — |
| 解锁时间 | PG-04 | 条件必填 | 类型 1 或 3 必填，必须晚于当前时间至少 5 分钟 | 明天此时 | **“请选择至少 5 分钟后的时间”** |
| 解锁地点 | PG-04/05 | 条件必填 | 类型 2 或 3 必填，需有效坐标与地名 | 未选择 | “请在地图上选定一个目标地点” |
| 解锁半径 | PG-04/05 | 条件必填 | 类型 2 或 3 必填，枚举 `100m` / `300m` / `500m` | `300m` | — |
| 盲盒范围 | PG-04 | 条件必填 | 类型 4 必填，4 种枚举单选 | `未来30天` | 选“生日”且未设生日时引导完善资料 |
| 信封样式 | PG-06 | 是 | 单选：`深空星辰`（P0）；`极光幻夜` / `暖金手账`（P1） | `深空星辰` | — |
| 回信正文 | PG-08 | 是 | 1~1000 个字符，禁止纯空格 | 空 | “请输入回信内容” |
| 回信对比照 | PG-08 | 否 (P1) | 最多 1 张，压缩后 `<= 5MB` | 无 | 支持移除与重试 |

### 7.4 关键按钮交互与草稿保护逻辑
- **草稿按账号+服务地址隔离保存**：写信草稿以 `serverUrl + userId` 为键保存在本地 `SharedPreferences`（不含已上传但未封存的无效文件 ID 时仅保留文本/条件）。当用户重新点击浮动 `+` 按钮进入 PG-03 且检测到本地存在未封存草稿时，弹窗提示：“检测到上次未封存的草稿，是否继续编辑？”【新建空白】/【恢复草稿】；一旦“确认封存”成功，立即清除该草稿与临时压缩图。
- **防重复提交**：点击“确认封存”、“拆封”、“发送回信”后按钮立即置灰并显示 Loading，配合 `clientRequestId` 与服务端原子更新保证幂等。
- **图片上传态**：PG-03 选图后异步上传换取 `fileId`，上传中禁用“下一步”；失败支持点击重试或移除。

### 7.5 核心弹窗及提示文案
1. **封存二次确认弹窗（PG-06）**：
   > **确认封存这段记忆？**  
   > 封存后，你将无法修改信件内容和开启条件。在指定条件满足之前，也无法查看信件内容。  
   > `【继续编辑】`　`【确认封存】`
2. **创建地点胶囊时已在目标范围内的提醒（PG-06 封存成功 Toast / 弹窗）**：
   > “封存成功！你当前正处于目标地点范围内，请后续在范围外打开一次本应用，再次回到此处即可激活开启资格。”
3. **普通胶囊未满足条件弹窗（PG-07）**：
   - 时间未到：`距离开启还有 X 天 XX 小时 XX 分`
   - 地点未到：`尚未到达指定地点（当前距离目标约 528 米，需进入 300 米范围内）`
   - 尚未离开过创建点：`你在目标地点附近封存了它，离开此区域一次后再次回到这里即可开启`
4. **盲盒未到开启日弹窗（PG-07）**：
   > **时光盲盒封印中**  
   > 时机未到，请静候缘分。开启的那一天，系统会悄悄通知你。
5. **销毁确认弹窗（PG-02 / PG-08）**：
   > **确认销毁这枚时空胶囊？**  
   > 销毁后，原信、附件图片及所有回信记录将被永久清除且无法恢复。  
   > `【取消】`　`【确认销毁】`

---

## 08. UI 设计规范

- **色彩体系**：
  - 背景主色：`#0B1021` → `#161B33` 纵向渐变
  - 卡片表面色：`#1E2542`（描边 `1dp #2E3861`，圆角 `16dp`）
  - 强调色：星耀金 `#F6C85F`（已开启/拆封主操作）、星云紫 `#7C6CF0`（主按钮/时间进度）、极光青 `#4FD1C5`（盲盒标识）、警示橙 `#F59E0B`（演示模式状态条）、危险红 `#EF4444`（销毁/报错）
  - 文字层级：主标题 `#F2F4F8`（16~20sp Bold）、正文 `#D5DCF0`（15sp，行距 1.5x）、次要说明 `#9AA4C7`（12~13sp）
- **交互细节**：
  - 首页右下角固定浮动写信 FAB（星云紫渐变 + 星芒图标）。
  - 存在待开启胶囊（`READY_TO_OPEN`）时，胶囊舱顶部展示可点击横幅：“✨ 你有 N 封信件已满足开启条件，点击查看”。

---

## 09. 数据模型

### 9.1 服务端 MySQL 8.0 建表 DDL（5 张核心表）

```sql
CREATE DATABASE IF NOT EXISTS time_mailbox DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE time_mailbox;

CREATE TABLE users (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(50) NOT NULL UNIQUE COMMENT '用户名',
    password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt加密密码',
    birthday DATE NULL COMMENT '用户生日（用于生日盲盒）',
    is_demo_account TINYINT NOT NULL DEFAULT 0 COMMENT '是否专用演示账号: 0否 1是',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE media_files (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '上传者ID',
    storage_path VARCHAR(255) NOT NULL COMMENT '服务器磁盘相对路径',
    mime_type VARCHAR(50) NOT NULL COMMENT '如 image/jpeg',
    file_size BIGINT NOT NULL COMMENT '字节数',
    bind_status TINYINT NOT NULL DEFAULT 0 COMMENT '0-临时未绑定(TEMP) 1-已绑定(BOUND)',
    capsule_id BIGINT NULL COMMENT '关联胶囊ID（用于鉴权与防剧透校验）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_user_temp (user_id, bind_status, created_at),
    INDEX idx_capsule (capsule_id),
    CONSTRAINT fk_file_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE capsules (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '所属用户ID',
    parent_capsule_id BIGINT NULL COMMENT '前驱胶囊ID（父删除时置NULL）',
    client_request_id VARCHAR(64) NOT NULL COMMENT '客户端幂等请求ID（必填）',
    title VARCHAR(100) NOT NULL COMMENT '胶囊标题',
    content TEXT NOT NULL COMMENT '信件正文（未解锁前接口严禁返回）',
    image_file_id BIGINT NULL COMMENT '关联media_files.id（未解锁前严禁返回）',
    mood_tag VARCHAR(20) NOT NULL DEFAULT '期许' COMMENT '心情标签',
    theme_style TINYINT NOT NULL DEFAULT 1 COMMENT '信封样式: 1星空 2极光 3手账',
    unlock_type TINYINT NOT NULL COMMENT '1-固定时间 2-指定地点 3-时间+地点 4-随机盲盒',
    random_range_type VARCHAR(30) NULL COMMENT 'RANDOM_30_DAYS/RANDOM_180_DAYS/RANDOM_365_DAYS/RANDOM_BIRTHDAY',
    unlock_time DATETIME NULL COMMENT '目标解锁时间（盲盒未解锁前接口严禁返回）',
    target_lat DOUBLE NULL COMMENT '目标纬度(GCJ-02)',
    target_lng DOUBLE NULL COMMENT '目标经度(GCJ-02)',
    location_name VARCHAR(120) NULL COMMENT '目标地点名称',
    unlock_radius INT NOT NULL DEFAULT 300 COMMENT '解锁半径: 100/300/500米',
    has_left_since_create TINYINT NOT NULL DEFAULT 1 COMMENT '创建时在范围内置0，离开一次置1',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0-封印中(SEALED) 1-已开启(UNLOCKED)',
    notified_ready TINYINT NOT NULL DEFAULT 0 COMMENT '通知ACK确认标记: 0未确认 1已确认',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '封存时间',
    unlocked_at DATETIME NULL COMMENT '实际首次开启时间',
    UNIQUE KEY uk_user_req (user_id, client_request_id),
    INDEX idx_user_status (user_id, status),
    INDEX idx_parent (parent_capsule_id),
    CONSTRAINT fk_capsule_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE capsule_replies (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    capsule_id BIGINT NOT NULL COMMENT '关联已开启胶囊ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    client_request_id VARCHAR(64) NOT NULL COMMENT '客户端幂等请求ID（必填）',
    reply_content TEXT NOT NULL COMMENT '回信内容',
    compare_image_file_id BIGINT NULL COMMENT '可选现在对比照media_files.id',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '回信时间',
    UNIQUE KEY uk_reply_user_req (user_id, client_request_id),
    INDEX idx_capsule_time (capsule_id, created_at),
    CONSTRAINT fk_reply_capsule FOREIGN KEY (capsule_id) REFERENCES capsules(id) ON DELETE CASCADE
);

CREATE TABLE demo_sessions (
    user_id BIGINT PRIMARY KEY COMMENT '演示账号ID',
    time_offset_seconds BIGINT NOT NULL DEFAULT 0 COMMENT '模拟时间偏移量(秒)',
    mock_lat DOUBLE NULL COMMENT '模拟当前纬度',
    mock_lng DOUBLE NULL COMMENT '模拟当前经度',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_demo_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);
```

### 9.2 客户端 Room 离线缓存表
1. **`CapsuleEntity`**：复合隔离键 **`serverUrl + userId`**（连同主键 `id` 保证切换服务器或账号时缓存彻底隔离）；包含摘要字段、`replyCount`、`hasLeftSinceCreate`、`status`、`syncedAt`。
   - **安全约束**：存入 Room 前，若 `status == 0`，强制将 `content` 与 `imageFileId` 置为 `null`；若 `unlockType == 4 && status == 0`，强制将 `unlockTime` 置为 `null`。
2. **`CapsuleReplyEntity`**：包含 `serverUrl`、`userId`、`capsuleId`，用于离线展示回信对话。

---

## 10. API 接口契约

### 10.1 统一规范、错误码与幂等性保障
- **请求头**：除登录/注册外，所有请求携带 `Authorization: Bearer <token>`。
- **统一响应体**：`{ "code": 200, "message": "操作成功", "data": { ... } }`
- **接口幂等性设计矩阵**：

| 业务操作 | 幂等实现机制 |
| :--- | :--- |
| 创建胶囊 | `capsules` 表 `(user_id, client_request_id)` 唯一约束，重复请求返回原胶囊摘要 |
| 拆封胶囊 | 原子条件更新 `WHERE id = ? AND user_id = ? AND status = 0`；若已为 `status = 1` 直接返回原详情，保持首次 `unlocked_at` 不变 |
| 发送回信 | `capsule_replies` 表 `(user_id, client_request_id)` 唯一约束，重复请求返回已创建回信 |
| 销毁胶囊 | 幂等删除，目标已不存在时返回成功 |
| 触发盲盒 | 已满足到期条件时直接返回当前结果 |

| 业务状态码 | 含义 | 前端标准处理 |
| :--- | :--- | :--- |
| `200` | 操作成功 | 正常渲染 `data` |
| `4001` | 参数校验失败（字数/定位精度超 50m/未设生日等） | 提示 `message` 原文 |
| `4002` | 仅地点条件未满足（未进入半径或未离开过创建点） | 弹窗展示 `currentDistance`、`unlockRadius`、`remainingDistance` |
| `4003` | 随机盲盒时机未到 | 弹窗提示“时机未到，请静候缘分”，`data` 必须为 `null` |
| `4004` | 仅时间条件未满足 | 弹窗展示 `remainingSeconds` 倒计时 |
| `4005` | 时空双重条件未全部满足 | 展示 `timeReached`、`locationReached` 及各自剩余差值 |
| `4010` | 未登录或 Token 失效 | 跳转登录页，同时按 `serverUrl+userId` 保存草稿 |
| `4030` | 越权访问（跨账号 / 普通账号调 `/api/demo/**` / 查看未解锁附件） | 提示无权限并拦截展示 |
| `4040` | 胶囊或文件不存在 | 提示资源已销毁并刷新列表 |
| `4090` | 重复提交或业务状态冲突 | 幂等处理或刷新最新状态 |

### 10.2 核心接口详情表

| 接口路径 | 方法 | 请求参数 / Body（含定位标准字段） | 响应 `data` 结构与核心逻辑 |
| :--- | :--- | :--- | :--- |
| `/api/auth/register` | `POST` | `username` (String, 3~20, 必填), `password` (String, 6~20, 必填) | `{ userId, username, token, isDemoAccount, birthday }` |
| `/api/auth/login` | `POST` | `username` (必填), `password` (必填) | `{ userId, username, token, isDemoAccount, birthday }` |
| `/api/user/birthday` | `PUT` | `birthday` (`yyyy-MM-dd`, 必填) | `{ birthday }` |
| `/api/files/upload` | `POST` | `MultipartFile file` (`<=5MB`, jpg/png/webp) | `{ fileId: 10086 }` |
| `/api/files/{fileId}` | `GET` | Path: `fileId`（Header 传 Token） | 直接返回图片二进制流（校验归属权 + 关联胶囊 `status==1`） |
| `/api/capsules` | `GET` | Query: `filter` (`ALL/SEALED/READY/UNLOCKED`), `currentLat?`, `currentLng?`, `accuracy?`, `locationTime?`, `coordinateType?`, `page`(1), `size`(20) | `{ total, page, size, records: [CapsuleSummary] }`（各自独立计算 `canOpen`） |
| `/api/capsules` | `POST` | `clientRequestId`(必填), `parentCapsuleId?`, `title`, `content`, `imageFileId?`, `moodTag`, `themeStyle`, `unlockType`(1~4), `unlockTime?`, `targetLat?`, `targetLng?`, `locationName?`, `unlockRadius?`, `randomRangeType?`, `currentLat?`, `currentLng?`, `accuracy?`, `locationTime?`, `coordinateType?` | `CapsuleSummary`（未解锁隐去 `content`/`imageFileId`；盲盒隐去 `unlockTime`） |
| `/api/capsules/{id}` | `GET` | Path: `id`；Query: 定位字段(可选) | `CapsuleDetail`（`status=0` 时 `content=null, imageFileId=null`；`status=1` 返回全文、`imageFileId` 与 `replies`） |
| `/api/capsules/{id}/unlock` | `POST` | `{ currentLat?, currentLng?, accuracy?, locationTime?, coordinateType? }` | 原子更新并校验通过返回 `CapsuleDetail`；失败返回 `4002/4003/4004/4005` |
| `/api/capsules/{id}/location-ping` | `POST` | `{ currentLat, currentLng, accuracy, locationTime, coordinateType }` | 更新地点胶囊 `hasLeftSinceCreate`，返回 `{ hasLeftSinceCreate, canOpen }` |
| `/api/capsules/{id}/replies` | `POST` | `{ clientRequestId(必填), replyContent, compareImageFileId? }` | 返回新建 `ReplyItem`（仅 `status==1` 允许，幂等防重） |
| `/api/capsules/timeline` | `GET` | Query: `page`(1), `size`(20) | 按年份倒序分组的已开启事件列表 `[{ year, events: [...] }]` |
| `/api/capsules/check-ready` | `GET` | Query: 定位字段(可选) | 返回 `notified_ready == 0` 且当前满足开启条件的 `[{ capsuleId, title, unlockType }]`（**查询时不直接修改 `notified_ready`**） |
| `/api/capsules/{id}/notification-ack` | `POST` | 空 | 客户端系统通知成功发出后调用，服务端将 `notified_ready` 置为 `1` |
| `/api/capsules/{id}` | `DELETE` | Path: `id` | `null`（幂等删除胶囊、回信、文件并解绑子胶囊） |
| `/api/demo/advance-time` | `POST` | `{ addSeconds }` 或 `{ targetTime }` | `{ currentDemoTime }`（仅 `is_demo_account=1` 可用） |
| `/api/demo/set-location` | `POST` | `{ mockLat, mockLng }` | `{ mockLat, mockLng }` |
| `/api/demo/trigger-blindbox` | `POST` | `{ capsuleId }` | `{ capsuleId, statusReady: true }` |
| `/api/demo/reset` | `POST` | 空 | 重置演示偏移、模拟坐标并恢复预置测试胶囊初始态 |

### 10.3 典型响应 JSON 示例

**1）`GET /api/capsules`（列表摘要 — 含普通与盲盒未解锁）**：
```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "total": 2,
    "page": 1,
    "size": 20,
    "records": [
      {
        "id": 1001,
        "title": "写给毕业时的自己",
        "moodTag": "期许",
        "themeStyle": 1,
        "unlockType": 3,
        "unlockTime": "2027-06-20 10:00:00",
        "locationName": "学校图书馆正门",
        "unlockRadius": 300,
        "currentDistance": 528,
        "status": 0,
        "canOpen": false,
        "notifiedReady": 0,
        "replyCount": 0,
        "content": null,
        "imageFileId": null,
        "createdAt": "2026-12-20 20:30:00"
      },
      {
        "id": 1002,
        "title": "普通日子的小惊喜",
        "moodTag": "秘密",
        "themeStyle": 2,
        "unlockType": 4,
        "randomRangeType": "RANDOM_180_DAYS",
        "unlockTime": null,
        "status": 0,
        "canOpen": false,
        "notifiedReady": 0,
        "replyCount": 0,
        "content": null,
        "imageFileId": null,
        "createdAt": "2026-12-20 20:35:00"
      }
    ]
  }
}
```

**2）`POST /api/capsules/1001/unlock`（1001 为时空双重胶囊 — 时间已到但地点未到达，返回 `4005`）**：
```json
{
  "code": 4005,
  "message": "时空双重条件尚未全部满足",
  "data": {
    "timeReached": true,
    "remainingSeconds": 0,
    "locationReached": false,
    "currentDistance": 528,
    "unlockRadius": 300,
    "remainingDistance": 228
  }
}
```

**3）`POST /api/capsules/1002/unlock`（随机盲盒未到开启日，返回 `4003`）**：
```json
{
  "code": 4003,
  "message": "时机未到，请静候缘分",
  "data": null
}
```

---

## 11. 异常场景与边界条件

| 异常编号 | 异常场景 | 端上及服务端处理策略 |
| :--- | :--- | :--- |
| EX-01 | 首次进入没有胶囊 | 胶囊舱与时光轴展示深空插画空状态，引导创建第一封信 |
| EX-02 | 登录失败 | 明确提示“用户名或密码错误”，保留已输入用户名 |
| EX-03 | 操作途中 Token 失效 (`4010`) | 弹出提示并跳转登录页，写信/回信页面自动保存当前输入草稿 |
| EX-04 | 写信或回信时断网 | 拦截请求并提示“网络未连接，内容已暂存草稿”，支持恢复网络后重试 |
| EX-05 | 图片压缩或上传失败 | 缩略图展示失败遮罩，支持单独点击重试或移除图片后继续提交纯文字 |
| EX-06 | 地图加载失败或无网络底图 | 地图页提供“重新加载”按钮，提示检查网络或高德 Key 配置 |
| EX-07 | 用户拒绝定位权限或定位缺失 | 固定时间/随机盲盒正常使用；地点胶囊显示“需要定位”，双重胶囊照常显示时间倒计时，地点提示“待定位判断” |
| EX-08 | GPS 精度不足 (`accuracy > 50m`) 或结果过期 (`>60s`) | 提示“当前 GPS 信号较弱，请移步空旷处重试”，服务端/端上均不判定地点达标 |
| EX-09 | 解锁请求超时 | 保持当前校验弹窗，不跳转详情页，允许用户点击重新发起校验 |
| EX-10 | 重复点击封存、拆封或回信 | 按钮防连点禁用 + 服务端 `clientRequestId` / 原子更新幂等保障 |
| EX-11 | 拆封动画播到一半退出 App | 服务端已落库 `status = 1`，下次进入直接以“已开启”状态正常查看详情 |
| EX-12 | 通知权限被拒绝（Android 13+） | 不强迫弹窗，改在胶囊舱首页顶部展示“待开启提醒横幅”，回到前台自动补查 |
| EX-13 | 离线状态下尝试首次拆封未解锁胶囊 | 提示“首次开启需要联网验证时空条件”，禁止离线拆封 |
| EX-14 | 销毁失败（网络异常） | 保持原列表与本地数据不动，提示“销毁失败，请稍后重试” |
| EX-15 | 切换账号或修改服务器 IP | Room 与草稿、Glide 缓存均按 `serverUrl + userId` 隔离，切换后绝不串号显示 |

---

## 12. 非功能性需求

### 12.1 性能要求（测试基准环境说明）
- **基准环境**：中端 Android 真机（骁龙 7 系或同级，6GB+ RAM）、局域网 5GHz Wi-Fi（延迟 `< 10ms`）、单账号数据量 `<= 200` 枚胶囊。
- **响应指标**：胶囊列表首屏渲染（含本地缓存预渲染）`< 500ms`；常规 API 请求 `< 1s`；子线程单图压缩（最长边 `<= 1080px`，JPEG 70%）耗时 `< 1.5s`，严禁主线程阻塞或 OOM。

### 12.2 Android 兼容性与网络安全
- `minSdk = 26`（Android 8.0），`targetSdk = 34`（Android 14），兼容刘海屏/全面屏及主流 1080p/2K 真机。
- 适配 Android 13+ `POST_NOTIFICATIONS` 通知权限及 `PickVisualMedia` 系统相册选择器。
- **网络明文传输规范**：仅在 `debug` 构建变体配置允许局域网明文 HTTP（通过 `src/debug/` 配置 `usesCleartextTraffic="true"`），`release` 正式发布版本强制使用 HTTPS。

### 12.3 隐私与数据安全
- 密码采用 BCrypt 加盐哈希存储，绝不明文落库。
- 鉴权文件接口 `GET /api/files/{fileId}` 严格校验 `Token -> userId 归属 -> capsule.status == 1`。

### 12.4 网络异常与离线策略
- **写操作（封存/解锁/回信/销毁）**强依赖服务端校验；
- **读操作（浏览已开启信件/成长时光轴/回信记录）**断网时降级读取当前 `serverUrl + userId` 对应的 Room 与 Glide 磁盘缓存。

---

## 13. 功能验收标准（测试与自检基准）

| 验收编号 | 优先级 | 验收场景 | 操作步骤 | 预期结果 |
| :--- | :---: | :--- | :--- | :--- |
| **AC-001** | P0 | 创建时间胶囊 | 三步写信填合法内容、传 1 张图，设 1 天后解锁并确认 | 创建成功，首页“封印中”新增该胶囊，本地草稿被清除 |
| **AC-002** | P0 | 时间未到防剧透 | 点击未到期胶囊，检查抓包返回与 Room | 弹窗提示剩余时间；接口与 Room 中 `content` 与 `imageFileId` 为 `null` |
| **AC-003** | P0 | 时间到达解锁 | 演示模式快进时间至到期后点击拆封 | 播放拆封动画，展示正文与鉴权图片，记录首次 `unlockedAt` |
| **AC-004** | P0 | 地点半径边界（含） | 距目标 300 米，半径 300 米，其余条件满足 | 校验通过，允许开启 |
| **AC-005** | P0 | 地点半径边界（超） | 距目标 301 米，半径 300 米 | 返回 `4002`，提示超出范围，禁止开启 |
| **AC-006** | P0 | 创建时即在范围内 | 在图书馆现场创建图书馆地点胶囊 | 创建后显示封印中；范围外打开刷新一次后回到图书馆方能开启 |
| **AC-007** | P0 | 时空双重未全部满足 | 分别测“时间到地点未到”与“地点到时间未到” | 返回 `4005`，明确指出未达成项，禁止开启 |
| **AC-008** | P0 | 时空双重条件满足 | 时间到达且有效定位进入半径内点击拆封 | 允许开启，后续离开该地点仍永久可读 |
| **AC-09** | P0 | 盲盒严格防剧透 | 创建半年内随机盲盒，检查创建返回、列表、详情及 Room | 未开启前均不出现真实 `unlockTime`、正文与图片 |
| **AC-010** | P1 | 生日盲盒规则 | 未设生日选生日盲盒；设 2月29日 生日创建 | 未设时拦截引导；非闰年按 2月28日 生成解锁日 |
| **AC-011** | P0 | 重复拆封与回信幂等 | 连续两次拆封；弱网重发同一 `clientRequestId` 回信 | 拆封保持首次 `unlockedAt`；回信仅落库 1 条不重复 |
| **AC-012** | P0/P1 | 回信与今昔对比照 | 对已开启胶囊连续写 2 条文字回信（P0），附对比照（P1） | 时光对话轴按顺序展示 2 条回信，对比照正常鉴权加载 |
| **AC-013** | P0 | 成长时光轴防剧透 | 同时存在未开启与已开启胶囊时进入时光轴 Tab | 仅展示已开启胶囊的封存/开启/回信事件，按年份倒序排列 |
| **AC-014** | P0 | 跨账号越权访问 | 账号 B 请求账号 A 胶囊详情或 `GET /api/files/{fileId}` | 服务端返回 `4030` 拒绝访问 |
| **AC-015** | P0 | 文件未解锁越权 | 账号 A 直接请求自己尚未解锁胶囊的 `GET /api/files/{fileId}` | 服务端返回 `4030` 拒绝输出图片流 |
| **AC-016** | P0/P1 | 父子胶囊销毁 | 基于胶囊 A 写子胶囊 B（P1）后，销毁胶囊 A（P0） | A 及其回信/文件清除；B 保留且 `parent_capsule_id` 置空 |
| **AC-017** | P1 | 离线阅读与双重隔离 | 断网看已开启详情；切换账号或切换服务器 IP | 原账号正常离线阅读；切换账号或 IP 后不显示原数据 |
| **AC-018** | P0 | 演示模式权限隔离 | 使用普通注册账号请求 `/api/demo/advance-time` | 服务端返回 `4030` 拒绝执行 |
| **AC-019** | P1 | 通知两阶段 ACK 去重 | 巡检到到期盲盒：先断网模拟未 ACK，恢复后完成 ACK 再巡检 3 次 | 未 ACK 时下次仍提醒；ACK 后不再重复提醒 |
| **AC-020** | P0 | 离开范围内状态回退 | 地点胶囊进入范围展示“待开启”后未拆封离开范围 | 刷新胶囊舱后状态动态回到“封印中” |

---

## 14. 12 天增量集成排期（Day 1 ~ Day 12）

前置核心集成原则：**提前联调，Day 3 必须成功打通端到端真实读写链路**。

| 时间 | 阶段 | 每日必须达成的集成目标（含主要责任人） |
| :--- | :--- | :--- |
| **Day 1** | 需求与契约冻结 | 评审通过 PRD v2.1.1；锁定 Spring Boot 3.2.x + MyBatis-Plus + 高德 SDK；吴思蓉冻结 API 与 MySQL DDL；刘思琪配置 Git 分支规范；张贝贝申请高德 Key |
| **Day 2** | 工程基建 | 严雯琪完成 Android 工程骨架与深色星空 Theme；吴思蓉启动 Spring Boot 并完成认证接口；刘思琪完成登录页并**成功调用后端登录接口** |
| **Day 3** | 核心链路贯通 | **里程碑：严雯琪与吴思蓉联调，Android 成功创建第一封纯文字胶囊并从 MySQL 重新拉取展示在首页列表** |
| **Day 4** | 时间解锁闭环 | 严雯琪完成三步写信（Step 1~3）与草稿保存；徐诗涵完成拆封动画与详情页；吴思蓉完成固定时间解锁校验 |
| **Day 5** | 地图与鉴权图片 | 严雯琪与吴思蓉打通 `POST /api/files/upload` 与 `GET /api/files/{fileId}` 鉴权图片流；张贝贝完成高德地图选点与定位精度上报 |
| **Day 6** | 四种解锁与沙盒 | 张贝贝与吴思蓉完成地点胶囊（含离开回退）、时空双重与随机盲盒联调；刘思琪与吴思蓉完成专用演示账号沙盒接口与面板联调 |
| **Day 7** | 成长闭环（P0完成） | 徐诗涵与吴思蓉完成“给过去的自己回信”时光对话轴、成长时光轴 Tab 及胶囊销毁功能 |
| **Day 8** | P0 全量验收 | 刘思琪牵头全组执行全部 P0 级 AC 用例自测与交叉验收，达成**“基础交付版”可交差基准** |
| **Day 9** | P1 扩展开发 | 吴思蓉/严雯琪/徐诗涵完成生日盲盒、回信今昔对比照、写给下一阶段；张贝贝完成 Room（`serverUrl+userId`）离线缓存与 WorkManager + ACK 通知 |
| **Day 10** | 全量测试与修复 | 刘思琪牵头执行 `AC-001 ~ AC-020` 全量验收测试（权限、幂等、定位异常、缓存隔离），推动全员清零问题 |
| **Day 11** | 优化与数据预置 | 严雯琪/徐诗涵优化 UI 细节与多皮肤动效；吴思蓉与刘思琪为专用演示账号预置跨年份测试胶囊 |
| **Day 12** | 版本冻结与演练 | 严雯琪/刘思琪打出正式演示 APK（`release` + `debug` 联调包）；刘思琪定稿课程报告与 PPT；5 人完成 4 分钟答辩演练 |

---

## 15. 课程答辩演示脚本（4 分钟团队协作版）

> **前提准备**：答辩前直接登录**专用演示账号**（顶部显示橙色“演示模式运行中”角标），后台已预置 1 封“2026 年的已开启历史胶囊”以保证成长脉络完整；准备**完整答辩版（P0+P1）**与**基础兜底版（仅 P0）**两套应急预案。

1. **立意与团队分工介绍（30s · 主讲：刘思琪）**：展示深色星空主界面与登录/个人中心页，简述 5 人分工及“个人成长闭环 + 严防剧透 + 时空双触发 + 随机盲盒”核心设计。
2. **现场创建双特色胶囊（55s · 演示：严雯琪）**：
   - 使用三步向导现场创建一封**时空双重胶囊**（设置 10 分钟后 + 学校图书馆目标点 + 拍照压缩上传），演示封存二次确认弹窗。
   - 再创建一封**随机未来盲盒**（未来半年内随机一天），展示胶囊舱卡片呈现“时光盲盒 · 未知某天开启 ❓”。
3. **分步验证双重校验与沙盒解锁（80s · 演示：张贝贝 & 刘思琪）**：
   - **第一步验证拦截**：直接点击刚创建的双重胶囊，展示“时间与地点均未满足”拦截提示（`4005`）。
   - **第二步时间快进**：打开沙盒面板执行**时间快进 +10 分钟** → 再次点击拆封 → 展示**“时间已满足，但距离目标地点还有 XX 米，仍不可拆封”**（充分证明双重校验生效）。
   - **第三步模拟抵达与盲盒到期**：沙盒模拟坐标进入图书馆半径 → 点击拆封成功，播放**拆封动画**并加载受 `fileId` 鉴权保护的附件图片；接着在沙盒触发随机盲盒到期 → 收到系统通知（完成 ACK 去重）→ 惊喜开启盲盒。
4. **跨时间回信与成长时光轴（50s · 演示：徐诗涵）**：
   - 打开预置的“2026 年胶囊”，现场追加一条对过去自己的回信（完整版附带“现在对比照”），展示“写给下一阶段的自己”入口。
   - 切至**成长时光轴 Tab**，展示按年份倒序串联的封存/开启/回信成长档案；随后关闭手机 Wi-Fi 验证 **Room 离线阅读**与切换账号缓存隔离（张贝贝补充说明）。
5. **工程与安全收尾（25s · 总结：吴思蓉）**：简述 Spring Boot 服务端 `fileId` 鉴权防剧透、存储状态与动态 `canOpen` 分离、`clientRequestId` 幂等保障以及 20 条 AC 测试验收结果。
