from __future__ import annotations

import itertools
import re
from collections import defaultdict
from functools import lru_cache
from typing import Iterable, Optional

# Curated university STEM & computer science classroom glossary.
# Used ONLY for exact/near-homophone Pinyin-matched term restoration (zero impact on unrelated speech).
DEFAULT_UNIVERSITY_STEM_GLOSSARY: tuple[str, ...] = (
    # Higher Mathematics / Calculus
    "拉格朗日中值定理",
    "柯西中值定理",
    "罗尔定理",
    "洛必达法则",
    "泰勒展开",
    "泰勒公式",
    "麦克劳林展开",
    "傅里叶变换",
    "拉普拉斯变换",
    "牛顿莱布尼茨公式",
    "格林公式",
    "高斯公式",
    "斯托克斯公式",
    "二重积分",
    "三重积分",
    "定积分",
    "不定积分",
    "反常积分",
    "偏导数",
    "二阶导数",
    "高阶导数",
    "方向导数",
    "复合函数",
    "内层函数",
    "微分中值定理",
    "未定式",
    "闭区间",
    "开区间",
    "有向面积",
    "单调有界准则",
    "夹逼准则",
    "幂级数",
    "傅里叶级数",
    "微分方程",
    "齐次方程",
    # Linear Algebra & Probability
    "高斯消元法",
    "线性方程组",
    "特征值",
    "特征向量",
    "正交矩阵",
    "对称矩阵",
    "奇异值分解",
    "伴随矩阵",
    "克拉默法则",
    "矩阵的秩",
    "线性无关",
    "线性相关",
    "正定矩阵",
    "贝叶斯定理",
    "全概率公式",
    "先验概率",
    "后验概率",
    "马尔可夫链",
    "状态转移",
    "频谱分析",
    "泊松分布",
    "正态分布",
    "指数分布",
    "二项分布",
    "大数定律",
    "中心极限定理",
    "协方差",
    "方差分析",
    "假设检验",
    "最大似然估计",
    # Data Structures & Algorithms
    "红黑树",
    "平衡二叉树",
    "二叉搜索树",
    "完全二叉树",
    "哈夫曼树",
    "中序遍历",
    "前序遍历",
    "后序遍历",
    "层序遍历",
    "有向图",
    "无向图",
    "有向无环图",
    "非负权图",
    "拓扑排序",
    "迪杰斯特拉算法",
    "弗洛伊德算法",
    "克鲁斯卡尔算法",
    "普里姆算法",
    "动态规划",
    "贪心算法",
    "分治算法",
    "回溯算法",
    "分支限界法",
    "时间复杂度",
    "空间复杂度",
    "哈希表",
    "散列表",
    "开放寻址法",
    "链地址法",
    "拉链法",
    "快速排序",
    "归并排序",
    "堆排序",
    "希尔排序",
    "二分查找",
    "滑动窗口",
    "单调栈",
    "并查集",
    "字典树",
    "最小生成树",
    "单源最短路径",
    "多源最短路径",
    "最短路径",
    "递归",
    # Computer Networks
    "拥塞控制",
    "拥塞窗口",
    "慢启动",
    "拥塞避免",
    "快速重传",
    "快恢复",
    "三次握手",
    "四次挥手",
    "传输控制协议",
    "用户数据报协议",
    "流量控制",
    "子网掩码",
    "域名解析",
    "路由表",
    "拥塞",
    # Operating Systems & Databases
    "虚拟内存",
    "分页机制",
    "分段机制",
    "缺页中断",
    "页面置换",
    "进程切换",
    "线程同步",
    "信号量",
    "管程",
    "死锁",
    "不可剥夺",
    "循环等待",
    "互斥",
    "银行家算法",
    "寄存器上下文",
    "高速缓存",
    "事务隔离级别",
    "关系代数",
    "范式",
    "主外键",
    "聚簇索引",
    "非聚簇索引",
)

# Polyphone readings that commonly diverge in STEM contexts (keeps lookup tiny & fast).
_INITIALS = (
    "zh", "ch", "sh", "b", "p", "m", "f", "d", "t", "n", "l",
    "g", "k", "h", "j", "q", "x", "r", "z", "c", "s", "y", "w",
)

_CJK_SPAN_RE = re.compile(r"[\u4e00-\u9fff]+")

# Safe extra syllable aliases for common domain misrecognitions (only used inside STEM glossary matching).
_EXTRA_READINGS: dict[str, tuple[str, ...]] = {
    "塞": ("se", "sai"),
    "长": ("chang", "zhang"),
    "行": ("hang", "xing"),
    "重": ("chong", "zhong"),
    "调": ("tiao", "diao"),
    "度": ("du",),
    "链": ("lian",),
}


