@file:OptIn(ExperimentalFoundationApi::class)

package com.kakario.biblehymn.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kakario.biblehymn.R
import com.kakario.biblehymn.data.MemoCategory
import com.kakario.biblehymn.data.MemoStore
import com.kakario.biblehymn.data.Prefs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 필기 메모장 — 분류별 메모 목록 + 줄 노트 편집.
 * 화면 키보드는 위쪽 [키보드] 토글로만 뜬다. 꺼 두면 눌러도 커서만 깜빡이고
 * 블루투스·물리 키보드로 바로 입력된다.
 */
@Composable
fun MemoPane(
    prefs: Prefs,
    tablet: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember { MemoStore.get(context) }
    var version by remember { mutableIntStateOf(0) }
    fun changed() { version++ }

    var catId by remember { mutableLongStateOf(store.categories.first().id) }
    if (store.categories.none { it.id == catId }) catId = store.categories.first().id
    var openId by remember { mutableStateOf<Long?>(null) }
    var keyboard by remember { mutableStateOf(prefs.memoKeyboard(default = !tablet)) }
    var editor by remember { mutableStateOf<EditText?>(null) }

    var addingCat by remember { mutableStateOf(false) }
    var catMenu by remember { mutableStateOf<MemoCategory?>(null) }
    var renamingCat by remember { mutableStateOf<MemoCategory?>(null) }
    var deletingCat by remember { mutableStateOf<MemoCategory?>(null) }
    var deletingMemo by remember { mutableStateOf<Long?>(null) }

    fun closeMemo() {
        editor?.let { hideIme(context, it) }
        openId?.let { store.dropIfEmpty(it) }
        openId = null
        editor = null
        changed()
    }

    val currentOpen by rememberUpdatedState(openId)
    DisposableEffect(Unit) {
        onDispose {
            currentOpen?.let { store.dropIfEmpty(it) }
            store.flush()
        }
    }
    BackHandler { if (openId != null) closeMemo() else onClose() }

    val dateFmt = remember { SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA) }
    val cs = MaterialTheme.colorScheme

    Surface(modifier.imePadding(), color = cs.surface) {
        Column(Modifier.fillMaxSize()) {
            // ── 머리줄: 필기 · [키보드] · 닫기 ──
            Row(
                Modifier.fillMaxWidth().background(cs.surfaceVariant.copy(alpha = 0.5f)).padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_memo), null, Modifier.size(20.dp), tint = cs.primary)
                Text("필기", Modifier.padding(start = 6.dp), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.weight(1f))
                Surface(
                    onClick = {
                        keyboard = !keyboard
                        prefs.setMemoKeyboard(keyboard)
                        editor?.let { et ->
                            et.showSoftInputOnFocus = keyboard
                            if (keyboard) showIme(context, et) else hideIme(context, et)
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (keyboard) cs.primary else cs.surface,
                    contentColor = if (keyboard) cs.onPrimary else cs.onSurfaceVariant,
                    border = if (keyboard) null else androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant),
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_keyboard), null, Modifier.size(18.dp))
                        Text(
                            if (keyboard) "화면 키보드 켬" else "화면 키보드 끔",
                            Modifier.padding(start = 5.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "필기 닫기") }
            }

            // ── 분류 칩 (길게 누르면 이름 바꾸기·삭제) ──
            key(version) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    store.categories.forEach { c ->
                        CatChip(
                            text = "${c.name} ${store.count(c.id)}",
                            selected = c.id == catId,
                            onClick = { if (c.id != catId) { closeMemo(); catId = c.id } },
                            onLongClick = { catMenu = c },
                        )
                    }
                    CatChip(text = "+ 분류", selected = false, onClick = { addingCat = true }, onLongClick = {})
                }
            }
            HorizontalDivider()

            val open = openId?.let { store.get(it) }
            if (open == null) {
                // ── 메모 목록 ──
                val list = remember(version, catId) { store.memosIn(catId) }
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        TextButton(
                            onClick = { openId = store.newMemo(catId).id; changed() },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        ) { Text("+ 새 메모", fontSize = 15.sp) }
                    }
                    if (list.isEmpty()) item {
                        Text(
                            "아직 메모가 없어요. [+ 새 메모]를 눌러 적어 보세요.",
                            Modifier.padding(16.dp),
                            color = cs.onSurfaceVariant,
                            fontSize = 14.sp,
                        )
                    }
                    items(list, key = { it.id }) { m ->
                        val lines = m.text.trim().lines()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .combinedClickable(onClick = { openId = m.id })
                                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    lines.firstOrNull()?.ifBlank { null } ?: "(빈 메모)",
                                    fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    (lines.drop(1).firstOrNull { it.isNotBlank() }?.let { "$it · " } ?: "") + dateFmt.format(Date(m.updatedAt)),
                                    fontSize = 12.sp, color = cs.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { deletingMemo = m.id }) {
                                Icon(Icons.Filled.Delete, contentDescription = "메모 삭제", tint = cs.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider(Modifier.padding(start = 16.dp), color = cs.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            } else {
                // ── 편집: 줄 노트 ──
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { closeMemo() }) { Text("◀ 목록") }
                    Text(
                        dateFmt.format(Date(open.updatedAt)),
                        Modifier.weight(1f), fontSize = 12.sp, color = cs.onSurfaceVariant,
                    )
                    IconButton(onClick = { deletingMemo = open.id }) {
                        Icon(Icons.Filled.Delete, contentDescription = "메모 삭제", tint = cs.onSurfaceVariant)
                    }
                }
                val textColor = cs.onSurface.toArgb()
                val ruleColor = cs.onSurface.copy(alpha = 0.12f).toArgb()
                val marginColor = Color(0xFFE57373).copy(alpha = 0.35f).toArgb()
                val hintColor = cs.onSurfaceVariant.copy(alpha = 0.6f).toArgb()
                key(open.id) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            LinedEditText(ctx).apply {
                                setText(open.text)
                                setSelection(text.length)
                                val id = open.id
                                addTextChangedListener(object : TextWatcher {
                                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                                    override fun afterTextChanged(s: Editable?) { store.updateMemo(id, s.toString()) }
                                })
                                editor = this
                                post {
                                    requestFocus()
                                    if (keyboard) showIme(context, this)
                                }
                            }
                        },
                        update = { et ->
                            et.showSoftInputOnFocus = keyboard
                            et.setTextColor(textColor)
                            et.setHintTextColor(hintColor)
                            et.ruleColor = ruleColor
                            et.marginColor = marginColor
                            et.invalidate()
                        },
                    )
                }
            }
        }
    }

    // ── 대화상자 ──
    if (addingCat) {
        TextInputDialog(
            title = "새 분류",
            initial = "",
            placeholder = "예: 설교 메모, 큐티",
            onDismiss = { addingCat = false },
            onSave = { name ->
                if (name.isNotBlank()) { closeMemo(); catId = store.addCategory(name.trim()).id }
                addingCat = false
                changed()
            },
        )
    }
    catMenu?.let { c ->
        AlertDialog(
            onDismissRequest = { catMenu = null },
            title = { Text("분류 '${c.name}'") },
            text = { Text("이름을 바꾸거나 지울 수 있어요.") },
            confirmButton = { TextButton(onClick = { catMenu = null; renamingCat = c }) { Text("이름 바꾸기") } },
            dismissButton = {
                if (store.categories.size > 1) TextButton(onClick = { catMenu = null; deletingCat = c }) { Text("삭제") }
                else TextButton(onClick = { catMenu = null }) { Text("닫기") }
            },
        )
    }
    renamingCat?.let { c ->
        TextInputDialog(
            title = "분류 이름 바꾸기",
            initial = c.name,
            onDismiss = { renamingCat = null },
            onSave = { name ->
                if (name.isNotBlank()) store.renameCategory(c.id, name.trim())
                renamingCat = null
                changed()
            },
        )
    }
    deletingCat?.let { c ->
        AlertDialog(
            onDismissRequest = { deletingCat = null },
            title = { Text("분류 삭제") },
            text = { Text("'${c.name}' 분류와 그 안의 메모 ${store.count(c.id)}개를 모두 지울까요?") },
            confirmButton = {
                TextButton(onClick = {
                    if (catId == c.id) closeMemo()
                    store.deleteCategory(c.id)
                    deletingCat = null
                    changed()
                }) { Text("삭제") }
            },
            dismissButton = { TextButton(onClick = { deletingCat = null }) { Text("취소") } },
        )
    }
    deletingMemo?.let { id ->
        AlertDialog(
            onDismissRequest = { deletingMemo = null },
            title = { Text("메모 삭제") },
            text = { Text("이 메모를 지울까요?") },
            confirmButton = {
                TextButton(onClick = {
                    if (openId == id) { editor?.let { hideIme(context, it) }; openId = null; editor = null }
                    store.deleteMemo(id)
                    deletingMemo = null
                    changed()
                }) { Text("삭제") }
            },
            dismissButton = { TextButton(onClick = { deletingMemo = null }) { Text("취소") } },
        )
    }
}

