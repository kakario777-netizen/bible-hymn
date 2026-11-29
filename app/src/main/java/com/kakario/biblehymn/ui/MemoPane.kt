@file:OptIn(ExperimentalFoundationApi::class)

package com.kakario.biblehymn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kakario.biblehymn.R
import com.kakario.biblehymn.data.MemoCategory
import com.kakario.biblehymn.data.MemoStore
import com.kakario.biblehymn.data.Prefs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 필기 메모장 — 분류별 메모 목록 + 줄 노트.
 * 목록에서 열면 읽기 모드, 노트를 누르면 필기 모드.
 * 화면 키보드는 위쪽 토글로만 뜬다. 꺼 두면 커서만 깜빡이고 블루투스·물리 키보드로 입력.
 * 글꼴·크기·줄 간격은 성경 글꼴 설정을 그대로 따른다.
 */
@Composable
internal fun MemoPane(
    prefs: Prefs,
    style: ReaderStyle,
    tablet: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember { MemoStore.get(context) }
    val kb = LocalSoftwareKeyboardController.current
    var version by remember { mutableIntStateOf(0) }
    fun changed() { version++ }

    var catId by remember { mutableLongStateOf(store.categories.first().id) }
    if (store.categories.none { it.id == catId }) catId = store.categories.first().id
    var openId by remember { mutableStateOf<Long?>(null) }
    var writing by remember { mutableStateOf(false) }
    var keyboard by remember { mutableStateOf(prefs.memoKeyboard(default = !tablet)) }

    var addingCat by remember { mutableStateOf(false) }
    var catMenu by remember { mutableStateOf<MemoCategory?>(null) }
    var renamingCat by remember { mutableStateOf<MemoCategory?>(null) }
    var deletingCat by remember { mutableStateOf<MemoCategory?>(null) }
    var deletingMemo by remember { mutableStateOf<Long?>(null) }

    fun closeMemo() {
        kb?.hide()
        openId?.let { store.dropIfEmpty(it) }
        openId = null
        writing = false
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
            // ── 머리줄 ── 폰: [◀ 성경책으로]  태블릿: 필기 · 닫기
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(cs.surfaceVariant.copy(alpha = 0.5f))
                    .padding(start = if (tablet) 12.dp else 2.dp, end = 4.dp)
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (tablet) {
                    Icon(painterResource(R.drawable.ic_memo), null, Modifier.size(20.dp), tint = cs.primary)
                    Text("필기", Modifier.padding(start = 6.dp), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                } else {
                    TextButton(onClick = onClose) { Text("◀ 성경책으로", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    onClick = {
                        keyboard = !keyboard
                        prefs.setMemoKeyboard(keyboard)
                        if (writing) { if (keyboard) kb?.show() else kb?.hide() }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (keyboard) cs.primary else cs.surface,
                    contentColor = if (keyboard) cs.onPrimary else cs.onSurfaceVariant,
                    border = if (keyboard) null else BorderStroke(1.dp, cs.outlineVariant),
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
                if (tablet) IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "필기 닫기") }
                else Spacer(Modifier.width(8.dp))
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
                            onClick = { openId = store.newMemo(catId).id; writing = true; changed() },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        ) { Text("+ 새 메모", fontSize = 15.sp) }
                    }
                    items(list, key = { it.id }) { m ->
                        val lines = m.text.trim().lines()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .combinedClickable(onClick = { openId = m.id; writing = false })
                                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    lines.firstOrNull().orEmpty(),
                                    fontFamily = style.fontFamily,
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
                // ── 노트 (읽기 → 누르면 필기) ──
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { closeMemo() }) { Text("◀ 목록") }
                    Text(
                        dateFmt.format(Date(open.updatedAt)),
                        Modifier.weight(1f), fontSize = 12.sp, color = cs.onSurfaceVariant,
                    )
                    if (writing) TextButton(onClick = { kb?.hide(); writing = false }) { Text("읽기") }
                    IconButton(onClick = { deletingMemo = open.id }) {
                        Icon(Icons.Filled.Delete, contentDescription = "메모 삭제", tint = cs.onSurfaceVariant)
                    }
                }
                key(open.id) {
                    LinedNote(
                        initial = open.text,
                        style = style,
                        writing = writing,
                        keyboard = keyboard,
                        onStartWriting = { writing = true },
                        onChange = { store.updateMemo(open.id, it) },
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
            title = { Text(c.name) },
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
            text = { Text("'${c.name}' 분류와 메모 ${store.count(c.id)}개를 지울까요?") },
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
                    if (openId == id) { kb?.hide(); openId = null; writing = false }
                    store.deleteMemo(id)
                    deletingMemo = null
                    changed()
                }) { Text("삭제") }
            },
            dismissButton = { TextButton(onClick = { deletingMemo = null }) { Text("취소") } },
        )
    }
}

