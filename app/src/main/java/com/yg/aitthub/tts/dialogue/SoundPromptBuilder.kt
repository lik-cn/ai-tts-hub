package com.yg.aitthub.tts.dialogue

import com.yg.aitthub.data.model.SoundEffect

/**
 * 音效提示词构建器：分级决策，省 token。
 *
 * 设计原则（用户明确要求）：
 * - 大部分情况：AI 查「关键词→音效」映射表，套模板即可，不推理
 * - 少量争议情况：表里没有、需要结合上下文判断时才思考
 *
 * 生成的内容直接塞进 system prompt 的第 9 条规则。
 */
object SoundPromptBuilder {

    /**
     * 从音效库名自动推导关键词映射。
     *
     * 规则：音效名里含什么词，就响应什么词的原文描写。
     * 例：音效名「🌩️打雷声」→ 原文出现「打雷/雷声/雷鸣」时触发
     *
     * 这样不需要用户配置，AI 拿到的是一张可直接套用的表。
     */
    fun build(effects: List<SoundEffect>): String {
        if (effects.isEmpty()) return ""

        val sb = StringBuilder()
        sb.appendLine("【音效规则 - 两级决策，严格按此执行】")
        sb.appendLine()

        // ---- 第一级：模板表（直接套用，不要思考）----
        sb.appendLine("第一级（默认，占 95%）：查下表，台词含左列关键词就标注对应音效，直接套用不要推理。")
        sb.appendLine("映射表（音效名必须原样使用）：")
        for (e in effects.take(80)) {
            val kws = keywordsFor(e.name)
            if (kws.isNotEmpty()) {
                sb.appendLine("  「${kws.joinToString("/")}」→ [音效:${e.name}]")
            }
        }
        sb.appendLine()

        // ---- 时机模板 ----
        sb.appendLine("时机模板（也是查表，不推理）：")
        sb.appendLine("  · 台词描述『正在/此刻』的声音（刮风、雨下起来、脚步靠近）→ 音效与台词同时 → [音效:名]")
        sb.appendLine("  · 台词提到『已经发生』的声音（外面打雷了、刚才有人敲门）→ 音效先响 → [音效:名/提前]")
        sb.appendLine("  · 判断不了就用同时，不要纠结。")
        sb.appendLine()

        // ---- 第二级：仅争议情况 ----
        sb.appendLine("第二级（仅 5%，表里没有才用）：")
        sb.appendLine("只有当原文明确描写了声音、但上表找不到对应音效时才思考，")
        sb.appendLine("从可用音效里选一个最接近的；如果没有合适的，就不标注音效。不要为了用音效而硬凑。")
        sb.appendLine()

        // ---- 可用音效全集 ----
        sb.appendLine("可用音效全集（只能用这些名字，禁止编造）：")
        sb.appendLine("  ${effects.take(100).joinToString("、") { it.name }}")
        if (effects.size > 100) sb.appendLine("  （另有 ${effects.size - 100} 个，未列出）")

        return sb.toString()
    }

    /**
     * 从音效名提取触发关键词。
     * 去掉 emoji 和"声/音效"后缀，保留核心词。
     */
    private fun keywordsFor(name: String): List<String> {
        var core = name
            .replace(Regex("[\\p{So}\\p{Sk}\\p{Emoji_Presentation}]+"), "") // 去 emoji
            .replace("音效", "")
            .replace("声", "")
            .trim()

        if (core.length < 2) return emptyList()

        val result = mutableListOf<String>()
        result += core

        // 常见同义词扩展（模板化，不推理）
        val aliases = mapOf(
            "打雷" to listOf("雷声", "雷鸣", "轰隆"),
            "闪电" to listOf("电闪", "霹雳"),
            "刮风" to listOf("风声", "起风", "大风"),
            "下雨" to listOf("雨声", "雨点", "淅沥"),
            "脚步" to listOf("走路", "奔跑"),
            "敲门" to listOf("叩门"),
            "爆炸" to listOf("轰然", "炸开"),
            "水流" to listOf("河流", "溪水"),
            "海浪" to listOf("波涛", "浪花"),
            "风铃" to listOf("铃声"),
        )
        aliases[core]?.let { result += it }
        // 反向匹配
        for ((k, vs) in aliases) {
            if (core in vs || k.contains(core)) {
                result += k
                result += vs
            }
        }

        return result.distinct().take(6)
    }
}
