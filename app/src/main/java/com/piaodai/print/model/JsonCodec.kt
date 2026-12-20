package com.piaodai.print.model

import org.json.JSONArray
import org.json.JSONObject

/** JSON persistence helpers.  Kept dependency-free (org.json ships with Android). */
object JsonCodec {

    fun documentToJson(doc: BannerDocument): JSONObject = JSONObject().apply {
        put("id", doc.id)
        put("name", doc.name)
        put("widthMm", doc.widthMm.toDouble())
        put("heightMm", doc.heightMm.toDouble())
        put("dpi", doc.dpi)
        put("copies", doc.copies)
        put("leftFontId", doc.leftFontId)
        put("rightFontId", doc.rightFontId)
        put("leftFontSizeMm", doc.leftFontSizeMm.toDouble())
        put("rightFontSizeMm", doc.rightFontSizeMm.toDouble())
        put("swallowtail", doc.swallowtail)
        put("showShop", doc.showShop)
        put("shopName", doc.shopName)
        put("shopPhone", doc.shopPhone)
        put("createdAt", doc.createdAt)
        put("updatedAt", doc.updatedAt)
        put("left", JSONObject().apply {
            put("prefix", doc.left.prefix)
            put("appellation", doc.left.appellation)
            put("honorific", doc.left.honorific)
            put("tail", doc.left.tail)
            put("custom", doc.left.custom)
        })
        put("right", JSONObject().apply {
            put("lead", doc.right.lead)
            put("suffix", doc.right.suffix)
            put("groups", JSONArray().apply {
                doc.right.groups.forEach { group ->
                    put(JSONObject().apply {
                        put("title", group.title)
                        put("members", JSONArray().apply {
                            group.members.forEach { member ->
                                put(JSONObject().apply {
                                    put("relation", member.relation)
                                    put("name", member.name)
                                })
                            }
                        })
                    })
                }
            })
        })
        put("border", JSONObject().apply {
            put("enabled", doc.border.enabled)
            put("kind", doc.border.kind.id)
            put("widthMm", doc.border.widthMm.toDouble())
            put("marginMm", doc.border.marginMm.toDouble())
        })
    }

    fun documentFromJson(json: JSONObject): BannerDocument {
        val left = json.optJSONObject("left")
        val right = json.optJSONObject("right")
        val border = json.optJSONObject("border")
        val groups = mutableListOf<GenerationGroup>()
        right?.optJSONArray("groups")?.let { arr ->
            for (i in 0 until arr.length()) {
                val g = arr.optJSONObject(i) ?: continue
                val members = mutableListOf<Member>()
                g.optJSONArray("members")?.let { marr ->
                    for (j in 0 until marr.length()) {
                        val m = marr.optJSONObject(j) ?: continue
                        members.add(Member(m.optString("relation", ""), m.optString("name", "")))
                    }
                }
                groups.add(GenerationGroup(g.optString("title", ""), members))
            }
        }
        return BannerDocument(
            id = json.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
            name = json.optString("name", "未命名"),
            widthMm = json.optDouble("widthMm", 80.0).toFloat(),
            heightMm = json.optDouble("heightMm", 1000.0).toFloat(),
            dpi = json.optInt("dpi", 203),
            copies = json.optInt("copies", 1),
            left = LeftContent(
                prefix = left?.optString("prefix", "沉痛悼念") ?: "沉痛悼念",
                appellation = left?.optString("appellation", "") ?: "",
                honorific = left?.optString("honorific", "老大人") ?: "老大人",
                tail = left?.optString("tail", "千古") ?: "千古",
                custom = left?.optString("custom", "") ?: ""
            ),
            right = RightContent(
                lead = right?.optString("lead", "孝") ?: "孝",
                groups = groups,
                suffix = right?.optString("suffix", "敬挽") ?: "敬挽"
            ),
            leftFontId = json.optString("leftFontId", FontChoice.XINGKAI.id),
            rightFontId = json.optString("rightFontId", FontChoice.XINGKAI.id),
            leftFontSizeMm = json.optDouble("leftFontSizeMm", 0.0).toFloat(),
            rightFontSizeMm = json.optDouble("rightFontSizeMm", 0.0).toFloat(),
            border = BorderStyle(
                enabled = border?.optBoolean("enabled", true) ?: true,
                kind = BorderKind.fromId(border?.optString("kind", BorderKind.MEANDER.id)),
                widthMm = border?.optDouble("widthMm", 5.0)?.toFloat() ?: 5f,
                marginMm = border?.optDouble("marginMm", 5.0)?.toFloat() ?: 5f
            ),
            swallowtail = json.optBoolean("swallowtail", false),
            showShop = json.optBoolean("showShop", false),
            shopName = json.optString("shopName", ""),
            shopPhone = json.optString("shopPhone", ""),
            createdAt = json.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = json.optLong("updatedAt", System.currentTimeMillis())
        ).normalized()
    }

    fun documentToJsonString(doc: BannerDocument): String = documentToJson(doc).toString()

    fun documentFromJsonString(text: String?): BannerDocument? {
        if (text.isNullOrBlank()) return null
        return try {
            documentFromJson(JSONObject(text))
        } catch (_: Exception) {
            null
        }
    }

    fun templateToJson(template: BannerTemplate): JSONObject = JSONObject().apply {
        put("id", template.id)
        put("name", template.name)
        put("description", template.description)
        put("builtIn", template.builtIn)
        put("updatedAt", template.updatedAt)
        put("document", documentToJson(template.document))
    }

    fun templateFromJson(json: JSONObject): BannerTemplate? {
        val doc = json.optJSONObject("document") ?: return null
        return BannerTemplate(
            id = json.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
            name = json.optString("name", "未命名模板"),
            description = json.optString("description", ""),
            builtIn = json.optBoolean("builtIn", false),
            document = documentFromJson(doc),
            updatedAt = json.optLong("updatedAt", System.currentTimeMillis())
        )
    }

    fun templatesToJsonString(list: List<BannerTemplate>): String {
        return JSONArray().apply { list.forEach { put(templateToJson(it)) } }.toString()
    }

    fun templatesFromJsonString(text: String?): List<BannerTemplate> {
        if (text.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(text)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { templateFromJson(it) }?.let { add(it) }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun historyToJson(entry: HistoryEntry): JSONObject = JSONObject().apply {
        put("id", entry.id)
        put("action", entry.action)
        put("detail", entry.detail)
        put("createdAt", entry.createdAt)
        put("document", documentToJson(entry.document))
    }

    fun historyFromJson(json: JSONObject): HistoryEntry? {
        val doc = json.optJSONObject("document") ?: return null
        return HistoryEntry(
            id = json.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
            action = json.optString("action", "记录"),
            detail = json.optString("detail", ""),
            document = documentFromJson(doc),
            createdAt = json.optLong("createdAt", System.currentTimeMillis())
        )
    }

    fun historyToJsonString(list: List<HistoryEntry>): String {
        return JSONArray().apply { list.forEach { put(historyToJson(it)) } }.toString()
    }

    fun historyFromJsonString(text: String?): List<HistoryEntry> {
        if (text.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(text)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { historyFromJson(it) }?.let { add(it) }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
