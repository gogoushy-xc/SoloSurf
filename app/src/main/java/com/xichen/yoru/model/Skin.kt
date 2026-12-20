package com.xichen.yoru.model

/**
 * 皮肤 id 放在 model 层：设置持久化（data）与主题实现（ui.theme）都要用它，
 * 而 data 不应该反向依赖 ui。
 *
 * 严格保留 NOIR / AZURITE / XUAN / CYBERPUNK 枚举名以 100% 兼容历史持久化配置：
 * - NOIR（默认）：Apple 瓷白钴蓝浅色外壳 + 暗房舞台
 * - AZURITE：浅灰松青浅色外壳 + 暗房舞台
 * - XUAN：钛灰朱砂浅色外壳 + 暗房舞台
 * - CYBERPUNK：暗房石墨夜间外壳（替换原霓虹配色）
 */
enum class SkinId(val label: String, val latin: String, val summary: String) {
    NOIR("瓷白钴蓝", "PORCELAIN", "默认 · 瓷白画廊与单一钴蓝"),
    AZURITE("浅灰松青", "PINE", "柔和 · 低对比浅灰与松青"),
    XUAN("钛灰朱砂", "TITANIUM", "建筑 · 冷灰外壳与器材朱红"),
    CYBERPUNK("暗房石墨", "DARKROOM", "夜间 · 纯暗石墨与冰蓝强调")
}
