package com.piaodai.print.data

import com.piaodai.print.model.BannerDocument
import com.piaodai.print.model.BannerTemplate
import com.piaodai.print.model.GenerationGroup
import com.piaodai.print.model.LeftContent
import com.piaodai.print.model.Member
import com.piaodai.print.model.RightContent

/**
 * Built-in funeral banner templates.  All names are fictional placeholders; the editor
 * opens with them selected for quick replacement.
 */
object BuiltInTemplates {

    private fun make(
        id: String,
        name: String,
        description: String,
        appellation: String,
        groups: List<GenerationGroup>,
        prefix: String = "沉痛悼念",
        honorific: String = "老大人",
        tail: String = "千古",
        lead: String = "孝",
        suffix: String = "敬挽"
    ): BannerTemplate {
        val doc = BannerDocument(
            id = "builtin-doc-$id",
            name = name,
            left = LeftContent(prefix = prefix, appellation = appellation, honorific = honorific, tail = tail),
            right = RightContent(lead = lead, groups = groups, suffix = suffix)
        )
        return BannerTemplate(
            id = "builtin-$id",
            name = name,
            description = description,
            builtIn = true,
            document = doc
        )
    }

    val ALL: List<BannerTemplate> = listOf(
        make(
            "grandmother", "祖母", "孝孙 · 男/媳夫妻并排（示例：张三、李四）", "祖母",
            listOf(GenerationGroup("孙", listOf(Member("男", "张三"), Member("媳", "李四"))))
        ),
        make(
            "grandfather", "祖父", "孝孙 · 男/媳并排", "祖父",
            listOf(GenerationGroup("孙", listOf(Member("男", "王小明"), Member("媳", "李小红"))))
        ),
        make(
            "uncle_paternal", "伯父", "孝侄 · 女/婿并排（示例：赵小云、钱立）", "伯父",
            listOf(GenerationGroup("侄", listOf(Member("女", "赵小云"), Member("婿", "钱立"))))
        ),
        make(
            "uncle_paternal_junior", "叔父", "孝侄 · 男/媳并排", "叔父",
            listOf(GenerationGroup("侄", listOf(Member("男", "王建国"), Member("媳", "李秀兰"))))
        ),
        make(
            "uncle_maternal", "舅父", "孝甥 · 男/媳并排", "舅父",
            listOf(GenerationGroup("甥", listOf(Member("男", "陈志强"), Member("媳", "刘梅"))))
        ),
        make(
            "uncle_in_law", "姨父", "孝姨侄 · 男/媳并排（示例：柯明、张慧）", "姨父",
            listOf(GenerationGroup("姨侄", listOf(Member("男", "柯明"), Member("媳", "张慧"))))
        ),
        make(
            "father", "父亲", "孝男/媳 · 多辈分可继续添加", "父亲",
            listOf(GenerationGroup("", listOf(Member("男", "王建国"), Member("媳", "李秀兰"))))
        ),
        make(
            "mother", "母亲", "孝男/媳 · 多辈分可继续添加", "母亲",
            listOf(GenerationGroup("", listOf(Member("男", "王建国"), Member("媳", "李秀兰"))))
        ),
        make(
            "father_in_law", "岳父", "孝女/婿并排", "岳父",
            listOf(GenerationGroup("", listOf(Member("女", "王丽"), Member("婿", "张伟"))))
        ),
        make(
            "mother_in_law", "岳母", "孝女/婿并排", "岳母",
            listOf(GenerationGroup("", listOf(Member("女", "王丽"), Member("婿", "张伟"))))
        ),
        make(
            "multi_generation", "多辈分示例", "孝 + 姻姨侄孙 + 男/媳并排，用于演示多辈分分组", "姨父",
            listOf(GenerationGroup("姻姨侄孙", listOf(Member("男", "江涛"), Member("媳", "邓丹"))))
        ),
        make(
            "blank", "通用空白", "仅预置标题骨架与一列落款，自行填写", "",
            listOf(GenerationGroup("", listOf(Member("男", ""), Member("媳", ""))))
        )
    )
}
