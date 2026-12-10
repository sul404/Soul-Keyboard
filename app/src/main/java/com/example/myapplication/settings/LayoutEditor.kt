package com.example.myapplication.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.myapplication.keyboard.*
import java.util.UUID

@Composable
fun LayoutEditor(store: KeyboardPreferences, onPreview: (String) -> Unit = {}) {
    val context = LocalContext.current
    val drafts = remember { LayoutDraftStore(context) }
    var current by remember { mutableStateOf(drafts.openId?.let(drafts::read)) }
    var revision by remember { mutableIntStateOf(0) }
    var activation by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var symbols by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(drafts.selectedId) }
    var undo by remember { mutableStateOf<LayoutDraft?>(null) }
    var rejected by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(drafts.trayPage) }
    LaunchedEffect(page) { drafts.trayPage=page }
    var message by remember { mutableStateOf("") }
    var sizing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    val profiles = remember(revision) { store.profiles() }
    val saved = remember(revision) { drafts.all() }
    fun edit(value: LayoutDraft) { undo=current; current=value; drafts.save(value); revision++ }
    fun open(value: LayoutDraft) { drafts.save(value); drafts.openId=value.id; current=value; selected=null; drafts.selectedId=null; undo=null; page=0; message="" }
    fun close() { current=null; drafts.openId=null; selected=null; drafts.selectedId=null; revision++ }
    BackHandler(current != null && selected == null && !creating && !sizing && !symbols) { close() }
    if (symbols) SymbolPicker { symbols=false }
    deleting?.let { id -> AlertDialog(onDismissRequest={deleting=null}, title={UiText("Delete layout?")},
        text={UiText("This removes this custom layout and its saved draft. Built-in layouts stay available.")},
        confirmButton={CompactButton({store.deleteLayout(id); drafts.delete(id); deleting=null; revision++}) {UiText("Delete")}},
        dismissButton={CompactButton({deleting=null}) {UiText("Cancel")}}) }
    if (creating) NewLayoutDialog(store, {creating=false}) { value -> open(value); creating=false }
    val draft=current
    if (draft == null) {
        CompactButton({creating=true}, modifier=Modifier.fillMaxWidth()) {UiText("+ Create new layout")}
        UiText("Built-in language layouts are fixed. Start from scratch or copy a layout to customize it.", style=MaterialTheme.typography.bodySmall)
        CompactButton({symbols=true}) {UiText("Symbols")}
        CompactButton({activation=true}, modifier=Modifier.fillMaxWidth()) {UiText("Enabled languages & layouts")}
        if (activation) AlertDialog(onDismissRequest={activation=false}, title={UiText("Enabled languages & layouts")}, text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val enabled=store.enabledLayouts()
                profiles.forEach { profile ->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        UiText(profile.title, Modifier.weight(1f))
                        Switch(profile.id in enabled, {store.setLayoutEnabled(profile.id,it);revision++}, enabled=profile.id !in enabled || enabled.size>1)
                    }
                }
                if(profiles.isNotEmpty()) HorizontalDivider()
                KeyboardLanguages.all.forEach { language ->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        UiText(language.title, Modifier.weight(1f))
                        Switch(language.id in enabled, {store.setLayoutEnabled(language.id,it);revision++}, enabled=language.id !in enabled || enabled.size>1)
                    }
                }
            }
        },confirmButton={CompactButton({activation=false}){UiText("Done")}})
        val ids=(saved.map{it.id}+profiles.map{it.id}).distinct()
        if(ids.isNotEmpty()) UiText("Your layouts & drafts", style=MaterialTheme.typography.titleSmall)
        ids.forEach { id ->
            val value=saved.firstOrNull{it.id==id}
            val profile=profiles.firstOrNull{it.id==id}
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                UiText(value?.title ?: profile!!.title, Modifier.weight(1f))
                CompactButton({open(value ?: LayoutDraft(id,profile!!.title,profile.language,store.layout(id).copy(rowGrids=emptyMap())))}){UiText("Edit")}
                CompactButton({deleting=id}){UiText("×")}
            }
        }
        LayoutTransferControls(store, store.activeLayout(store.language())) {revision++}
        return
    }
    Row(verticalAlignment=Alignment.CenterVertically) {
        CompactButton({close()}) {UiText("←")}
        Column(Modifier.weight(1f)) {UiText(draft.title, style=MaterialTheme.typography.titleMedium); UiText("Draft saved automatically", style=MaterialTheme.typography.bodySmall)}
        CompactButton({undo?.let { previous -> val old=current; current=previous; drafts.save(previous); undo=old; revision++ }}, enabled=undo!=null) {UiText("Undo")}
    }
    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        CompactButton({sizing=true}) {UiText("Grid ${draft.layout.columns.toInt()} × ${draft.layout.rows.toInt()}")}
        CompactButton({
            val key=KeySpec(label="a", tap=KeyAction.text("a"), x=-1f,y=-1f)
            edit(draft.copy(layout=draft.layout.copy(keys=draft.layout.keys+key)))
            page=(draft.tray.size)/9; selected=key.id; drafts.selectedId=key.id
        }, enabled=draft.layout.keys.size<120) {UiText("+ Key")}
        CompactButton({symbols=true}) {UiText("Symbols")}
    }
    CompactButton({edit(draft.spaceRow())}, enabled=draft.layout.keys.none{it.tap==KeyAction.text(" ")} && draft.layout.keys.size<=115) {UiText("+ Space row")}
    UiText("Drag pieces freely between the grid and tray. Tap a key to change its size or actions. Red means it cannot fit.",style=MaterialTheme.typography.bodySmall)
    val dark=MaterialTheme.colorScheme.background.let { it.red+it.green+it.blue<1.5f }
    val lastPage=((draft.tray.size-1).coerceAtLeast(0))/9
    val boardHeight=minOf(44*draft.layout.rows, androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp*.38f)
    val trayPieces=TrayPacking.pack(draft.tray.drop(page.coerceAtMost(lastPage)*9).take(9),draft.layout.columns)
    val trayHeight=(trayPieces.maxOfOrNull { it.y+it.height } ?: 1f)*boardHeight/draft.layout.rows
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        AndroidView(factory={LayoutStudioView(it)}, update={view ->
            view.boardHeightDp=boardHeight; view.draft=draft; view.page=page.coerceAtMost(lastPage); view.dark=dark; view.rejected=rejected
            view.onEdit={selected=it; drafts.selectedId=it}
            view.onDrop={id,x,y ->
                draft.layout.keys.firstOrNull{it.id==id}?.let {key ->
                    rejected=if(x<0) id else null
                    val next=draft.update(key.copy(x=x,y=y)); edit(next)
                    if(x<0) page=(next.tray.indexOfFirst{it.id==id}.coerceAtLeast(0))/9
                }
            }; view.invalidate()
        }, modifier=Modifier.fillMaxWidth().height((boardHeight+32+trayHeight+4).dp))
    }
    if(lastPage>0) Row(verticalAlignment=Alignment.CenterVertically) {
        CompactButton({page=(page.coerceAtMost(lastPage)-1).coerceAtLeast(0)},enabled=page>0) {UiText("←")}
        UiText("${page.coerceAtMost(lastPage)+1} / ${lastPage+1}")
        CompactButton({page=(page+1).coerceAtMost(lastPage)},enabled=page<lastPage) {UiText("→")}
    }
    val error=draft.board.validate()
    if(draft.tray.isNotEmpty()) UiText("Unplaced keys stay saved in this draft. Only keys on the grid are activated.", style=MaterialTheme.typography.bodySmall)
    if(error!=null) UiText(error, style=MaterialTheme.typography.bodySmall)
    CompactButton({drafts.save(draft); store.publishDraft(draft.id,draft.title,draft.language,draft.board); message="Saved and activated"; onPreview(draft.id); revision++}, enabled=error==null, modifier=Modifier.fillMaxWidth()) {UiText("Save & use layout")}
    if(message.isNotEmpty()) UiText(message)
    if(profiles.any{it.id==draft.id}) LayoutTransferControls(store,draft.id) {revision++}
    if(sizing) GridSizeDialog(draft.layout.columns.toInt(),draft.layout.rows.toInt(),{sizing=false}) {w,h -> edit(draft.resize(w.toFloat(),h.toFloat())); sizing=false}
    val key=draft.layout.keys.firstOrNull{it.id==selected}
    if(key!=null) StudioKeyDialog(key,draft.layout.columns,draft.layout.rows, {selected=null; drafts.selectedId=null},
        {new -> val next=draft.update(new); rejected=if(next.tray.any{it.id==new.id}) new.id else null; edit(next)},
        {edit(draft.copy(layout=draft.layout.copy(keys=draft.layout.keys.filterNot{it.id==key.id}))); selected=null; drafts.selectedId=null})
}