/** 연습장처럼 흐린 가로줄 + 왼쪽 여백선. 읽기 모드에서 누르면 그 자리에 커서를 두고 필기 모드로. */
@Composable
private fun LinedNote(
    initial: String,
    style: ReaderStyle,
    writing: Boolean,
    keyboard: Boolean,
    onStartWriting: () -> Unit,
    onChange: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val kb = LocalSoftwareKeyboardController.current
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val focus = remember { FocusRequester() }
    val scroll = rememberScrollState()

    val lineH = style.size * style.lineSpacing
    val textStyle = TextStyle(
        fontFamily = style.fontFamily,
        fontWeight = style.weight,
        fontSize = style.size.sp,
        lineHeight = lineH.sp,
        color = cs.onSurface,
    )
    val startPad = 30.dp
    val topPad = 8.dp
    val rule = cs.onSurface.copy(alpha = 0.12f)
    val margin = Color(0xFFE57373).copy(alpha = 0.35f)

    LaunchedEffect(writing) {
        if (writing) {
            focus.requestFocus()
            if (keyboard) kb?.show()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewH = maxHeight
        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            BasicTextField(
                value = value,
                onValueChange = {
                    value = it
                    onChange(it.text)
                },
                readOnly = !writing,
                textStyle = textStyle,
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    showKeyboardOnFocus = keyboard,
                ),
                onTextLayout = { layout = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewH)
                    .focusRequester(focus)
                    .drawBehind {
                        val lh = with(density) { lineH.sp.toPx() }
                        val top = topPad.toPx()
                        val l = layout
                        var y = top + (if (l != null && l.lineCount > 0) l.getLineBottom(0) else lh) - 1.dp.toPx()
                        while (y < size.height) {
                            drawLine(rule, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                            y += lh
                        }
                        val x = 22.dp.toPx()
                        drawLine(margin, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                    }
                    .padding(start = startPad, end = 14.dp, top = topPad, bottom = 24.dp),
            )
            // 읽기 모드: 누른 자리에 커서를 두고 필기 시작
            if (!writing) Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        detectTapGestures { p ->
                            val l = layout
                            val pos = if (l == null) value.text.length else
                                l.getOffsetForPosition(Offset(p.x - startPad.toPx(), p.y - topPad.toPx()))
                            value = value.copy(selection = TextRange(pos.coerceIn(0, value.text.length)))
                            onStartWriting()
                        }
                    },
            )
        }
    }
}

/**
 * 태블릿: 성경과 필기를 나란히(가로) 또는 위아래(세로)로. 가운데 줄을 끌어 폭 조절.
 * 한쪽이 옛 갤럭시 폴드 커버 화면 비율(약 0.4)보다 좁아지지 않게 막는다.
 */
@Composable
internal fun SplitView(
    sideBySide: Boolean,
    prefs: Prefs,
    modifier: Modifier,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    var frac by remember { mutableFloatStateOf(prefs.memoSplit) }
    BoxWithConstraints(modifier) {
        val handle = 14.dp
        val total: Dp = (if (sideBySide) maxWidth else maxHeight) - handle
        val cross: Dp = if (sideBySide) maxHeight else maxWidth
        val minPane = cross * 0.4f
        val lo = if (minPane * 2 >= total) 0.5f else minPane / total
        val f = frac.coerceIn(lo, 1f - lo)
        val firstSize = total * f
        val totalPx = with(density) { total.toPx() }
        val drag = rememberDraggableState { d -> frac = (frac.coerceIn(lo, 1f - lo) + d / totalPx).coerceIn(lo, 1f - lo) }
        val handleMod = Modifier
            .background(cs.surfaceVariant)
            .draggable(
                state = drag,
                orientation = if (sideBySide) Orientation.Horizontal else Orientation.Vertical,
                onDragStopped = { prefs.memoSplit = frac.coerceIn(lo, 1f - lo) },
            )
        if (sideBySide) Row(Modifier.fillMaxSize()) {
            first(Modifier.width(firstSize).fillMaxHeight())
            Box(handleMod.width(handle).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(4.dp, 40.dp).background(cs.onSurfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(2.dp)))
            }
            second(Modifier.weight(1f).fillMaxHeight())
        } else Column(Modifier.fillMaxSize()) {
            first(Modifier.height(firstSize).fillMaxWidth())
            Box(handleMod.height(handle).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp, 4.dp).background(cs.onSurfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(2.dp)))
            }
            second(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun CatChip(text: String, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) cs.secondaryContainer else cs.surface,
        contentColor = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
        border = if (selected) null else BorderStroke(1.dp, cs.outlineVariant),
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
