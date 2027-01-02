package com.classagent.app.domain.model

import androidx.compose.runtime.Immutable

enum class KnowledgeMastery(val label: String) {
    MASTERED("已掌握"),
    LEARNING("学习中"),
    REVIEW("待复习"),
    WEAK("薄弱");

    fun next(): KnowledgeMastery = when (this) {
        LEARNING -> MASTERED
        MASTERED -> REVIEW
        REVIEW -> WEAK
        WEAK -> LEARNING
    }
}

@Immutable
data class CourseTodoItem(
    val id: String,
    val title: String,
    val dueLabel: String,
    val done: Boolean = false,
    val sourceHint: String = "手动添加",
    val createdAt: Long = System.currentTimeMillis(),
)

@Immutable
data class CourseKnowledgePoint(
    val id: String,
    val title: String,
    val summary: String,
    val mastery: KnowledgeMastery = KnowledgeMastery.LEARNING,
    val importance: Int = 2, // 1=了解, 2=重点, 3=高频考点
)

@Immutable
data class CourseChapterItem(
    val id: String,
    val title: String,
    val completed: Boolean = false,
    val keyPointsCount: Int = 3,
)

@Immutable
data class CourseMindMapNode(
    val id: String,
    val title: String,
    val mastery: KnowledgeMastery = KnowledgeMastery.LEARNING,
    val children: List<CourseMindMapNode> = emptyList(),
)

@Immutable
data class CourseNoteItem(
    val id: String,
    val title: String,
    val content: String,
    val dateLabel: String,
)

@Immutable
data class CourseTimeSlot(
    val day: Int, // 1=周一 .. 7=周日
    val startSlot: Int, // 1..10
    val endSlot: Int,
    val room: String = "",
)

@Immutable
data class CourseHub(
    val id: String,
    val name: String,
    val teacher: String,
    val room: String,
    val scheduleDay: Int, // 1=周一 .. 7=周日
    val startSlot: Int, // 1..10 (节次)
    val endSlot: Int,
    val timeRange: String, // e.g. "14:00-15:40"
    val credit: String,
    val semester: String = "2026学年第一学期",
    val examCountdown: String = "",
    val colorIndex: Int = 0,
    val weekRange: String = "第 1-16 周",
    val autoStudyMode: Boolean = false,
    val extraSlots: List<CourseTimeSlot> = emptyList(),
    val todos: List<CourseTodoItem> = emptyList(),
    val knowledgePoints: List<CourseKnowledgePoint> = emptyList(),
    val chapters: List<CourseChapterItem> = emptyList(),
    val mindMap: CourseMindMapNode,
    val notes: List<CourseNoteItem> = emptyList(),
    val scheduleEnabled: Boolean = true,
) {
    val progressPercent: Int
        get() {
            if (chapters.isEmpty()) return 0
            return ((chapters.count { it.completed } * 100f) / chapters.size).toInt().coerceIn(0, 100)
        }

    val currentChapterTitle: String
        get() = chapters.firstOrNull { !it.completed }?.title
            ?: chapters.lastOrNull()?.title
            ?: "尚未开始"

    val pendingTodoCount: Int
        get() = todos.count { !it.done }

    val weakPointCount: Int
        get() = knowledgePoints.count { it.mastery == KnowledgeMastery.WEAK || it.mastery == KnowledgeMastery.REVIEW }

    val masteredPointCount: Int
        get() = knowledgePoints.count { it.mastery == KnowledgeMastery.MASTERED }
}

object CourseSampleData {
    fun initialCourses(): List<CourseHub> =
        if (AgentSoulEngine.DEMO_MODE_ENABLED) demoCourses() else emptyList()

