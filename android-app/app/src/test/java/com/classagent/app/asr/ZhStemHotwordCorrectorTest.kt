package com.classagent.app.asr

import org.junit.Assert.assertEquals
import org.junit.Test

class ZhStemHotwordCorrectorTest {
    @Test
    fun normalizesCjkSpacesAndStemTerms() {
        assertEquals("拉格朗日中值定理", ZhStemHotwordCorrector.normalize("拉 格 朗 日 中 值 定 理"))
        assertEquals("使用洛必达法则求极限", ZhStemHotwordCorrector.normalize("使用落臂打法则求极限"))
        assertEquals(
            "拥塞控制中的慢启动阶段会增大拥塞窗口",
            ZhStemHotwordCorrector.normalize("拥色控制中的慢启动阶段会增大拥色窗口"),
        )
        assertEquals("哈希表可以通过链地址法解决冲突", ZhStemHotwordCorrector.normalize("哈西表可以通过练地址法解决冲突"))
        assertEquals("单源最短路径算法", ZhStemHotwordCorrector.normalize("单元最短路径算法"))
        assertEquals("罗尔定理和柯西中值定理", ZhStemHotwordCorrector.normalize("罗尔定理和科西中值定理"))
        assertEquals("理解事务隔离级别", ZhStemHotwordCorrector.normalize("理解事物隔离级别"))
    }

    @Test
    fun leavesEverydaySpeechAndEnglishUntouched() {
        assertEquals("这个方法非常有效，面积也很大。", ZhStemHotwordCorrector.normalize("这个方法非常有效，面积也很大。"))
        assertEquals("今天下午去图书馆借了两本历史小说。", ZhStemHotwordCorrector.normalize("今天下午去图书馆借了两本历史小说。"))
        assertEquals("使用 Python 编写列表推导式", ZhStemHotwordCorrector.normalize("使用 Python 编写列表推导式"))
    }
}
