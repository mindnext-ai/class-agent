from __future__ import annotations

import re
from typing import Any

# Strip punctuation, symbols, and whitespace — keep CJK characters, ASCII letters, and digits.
# Matches standard AISHELL / WenetSpeech Chinese CER evaluation protocol.
_STRIP_RE = re.compile(
    r"[\s\u3000.,!?;:'\"()\[\]{}<>/\\|`~@#$%^&*_+=—–－·…、。，！？；：“”‘’（）【】《》「」『』〔〕〈〉]+"
)


def normalize_zh_for_cer(text: str) -> str:
    """Normalize Chinese/mixed text for strict character-error-rate evaluation.

    Only strips punctuation/whitespace and lowercases ASCII letters.
    Does NOT rewrite words or numbers so CER reflects genuine ASR accuracy.
    """
    return _STRIP_RE.sub("", text).lower()


def levenshtein_distance(ref: str, hyp: str) -> int:
    """Compute exact Levenshtein edit distance at character level."""
    n, m = len(ref), len(hyp)
    if n == 0:
        return m
    if m == 0:
        return n
    prev = list(range(m + 1))
    curr = [0] * (m + 1)
    for i in range(1, n + 1):
        curr[0] = i
        rc = ref[i - 1]
        for j in range(1, m + 1):
            cost = 0 if rc == hyp[j - 1] else 1
            curr[j] = min(
                prev[j] + 1,       # deletion
                curr[j - 1] + 1,   # insertion
                prev[j - 1] + cost,  # substitution
            )
        prev, curr = curr, prev
    return prev[m]


def compute_zh_cer(reference: str, hypothesis: str) -> dict[str, Any]:
    """Compute CER and recognition accuracy percentage between reference and hypothesis."""
    ref_norm = normalize_zh_for_cer(reference)
    hyp_norm = normalize_zh_for_cer(hypothesis)
    edits = levenshtein_distance(ref_norm, hyp_norm)
    ref_len = len(ref_norm)
    if ref_len == 0:
        cer = 0.0 if len(hyp_norm) == 0 else 1.0
    else:
        cer = edits / ref_len
    accuracy = max(0.0, (1.0 - cer) * 100.0)
    return {
        "ref_norm": ref_norm,
        "hyp_norm": hyp_norm,
        "ref_len": ref_len,
        "edits": edits,
        "cer": cer,
        "cer_pct": round(cer * 100.0, 2),
        "accuracy_pct": round(accuracy, 2),
    }