@Composable
private fun StudioChoice(title:String, value:String, options:List<Pair<String,String>>, onChange:(String)->Unit) {
    var expanded by remember {mutableStateOf(false)}
    Box { CompactButton({expanded=true}) {UiText("$title: ${options.firstOrNull{it.first==value}?.second ?: value} ▾")}
        DropdownMenu(expanded,{expanded=false}) {options.forEach{(id,label)->DropdownMenuItem(text={UiText(label)},onClick={onChange(id);expanded=false})}} }
}

@Composable
private fun NewLayoutDialog(store:KeyboardPreferences, dismiss:()->Unit, create:(LayoutDraft)->Unit) {
    var title by remember {mutableStateOf("")}
    var language by remember {mutableStateOf(store.language())}
    var copy by remember {mutableStateOf(true)}
    var source by remember {mutableStateOf(language)}
    var columns by remember {mutableStateOf(store.layout(language).columns.toInt().toString())}; var rows by remember {mutableStateOf(store.layout(language).rows.toInt().toString())}
    var bottom by remember {mutableStateOf(false)}
    val choices=KeyboardLanguages.all.map{it.id to it.title}+listOf("numbers" to "Numbers")+store.profiles().map{it.id to it.title}
    AlertDialog(onDismissRequest=dismiss,title={UiText("Create new layout")},text={Column(Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(title,{title=it.take(40)},label={UiText("Name (optional)")}, placeholder={UiText(KeyboardLanguages.get(language).title)},singleLine=true)
        StudioChoice("Language",language,KeyboardLanguages.all.map{it.id to it.title}) {language=it;source=it;if(copy){val l=store.layout(it);columns=l.columns.toInt().toString();rows=l.rows.toInt().toString()}}
        Row(verticalAlignment=Alignment.CenterVertically) {Switch(!copy,{copy=!it; bottom=it; if(!it){val l=store.layout(source); columns=l.columns.toInt().toString();rows=l.rows.toInt().toString()}}); UiText("Start from scratch")}
        if(copy) StudioChoice("Source",source,choices) {source=it; val l=store.layout(it); columns=l.columns.toInt().toString();rows=l.rows.toInt().toString()}
        OutlinedTextField(columns,{columns=it.filter(Char::isDigit).take(2)},label={UiText("Grid width (4–20)")},singleLine=true)
        OutlinedTextField(rows,{rows=it.filter(Char::isDigit).take(2)},label={UiText("Grid height (1–10)")},singleLine=true)
        Row(verticalAlignment=Alignment.CenterVertically) {Checkbox(bottom,{bottom=it});UiText("Add space row automatically")}
    }},confirmButton={CompactButton({
        val layout=if(copy) store.layout(source).copy(keys=store.layout(source).keys.map{it.copy(id=UUID.randomUUID().toString())},rowGrids=emptyMap()) else KeyboardLayout(columns.toFloat(),rows.toFloat(),emptyList())
        var draft=LayoutDraft("custom_"+UUID.randomUUID(),title.trim().ifEmpty {KeyboardLanguages.get(language).title},language,layout).resize(columns.toFloat(),rows.toFloat())
        if(bottom) draft=draft.spaceRow()
        create(draft)
    },enabled=columns.toIntOrNull() in 4..20 && rows.toIntOrNull() in 1..10) {UiText("Create")}},dismissButton={CompactButton(dismiss){UiText("Cancel")}})
}