def _pinyin_initial(syllable: str) -> str:
    for init in _INITIALS:
        if syllable.startswith(init):
            return init
    return ""


def _char_readings(ch: str) -> tuple[str, ...]:
    if ch in _EXTRA_READINGS:
        return _EXTRA_READINGS[ch]
    try:
        from pypinyin import Style, pinyin

        vals = pinyin(ch, style=Style.NORMAL, heteronym=True, errors="default")
        if vals and vals[0]:
            # Keep at most 2 unique readings per char to prevent combinatorial blowup.
            dedup: list[str] = []
            for v in vals[0]:
                v_clean = v.lower().replace("ü", "v")
                if v_clean and v_clean not in dedup:
                    dedup.append(v_clean)
                if len(dedup) >= 2:
                    break
            if dedup:
                return tuple(dedup)
    except Exception:
        pass
    return (ch,)


def _term_pinyin_variants(term: str, max_variants: int = 8) -> list[tuple[str, ...]]:
    per_char = [_char_readings(c) for c in term]
    variants: list[tuple[str, ...]] = []
    for combo in itertools.product(*per_char):
        variants.append(combo)
        if len(variants) >= max_variants:
            break
    return variants


def _span_primary_pinyin(span: str) -> tuple[str, ...]:
    try:
        from pypinyin import Style, pinyin

        vals = pinyin(span, style=Style.NORMAL, heteronym=False, errors="default")
        return tuple(v[0].lower().replace("ü", "v") for v in vals)
    except Exception:
        return tuple(span)


class PinyinHotwordCorrector:
    """Fast, conservative exact-Pinyin academic term restorer.

    Only performs exact toneless Pinyin matching (never crosses punctuation or whitespace)
    so everyday speech like "这个方法非常有效面积也很大" is never falsely rewritten.
    """

    def __init__(self, terms: Iterable[str]) -> None:
        clean_terms: list[str] = []
        seen: set[str] = set()
        for t in terms:
            s = t.strip()
            if len(s) >= 2 and _CJK_SPAN_RE.fullmatch(s) and s not in seen:
                seen.add(s)
                clean_terms.append(s)

        # Longest terms first for greedy non-overlapping matching.
        self.terms: tuple[str, ...] = tuple(sorted(clean_terms, key=lambda x: (-len(x), x)))
        self._exact_index: dict[tuple[str, ...], str] = {}

        for term in self.terms:
            variants = _term_pinyin_variants(term, max_variants=8)
            for py_tup in variants:
                self._exact_index.setdefault(py_tup, term)

        self._lengths_desc: tuple[int, ...] = tuple(sorted({len(t) for t in self.terms}, reverse=True))

    def __len__(self) -> int:
        return len(self.terms)

    def _match_at(self, span: str, span_py: tuple[str, ...], pos: int) -> Optional[tuple[int, str]]:
        rem = len(span) - pos
        for length in self._lengths_desc:
            if length > rem:
                continue
            sub_py = span_py[pos : pos + length]
            hit = self._exact_index.get(sub_py)
            if hit is not None:
                return length, hit
        return None

    def correct(self, text: str) -> str:
        if not text or not self.terms:
            return text

        def _replace_span(match: re.Match[str]) -> str:
            span = match.group(0)
            if len(span) < 2:
                return span
            span_py = _span_primary_pinyin(span)
            if len(span_py) != len(span):
                return span
            out: list[str] = []
            i = 0
            while i < len(span):
                m = self._match_at(span, span_py, i)
                if m is not None:
                    length, replacement = m
                    out.append(replacement)
                    i += length
                else:
                    out.append(span[i])
                    i += 1
            return "".join(out)

        return _CJK_SPAN_RE.sub(_replace_span, text)


@lru_cache(maxsize=1)
def get_default_hotword_corrector() -> PinyinHotwordCorrector:
    return PinyinHotwordCorrector(DEFAULT_UNIVERSITY_STEM_GLOSSARY)


def build_hotword_corrector(
    extra_hotwords: Optional[Iterable[str]] = None,
    *,
    use_default_glossary: bool = True,
) -> Optional[PinyinHotwordCorrector]:
    extras = [w.strip() for w in (extra_hotwords or []) if w.strip()]
    if not extras:
        return get_default_hotword_corrector() if use_default_glossary else None
    merged: list[str] = []
    if use_default_glossary:
        merged.extend(DEFAULT_UNIVERSITY_STEM_GLOSSARY)
    merged.extend(extras)
    return PinyinHotwordCorrector(merged)