    fun demoCourses(): List<CourseHub> = listOf(
        CourseHub(
            id = "course-ds",
            name = "数据结构",
            teacher = "李教授",
            room = "教二 304",
            scheduleDay = 1,
            startSlot = 5,
            endSlot = 6,
            timeRange = "14:30-16:05",
            credit = "4.0 学分",
            examCountdown = "距期末 24 天",
            colorIndex = 0,
            weekRange = "第 1-16 周",
            extraSlots = listOf(CourseTimeSlot(day = 4, startSlot = 1, endSlot = 2, room = "教二 304")),
            todos = listOf(
                CourseTodoItem("ds-t1", "完成实验报告二（附时间复杂度分析）", "明天 23:59", false, "源自录音 [42:18]"),
                CourseTodoItem("ds-t2", "手写红黑树左旋/右旋插入 3 例", "本周五", false, "随堂重点"),
                CourseTodoItem("ds-t3", "整理二叉树遍历非递归模板", "已完成", true, "手动添加"),
            ),
            knowledgePoints = listOf(
                CourseKnowledgePoint("ds-k1", "红黑树 5 条性质", "根黑、叶黑、红子必黑、黑高一致。", KnowledgeMastery.LEARNING, 3),
                CourseKnowledgePoint("ds-k2", "插入失衡与双旋调整", "区分叔节点红/黑两种情况，LL/RR/LR/RL。", KnowledgeMastery.WEAK, 3),
                CourseKnowledgePoint("ds-k3", "AVL 树平衡因子", "左右子树高度差绝对值 ≤ 1。", KnowledgeMastery.MASTERED, 2),
                CourseKnowledgePoint("ds-k4", "Dijkstra 单源最短路径", "贪心松弛，要求边权非负，堆优化 O(E log V)。", KnowledgeMastery.REVIEW, 3),
                CourseKnowledgePoint("ds-k5", "哈希表链地址法", "装填因子与平均查找长度分析。", KnowledgeMastery.MASTERED, 2),
            ),
            chapters = listOf(
                CourseChapterItem("ds-c1", "第 1 章 绪论与复杂度分析", true, 4),
                CourseChapterItem("ds-c2", "第 2 章 线性表、栈与队列", true, 5),
                CourseChapterItem("ds-c3", "第 3 章 二叉树与遍历", true, 6),
                CourseChapterItem("ds-c4", "第 4 章 平衡树与红黑树", false, 5),
                CourseChapterItem("ds-c5", "第 5 章 图论与最短路径", false, 6),
                CourseChapterItem("ds-c6", "第 6 章 查找与排序", false, 5),
            ),
            mindMap = CourseMindMapNode(
                id = "ds-m0",
                title = "数据结构核心体系",
                mastery = KnowledgeMastery.LEARNING,
                children = listOf(
                    CourseMindMapNode(
                        id = "ds-m1",
                        title = "树与平衡结构",
                        mastery = KnowledgeMastery.LEARNING,
                        children = listOf(
                            CourseMindMapNode("ds-m1a", "BST 二叉搜索树", KnowledgeMastery.MASTERED),
                            CourseMindMapNode("ds-m1b", "AVL 严格平衡树", KnowledgeMastery.MASTERED),
                            CourseMindMapNode("ds-m1c", "红黑树插入与旋转", KnowledgeMastery.WEAK),
                        ),
                    ),
                    CourseMindMapNode(
                        id = "ds-m2",
                        title = "图算法",
                        mastery = KnowledgeMastery.REVIEW,
                        children = listOf(
                            CourseMindMapNode("ds-m2a", "BFS / DFS 遍历", KnowledgeMastery.MASTERED),
                            CourseMindMapNode("ds-m2b", "Dijkstra 最短路径", KnowledgeMastery.REVIEW),
                            CourseMindMapNode("ds-m2c", "拓扑排序", KnowledgeMastery.LEARNING),
                        ),
                    ),
                    CourseMindMapNode(
                        id = "ds-m3",
                        title = "查找与散列",
                        mastery = KnowledgeMastery.MASTERED,
                        children = listOf(
                            CourseMindMapNode("ds-m3a", "二分查找边界", KnowledgeMastery.MASTERED),
                            CourseMindMapNode("ds-m3b", "哈希冲突处理", KnowledgeMastery.MASTERED),
                        ),
                    ),
                ),
            ),
            notes = listOf(
                CourseNoteItem("ds-n1", "红黑树变色口诀", "新插节点默认为红；叔红变色上溢，叔黑旋转再变色。", "12月25日"),
            ),
        ),
        CourseHub(
            id = "course-math",
            name = "高等数学 A",
            teacher = "王副教授",
            room = "理教 108",
            scheduleDay = 2,
            startSlot = 1,
            endSlot = 2,
            timeRange = "08:20-09:55",
            credit = "5.0 学分",
            examCountdown = "距期末 21 天",
            colorIndex = 1,
            weekRange = "第 1-18 周",
            extraSlots = listOf(CourseTimeSlot(day = 4, startSlot = 3, endSlot = 4, room = "理教 108")),
            todos = listOf(
                CourseTodoItem("m-t1", "重做拉格朗日中值定理证明 2 题", "今晚 21:00", false, "复习提醒"),
                CourseTodoItem("m-t2", "完成课后习题 3.2 单数题", "本周六", false, "课堂布置"),
            ),
            knowledgePoints = listOf(
                CourseKnowledgePoint("m-k1", "拉格朗日中值定理", "闭连续开可导，f'(ξ) = [f(b)-f(a)]/(b-a)。", KnowledgeMastery.WEAK, 3),
                CourseKnowledgePoint("m-k2", "柯西中值定理", "双函数变化率之比，洛必达法则证明核心。", KnowledgeMastery.REVIEW, 3),
                CourseKnowledgePoint("m-k3", "洛必达法则", "0/0 或 ∞/∞ 未定式，注意使用前提。", KnowledgeMastery.LEARNING, 3),
                CourseKnowledgePoint("m-k4", "罗尔定理辅助函数构造", "常见凑导数与积分因子法。", KnowledgeMastery.MASTERED, 2),
            ),
            chapters = listOf(
                CourseChapterItem("m-c1", "第 1 章 函数与极限", true, 5),
                CourseChapterItem("m-c2", "第 2 章 导数与微分", true, 6),
                CourseChapterItem("m-c3", "第 3 章 微分中值定理与导数应用", false, 5),
                CourseChapterItem("m-c4", "第 4 章 不定积分", false, 4),
                CourseChapterItem("m-c5", "第 5 章 定积分及应用", false, 5),
            ),
            mindMap = CourseMindMapNode(
                id = "m-m0",
                title = "微分中值定理链",
                mastery = KnowledgeMastery.REVIEW,
                children = listOf(
                    CourseMindMapNode(
                        id = "m-m1",
                        title = "三大中值定理",
                        mastery = KnowledgeMastery.REVIEW,
                        children = listOf(
                            CourseMindMapNode("m-m1a", "罗尔定理（特例）", KnowledgeMastery.MASTERED),
                            CourseMindMapNode("m-m1b", "拉格朗日中值定理", KnowledgeMastery.WEAK),
                            CourseMindMapNode("m-m1c", "柯西中值定理（推广）", KnowledgeMastery.REVIEW),
                        ),
                    ),
                    CourseMindMapNode(
                        id = "m-m2",
                        title = "求极限与展开",
                        mastery = KnowledgeMastery.LEARNING,
                        children = listOf(
                            CourseMindMapNode("m-m2a", "洛必达法则", KnowledgeMastery.LEARNING),
                            CourseMindMapNode("m-m2b", "泰勒展开公式", KnowledgeMastery.LEARNING),
                        ),
                    ),
                ),
            ),
            notes = listOf(
                CourseNoteItem("m-n1", "辅助函数技巧", "看到 f'(x) + f(x)g'(x) 优先想到乘以 e^{g(x)}。", "12月24日"),
            ),
        ),
        CourseHub(
            id = "course-net",
            name = "计算机网络",
            teacher = "赵老师",
            room = "计科楼 201",
            scheduleDay = 3,
            startSlot = 3,
            endSlot = 4,
            timeRange = "10:15-11:50",
            credit = "3.0 学分",
            examCountdown = "距期末 28 天",
            colorIndex = 2,
            weekRange = "第 1-16 周",
            extraSlots = listOf(CourseTimeSlot(day = 5, startSlot = 1, endSlot = 2, room = "计科楼 201")),
            todos = listOf(
                CourseTodoItem("n-t1", "用 Wireshark 抓一次 TCP 三次握手", "下周一", false, "实验任务"),
            ),
            knowledgePoints = listOf(
                CourseKnowledgePoint("n-k1", "TCP 慢启动与拥塞避免", "cwnd < ssthresh 指数增长，超过后线性加 1。", KnowledgeMastery.LEARNING, 3),
                CourseKnowledgePoint("n-k2", "快重传与快恢复", "收到 3 个冗余 ACK 立即重传。", KnowledgeMastery.REVIEW, 2),
                CourseKnowledgePoint("n-k3", "HTTP/1.1 与 HTTP/2 区别", "多路复用、头部压缩与队头阻塞。", KnowledgeMastery.MASTERED, 2),
            ),
            chapters = listOf(
                CourseChapterItem("n-c1", "第 1 章 体系结构与分层", true, 4),
                CourseChapterItem("n-c2", "第 2 章 物理层与数据链路层", true, 4),
                CourseChapterItem("n-c3", "第 3 章 网络层与路由协议", true, 5),
                CourseChapterItem("n-c4", "第 4 章 传输层与 TCP 拥塞控制", false, 5),
                CourseChapterItem("n-c5", "第 5 章 应用层协议", false, 4),
            ),
            mindMap = CourseMindMapNode(
                id = "n-m0",
                title = "TCP/IP 协议栈",
                mastery = KnowledgeMastery.LEARNING,
                children = listOf(
                    CourseMindMapNode(
                        id = "n-m1",
                        title = "传输层 TCP",
                        mastery = KnowledgeMastery.LEARNING,
                        children = listOf(
                            CourseMindMapNode("n-m1a", "三次握手 / 四次挥手", KnowledgeMastery.MASTERED),
                            CourseMindMapNode("n-m1b", "拥塞控制四阶段", KnowledgeMastery.LEARNING),
                            CourseMindMapNode("n-m1c", "流量控制滑动窗口", KnowledgeMastery.REVIEW),
                        ),
                    ),
                    CourseMindMapNode(
                        id = "n-m2",
                        title = "网络层 IP",
                        mastery = KnowledgeMastery.MASTERED,
                        children = listOf(
                            CourseMindMapNode("n-m2a", "CIDR 与子网划分", KnowledgeMastery.MASTERED),
                            CourseMindMapNode("n-m2b", "OSPF / BGP 路由", KnowledgeMastery.LEARNING),
                        ),
                    ),
                ),
            ),
            notes = listOf(
                CourseNoteItem("n-n1", "拥塞窗口区分", "ssthresh 在超时发生时设为 cwnd/2，cwnd 归 1。", "12月22日"),
            ),
        ),
        CourseHub(
            id = "course-os",
            name = "操作系统",
            teacher = "陈教授",
            room = "教一 412",
            scheduleDay = 4,
            startSlot = 5,
            endSlot = 6,
            timeRange = "14:30-16:05",
            credit = "3.5 学分",
            examCountdown = "距期末 30 天",
            colorIndex = 3,
            weekRange = "第 2-17 周",
            extraSlots = listOf(CourseTimeSlot(day = 2, startSlot = 5, endSlot = 6, room = "教一 412")),
            todos = listOf(
                CourseTodoItem("os-t1", "预习银行家算法与死锁避免", "周四课前", false, "课前预习"),
            ),
            knowledgePoints = listOf(
                CourseKnowledgePoint("os-k1", "死锁产生的四个必要条件", "互斥、占有并等待、非抢占、循环等待。", KnowledgeMastery.LEARNING, 3),
                CourseKnowledgePoint("os-k2", "进程与线程切换开销", "线程共享地址空间，无需切换页表。", KnowledgeMastery.MASTERED, 3),
            ),
            chapters = listOf(
                CourseChapterItem("os-c1", "第 1 章 操作系统导论", true, 3),
                CourseChapterItem("os-c2", "第 2 章 进程管理与调度", true, 5),
                CourseChapterItem("os-c3", "第 3 章 同步互斥与死锁", false, 5),
                CourseChapterItem("os-c4", "第 4 章 内存管理与虚拟内存", false, 5),
            ),
            mindMap = CourseMindMapNode(
                id = "os-m0",
                title = "操作系统核心",
                mastery = KnowledgeMastery.LEARNING,
                children = listOf(
                    CourseMindMapNode("os-m1", "进程与线程调度", KnowledgeMastery.MASTERED),
                    CourseMindMapNode("os-m2", "死锁检测与避免", KnowledgeMastery.LEARNING),
                    CourseMindMapNode("os-m3", "虚拟页式存储", KnowledgeMastery.REVIEW),
                ),
            ),
        ),
        CourseHub(
            id = "course-eng",
            name = "大学英语 II",
            teacher = "孙老师",
            room = "外语楼 206",
            scheduleDay = 3,
            startSlot = 5,
            endSlot = 6,
            timeRange = "14:30-16:05",
            credit = "2.5 学分",
            examCountdown = "距期末 19 天",
            colorIndex = 4,
            weekRange = "第 1-16 周",
            todos = listOf(
                CourseTodoItem("eng-t1", "背诵 Unit 5 学术写作词汇", "周五前", false, "课后作业"),
            ),
            knowledgePoints = listOf(
                CourseKnowledgePoint("eng-k1", "长难句定语从句拆分", "先找主谓宾，再剥离修饰从句。", KnowledgeMastery.LEARNING, 2),
            ),
            chapters = listOf(
                CourseChapterItem("eng-c1", "Unit 1-3 阅读与听力", true, 3),
                CourseChapterItem("eng-c2", "Unit 4 学术段落写作", false, 3),
                CourseChapterItem("eng-c3", "Unit 5 翻译与口语", false, 3),
            ),
            mindMap = CourseMindMapNode("eng-m0", "大学英语 II", KnowledgeMastery.LEARNING, listOf(
                CourseMindMapNode("eng-m1", "阅读理解策略", KnowledgeMastery.MASTERED),
                CourseMindMapNode("eng-m2", "学术写作模板", KnowledgeMastery.LEARNING),
            )),
        ),
        CourseHub(
            id = "course-prob",
            name = "概率论与数理统计",
            teacher = "周副教授",
            room = "理教 215",
            scheduleDay = 1,
            startSlot = 1,
            endSlot = 2,
            timeRange = "08:20-09:55",
            credit = "3.0 学分",
            examCountdown = "距期末 26 天",
            colorIndex = 5,
            weekRange = "第 1-16 周",
            extraSlots = listOf(CourseTimeSlot(day = 3, startSlot = 7, endSlot = 8, room = "理教 215")),
            todos = listOf(
                CourseTodoItem("prob-t1", "整理贝叶斯公式与全概率典型例题", "下周二", false, "课堂重点"),
            ),
            knowledgePoints = listOf(
                CourseKnowledgePoint("prob-k1", "贝叶斯定理", "后验概率由先验与似然乘积归一化得到。", KnowledgeMastery.LEARNING, 3),
                CourseKnowledgePoint("prob-k2", "正态分布标准化", "Z = (X - μ) / σ，查标准正态表。", KnowledgeMastery.MASTERED, 3),
            ),
            chapters = listOf(
                CourseChapterItem("prob-c1", "第 1 章 随机事件与概率", true, 4),
                CourseChapterItem("prob-c2", "第 2 章 随机变量及其分布", false, 5),
                CourseChapterItem("prob-c3", "第 3 章 数字特征", false, 4),
            ),
            mindMap = CourseMindMapNode("prob-m0", "概率与统计", KnowledgeMastery.LEARNING, listOf(
                CourseMindMapNode("prob-m1", "条件概率与贝叶斯", KnowledgeMastery.LEARNING),
                CourseMindMapNode("prob-m2", "常见分布族", KnowledgeMastery.MASTERED),
            )),
        ),
        CourseHub(
            id = "course-pol",
            name = "形势与政策",
            teacher = "刘老师",
            room = "大礼堂 B2",
            scheduleDay = 5,
            startSlot = 5,
            endSlot = 6,
            timeRange = "14:30-16:05",
            credit = "1.0 学分",
            examCountdown = "论文提交 15 天",
            colorIndex = 6,
            weekRange = "第 1-16 周",
            todos = listOf(
                CourseTodoItem("pol-t1", "完成 1500 字专题思考报告", "下周五", false, "结课考核"),
            ),
            knowledgePoints = listOf(
                CourseKnowledgePoint("pol-k1", "科技创新与新质生产力", "结合人工智能赋能教育生产力案例。", KnowledgeMastery.LEARNING, 2),
            ),
            chapters = listOf(
                CourseChapterItem("pol-c1", "专题一 宏观形势", true, 2),
                CourseChapterItem("pol-c2", "专题二 科技前沿", false, 2),
            ),
            mindMap = CourseMindMapNode("pol-m0", "形势与政策", KnowledgeMastery.LEARNING, listOf(
                CourseMindMapNode("pol-m1", "科技自立自强", KnowledgeMastery.LEARNING),
            )),
        ),
    )
}