@Composable
private fun GridSizeDialog(width:Int,height:Int,dismiss:()->Unit,save:(Int,Int)->Unit) {
    var w by remember{mutableStateOf(width.toString())};var h by remember{mutableStateOf(height.toString())}
    AlertDialog(onDismissRequest=dismiss,title={UiText("Keyboard grid")},text={Column {
        OutlinedTextField(w,{w=it.filter(Char::isDigit).take(2)},label={UiText("Width (4–20)")},singleLine=true)
        OutlinedTextField(h,{h=it.filter(Char::isDigit).take(2)},label={UiText("Height (1–10)")},singleLine=true)
        UiText("Keys outside the resized grid move to the tray.",style=MaterialTheme.typography.bodySmall)
    }},confirmButton={CompactButton({save(w.toInt(),h.toInt())},enabled=w.toIntOrNull() in 4..20 && h.toIntOrNull() in 1..10){UiText("Apply")}},dismissButton={CompactButton(dismiss){UiText("Cancel")}})
}

@Composable
private fun StudioKeyDialog(key:KeySpec,columns:Float,rows:Float,dismiss:()->Unit,change:(KeySpec)->Unit,delete:()->Unit) {
    var width by remember(key.id){mutableStateOf(key.width.toString())}
    var height by remember(key.id){mutableStateOf(key.height.toString())}
    AlertDialog(onDismissRequest=dismiss,title={UiText("Edit key · auto-saved")},text={Column(Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(key.label,{change(key.copy(label=it.take(30)))},label={UiText("Label")},singleLine=true)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(width,{width=it;it.toFloatOrNull()?.takeIf{n->n.isFinite() && n in .1f..columns}?.let{n->change(key.copy(width=n))}},modifier=Modifier.weight(1f),label={UiText("Width")},singleLine=true)
            OutlinedTextField(height,{height=it;it.toFloatOrNull()?.takeIf{n->n.isFinite() && n in .1f..rows}?.let{n->change(key.copy(height=n))}},modifier=Modifier.weight(1f),label={UiText("Height")},singleLine=true)
        }
        UiText("Dimensions are grid units. A key that no longer fits moves to the tray.",style=MaterialTheme.typography.bodySmall)
        ActionEditor("Tap",key.tap,true){change(key.copy(tap=it))}
        ActionEditor("Swipe up",key.up,true){change(key.copy(up=it))}
        ActionEditor("Swipe down",key.down,true){change(key.copy(down=it))}
        CompactButton({change(key.copy(x=-1f,y=-1f));dismiss()}){UiText("Move to tray")}
        CompactButton(delete){UiText("Delete key")}
    }},confirmButton={CompactButton(dismiss){UiText("Done")}})
}