@Composable
private fun CatChip(text: String, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) cs.secondaryContainer else cs.surface,
        contentColor = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant),
    ) {
        Text(
            text,
            Modifier
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

private fun showIme(context: Context, et: EditText) {
    et.requestFocus()
    (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(et, 0)
}

private fun hideIme(context: Context, et: EditText) {
    (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(et.windowToken, 0)
}

/** 연습장처럼 흐린 가로줄 + 왼쪽 여백선이 그려지는 입력칸 */
private class LinedEditText(ctx: Context) : EditText(ctx) {
    var ruleColor = 0x1F000000
    var marginColor = 0x59E57373
    private val dp = resources.displayMetrics.density
    private val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = dp }

    init {
        background = null
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        isSingleLine = false
        setHorizontallyScrolling(false)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setLineSpacing(14 * dp, 1f)
        setPadding((30 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (24 * dp).toInt())
        hint = "여기에 적어 보세요"
        isVerticalScrollBarEnabled = true
    }

    override fun onDraw(canvas: Canvas) {
        val l = layout
        val lh = lineHeight
        if (l != null && lh > 0) {
            rule.color = ruleColor
            val top = extendedPaddingTop
            val under = paint.fontMetrics.descent + 3 * dp
            var y = top + l.getLineBaseline(0) + under
            val bottom = maxOf(top + l.height + lh, scrollY + height).toFloat()
            while (y < bottom) {
                canvas.drawLine(0f, y, width.toFloat(), y, rule)
                y += lh
            }
            rule.color = marginColor
            val x = 22 * dp
            canvas.drawLine(x, scrollY.toFloat(), x, (scrollY + height).toFloat().coerceAtLeast(bottom), rule)
        }
        super.onDraw(canvas)
    }
}