fun buildCourseContextSummary(
    courses: List<CourseHub>,
    focusedCourseName: String? = null,
): String {
    if (courses.isEmpty()) return ""
    val ordered = if (!focusedCourseName.isNullOrBlank()) {
        courses.sortedByDescending { it.name == focusedCourseName }
    } else {
        courses
    }
    return buildString {
        ordered.take(6).forEach { c ->
            val pending = c.todos.filter { !it.done }.joinToString("；") { "${it.title}(${it.dueLabel})" }
            val weak = c.knowledgePoints
                .filter { it.mastery == KnowledgeMastery.WEAK || it.mastery == KnowledgeMastery.REVIEW }
                .joinToString("、") { it.title }
            appendLine(
                "《${c.name}》进度 ${c.progressPercent}%，学到：${c.currentChapterTitle}" +
                    (if (pending.isNotBlank()) "；待办：$pending" else "；无待办") +
                    (if (weak.isNotBlank()) "；待巩固知识点：$weak" else ""),
            )
        }
    }.trim()
}

fun buildRagDocsFromCourses(courses: List<CourseHub>): List<com.classagent.app.data.RagDocPayload> = buildList {
    courses.forEach { c ->
        c.knowledgePoints.forEach { kp ->
            add(
                com.classagent.app.data.RagDocPayload(
                    docId = "hub:${c.id}:kp:${kp.id}",
                    courseName = c.name,
                    sourceKind = "knowledge_point",
                    title = kp.title,
                    content = "${kp.summary}（当前掌握度：${kp.mastery.label}）",
                    citationLabel = "《${c.name}》· 知识点",
                    scopeId = c.id,
                ),
            )
        }
        c.todos.forEach { t ->
            add(
                com.classagent.app.data.RagDocPayload(
                    docId = "hub:${c.id}:todo:${t.id}",
                    courseName = c.name,
                    sourceKind = "todo",
                    title = t.title,
                    content = "截止：${t.dueLabel}，状态：${if (t.done) "已完成" else "未完成"}，来源：${t.sourceHint}",
                    citationLabel = "《${c.name}》· 待办",
                    scopeId = c.id,
                ),
            )
        }
        c.notes.forEach { n ->
            add(
                com.classagent.app.data.RagDocPayload(
                    docId = "hub:${c.id}:note:${n.id}",
                    courseName = c.name,
                    sourceKind = "note",
                    title = n.title,
                    content = n.content,
                    citationLabel = "《${c.name}》· 笔记",
                    scopeId = c.id,
                ),
            )
        }
        val flatMap = buildString {
            fun walk(node: CourseMindMapNode, depth: Int) {
                appendLine("${"  ".repeat(depth)}- ${node.title}（${node.mastery.label}）")
                node.children.forEach { walk(it, depth + 1) }
            }
            walk(c.mindMap, 0)
        }.trim()
        if (flatMap.isNotBlank()) {
            add(
                com.classagent.app.data.RagDocPayload(
                    docId = "hub:${c.id}:mindmap",
                    courseName = c.name,
                    sourceKind = "mindmap",
                    title = "${c.name} 知识思维导图",
                    content = flatMap,
                    citationLabel = "《${c.name}》· 思维导图",
                    scopeId = c.id,
                ),
            )
        }
    }
}
