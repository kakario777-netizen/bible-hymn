package com.kakario.biblehymn.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class MemoCategory(val id: Long, val name: String)
data class Memo(val id: Long, val categoryId: Long, val text: String, val updatedAt: Long)

/** 필기 메모장 저장소 — 앱 안 memos.json 한 파일에 분류·메모를 모두 저장 */
class MemoStore private constructor(context: Context) {
    private val file = File(context.filesDir, "memos.json")
    private val handler = Handler(Looper.getMainLooper())
    private val saveTask = Runnable { writeNow() }

    val categories = mutableListOf<MemoCategory>()
    private val memos = mutableListOf<Memo>()

    init {
        runCatching {
            if (file.exists()) {
                val o = JSONObject(file.readText())
                val cs = o.optJSONArray("categories") ?: JSONArray()
                for (i in 0 until cs.length()) cs.getJSONObject(i).let {
                    categories += MemoCategory(it.getLong("id"), it.getString("name"))
                }
                val ms = o.optJSONArray("memos") ?: JSONArray()
                for (i in 0 until ms.length()) ms.getJSONObject(i).let {
                    memos += Memo(it.getLong("id"), it.getLong("cat"), it.getString("text"), it.getLong("at"))
                }
            }
        }
        if (categories.isEmpty()) categories += MemoCategory(1L, "기본")
    }

    private fun newId(): Long = maxOf(
        System.currentTimeMillis(),
        (categories.maxOfOrNull { it.id } ?: 0L) + 1,
        (memos.maxOfOrNull { it.id } ?: 0L) + 1,
    )

    fun memosIn(categoryId: Long): List<Memo> =
        memos.filter { it.categoryId == categoryId }.sortedByDescending { it.updatedAt }

    fun count(categoryId: Long) = memos.count { it.categoryId == categoryId }

    fun get(id: Long): Memo? = memos.firstOrNull { it.id == id }

    fun addCategory(name: String): MemoCategory {
        val c = MemoCategory(newId(), name)
        categories += c
        saveSoon()
        return c
    }

    fun renameCategory(id: Long, name: String) {
        val i = categories.indexOfFirst { it.id == id }
        if (i >= 0) categories[i] = categories[i].copy(name = name)
        saveSoon()
    }

    /** 분류를 지우면 그 안의 메모도 함께 지움. 마지막 분류는 지우지 않음 */
    fun deleteCategory(id: Long) {
        if (categories.size <= 1) return
        categories.removeAll { it.id == id }
        memos.removeAll { it.categoryId == id }
        saveSoon()
    }

    fun newMemo(categoryId: Long): Memo {
        val m = Memo(newId(), categoryId, "", System.currentTimeMillis())
        memos += m
        saveSoon()
        return m
    }

    fun updateMemo(id: Long, text: String) {
        val i = memos.indexOfFirst { it.id == id }
        if (i < 0 || memos[i].text == text) return
        memos[i] = memos[i].copy(text = text, updatedAt = System.currentTimeMillis())
        saveSoon()
    }

    fun deleteMemo(id: Long) {
        memos.removeAll { it.id == id }
        saveSoon()
    }

    /** 빈 메모는 남기지 않음 */
    fun dropIfEmpty(id: Long) {
        if (get(id)?.text?.isBlank() == true) deleteMemo(id)
    }

    private fun saveSoon() {
        handler.removeCallbacks(saveTask)
        handler.postDelayed(saveTask, 500)
    }

    fun flush() {
        handler.removeCallbacks(saveTask)
        writeNow()
    }

    private fun writeNow() {
        val o = JSONObject()
        o.put("categories", JSONArray().apply {
            categories.forEach { put(JSONObject().put("id", it.id).put("name", it.name)) }
        })
        o.put("memos", JSONArray().apply {
            memos.forEach {
                put(JSONObject().put("id", it.id).put("cat", it.categoryId).put("text", it.text).put("at", it.updatedAt))
            }
        })
        runCatching {
            val tmp = File(file.parentFile, "memos.json.tmp")
            tmp.writeText(o.toString())
            tmp.renameTo(file)
        }
    }

    companion object {
        @Volatile private var instance: MemoStore? = null
        fun get(context: Context): MemoStore =
            instance ?: synchronized(this) { instance ?: MemoStore(context.applicationContext).also { instance = it } }
    }
}
