package io.github.vprodc83.gamecatalog.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.vprodc83.gamecatalog.core.Text as T
import io.github.vprodc83.gamecatalog.data.Item
import io.github.vprodc83.gamecatalog.data.Lista
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Coleção, procurados ou compras, com busca e filtro por console. */
@Composable
fun ListScreen(m: AppModel, lista: Lista, onOpen: (Item) -> Unit) {
    val st by m.repo.state.collectAsState()
    @Suppress("UNUSED_VARIABLE") val pv = m.photosVersion
    // guardados entre idas à ficha do jogo (melhoria 28): busca, filtro e a rolagem da lista
    var q by androidx.compose.runtime.saveable.rememberSaveable(lista) { mutableStateOf("") }
    var console by androidx.compose.runtime.saveable.rememberSaveable(lista) { mutableStateOf("") }
    val rolagem = androidx.compose.foundation.lazy.rememberLazyListState()
    // melhoria 31: recebimento em lote nas Compras (todos os mostrados ou só os marcados)
    var selecionando by androidx.compose.runtime.saveable.rememberSaveable(lista) { mutableStateOf(false) }
    val sel = remember(lista) { androidx.compose.runtime.mutableStateListOf<String>() }
    var lote by remember { mutableStateOf<List<Item>?>(null) }
    var incluir by remember { mutableStateOf(false) }
    val all = remember(st, lista) { st.of(lista) }
    val consoles = remember(all) { all.map { it.console.uppercase() }.filter { it.isNotBlank() }.distinct().sorted() }
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("interface", android.content.Context.MODE_PRIVATE) }
    var ordem by remember(lista) { mutableStateOf(runCatching { prefs.getString("ordem_" + lista.name, "recentes") }.getOrNull() ?: "recentes") }
    @Suppress("UNUSED_VARIABLE") val rv = m.resolver.version
    if (ordem.startsWith("lanc")) androidx.compose.runtime.LaunchedEffect(lista, ordem, all.size) { m.resolver.fetchDates(all) }
    val shown = remember(all, q, console, ordem, rv) {
        val f = all.filter { (console.isEmpty() || it.console.equals(console, true)) && (q.isBlank() || T.score(q, it.nome) >= 0.6 || T.norm(it.nome).contains(T.norm(q))) }
        if (q.isNotBlank()) f.sortedByDescending { T.score(q, it.nome) } else sortItems(m, f, ordem)
    }
    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp), state = rolagem, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text(tr("Procurar em {0}", tr(lista.titulo).lowercase())) }, singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null) }, modifier = Modifier.fillMaxWidth())
                Picker(tr("Ordenar por"), ordem, sortOptions(lista)) { ordem = it; runCatching { prefs.edit().putString("ordem_" + lista.name, it).apply() } }
                if (ordem.startsWith("lanc") && m.resolver.datesRunning) Hint(tr("Buscando datas de lançamento: {0} de {1}", m.resolver.datesDone, m.resolver.datesTotal))
                if (consoles.size > 1) Picker(tr("Console"), console, listOf("" to tr("Todos ({0})", all.size)) + consoles.map { c -> c to "${cn(c)} (${all.count { it.console.equals(c, true) }})" }) { console = it }
                if (lista == Lista.COLECAO && st.config != null) CollectionTools(m)
                if (lista == Lista.COLECAO && all.isNotEmpty()) CoverUpdateCard(m)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Hint(when {
                            st.offline -> tr("Sem internet: mostrando a última cópia salva no aparelho. {0} jogo(s).", shown.size)
                            else -> tr("{0} jogo(s)", shown.size)
                        })
                    }
                    // melhoria 29: copia o que está na tela (busca, console e ordem aplicados) para colar no WhatsApp
                    if (shown.isNotEmpty()) TextButton(onClick = {
                        val texto = textoParaCopiar(m, lista, shown, q, console, ordem)
                        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText(tr(lista.titulo), texto))
                        android.widget.Toast.makeText(ctx, tr("Lista copiada. É só colar no WhatsApp."), android.widget.Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, null, Modifier.padding(end = 6.dp))
                        Text(tr("Copiar lista"))
                    }
                }
                // incluir um jogo direto nos procurados (já com a aba do console filtrado e o texto da busca)
                if (lista == Lista.PROCURADO && st.config?.procurados?.isNotEmpty() == true)
                    OutlinedButton(onClick = { incluir = true }) { Icon(Icons.Default.Add, null, Modifier.padding(end = 6.dp)); Text(tr("Adicionar jogo")) }
                if (lista == Lista.COMPRADO && shown.isNotEmpty() && st.config != null) {
                    if (!selecionando) Chips {
                        FilledTonalButton(onClick = { lote = shown }) { Text(tr("Todos recebidos ({0})", shown.size)) }
                        OutlinedButton(onClick = { sel.clear(); selecionando = true }) { Text(tr("Selecionar")) }
                    } else {
                        Hint(tr("Toque nos jogos que chegaram para marcar."))
                        Chips {
                            Button(enabled = sel.isNotEmpty(), onClick = { lote = shown.filter { it.id in sel } }) { Text(tr("Apenas os selecionados recebidos ({0})", sel.size)) }
                            TextButton(onClick = { if (sel.size == shown.size) sel.clear() else { sel.clear(); sel.addAll(shown.map { it.id }) } }) {
                                Text(if (sel.size == shown.size) tr("Desmarcar todos") else tr("Marcar todos"))
                            }
                            TextButton(onClick = { sel.clear(); selecionando = false }) { Text(tr("Cancelar")) }
                        }
                    }
                }
            }
        }
        if (all.isEmpty()) item {
            Hint(when (lista) {
                Lista.COLECAO -> tr("Sua coleção está vazia. Use Identificar para incluir jogos.")
                Lista.PROCURADO -> if (st.config?.procurados.isNullOrEmpty()) tr("Nenhuma aba de procurados configurada (veja em Ajustes).") else tr("Nenhum jogo procurado em aberto.")
                Lista.COMPRADO -> tr("Nenhuma compra aguardando chegada. Quando comprar um jogo, toque em Comprei.")
            })
        }
        val marcando = selecionando && lista == Lista.COMPRADO
        items(shown, key = { it.id }) { i -> ItemRow(m, i, selecionado = if (marcando) i.id in sel else null, extra = when {
            ordem.startsWith("lanc") -> m.resolver.date(i)?.let { tr("lançamento {0}", fmtDate(it)) } ?: if (m.resolver.dateTried(i)) tr("lançamento: sem data") else null
            ordem == "recentes" || ordem == "antigos" -> addedDate(m, i)?.let { tr("adicionado em {0}", it) }
            else -> null
        }) { if (marcando) { if (i.id in sel) sel.remove(i.id) else sel.add(i.id) } else onOpen(i) } }
        item { Spacer8() }
    }
    if (incluir) {
        val tabs = st.config?.procurados ?: emptyList()
        val aba = if (console.isBlank()) null else tabs.firstOrNull { cn(it.console.ifBlank { it.aba }) == cn(console) || it.console.equals(console, true) }?.aba
        WantDialog(m, console, q.trim(), aba) { incluir = false }
    }
    lote?.let { l -> ReceiveBatchDialog(m, l, onClose = { lote = null }, onDone = { sel.clear(); selecionando = false }) }
}

/**
 * Texto da lista como está na tela, formatado para o WhatsApp (*negrito*, _itálico_) (melhoria 29).
 * Ordenada por console (sem filtro): um bloco por console. Com filtro de console: o console vai só no cabeçalho.
 */
fun textoParaCopiar(m: AppModel, lista: Lista, shown: List<Item>, q: String, console: String, ordem: String): String {
    fun linha(i: Item, comConsole: Boolean): String {
        val partes = mutableListOf<String>()
        if (comConsole && i.console.isNotBlank()) partes += cn(i.console.uppercase())
        if (i.regiao.isNotBlank()) partes += i.regiao
        io.github.vprodc83.gamecatalog.data.Condicao.rotulo(io.github.vprodc83.gamecatalog.data.Condicao.de(i)).let { if (it.isNotEmpty()) partes += it }
        if (lista == Lista.COMPRADO && i.data.isNotBlank()) partes += tr("comprado em {0}", i.data)
        return "• " + i.nome.trim() + if (partes.isEmpty()) "" else " (" + partes.joinToString(" · ") + ")"
    }
    val sb = StringBuilder()
    sb.append('*').append(tr(lista.titulo)).append("* — ").append(tr("{0} jogo(s)", shown.size)).append('\n')
    val filtros = listOfNotNull(console.ifBlank { null }?.let { tr("Console: {0}", cn(it)) }, q.trim().ifBlank { null }?.let { tr("Busca: \"{0}\"", it) })
    if (filtros.isNotEmpty()) sb.append('_').append(filtros.joinToString(" · ")).append("_\n")
    sb.append('\n')
    if (ordem == "console" && console.isBlank() && q.isBlank()) {
        shown.groupBy { it.console.uppercase() }.entries.forEachIndexed { n, (c, l) ->
            if (n > 0) sb.append('\n')
            sb.append('*').append(cn(c).ifBlank { "?" }).append("* (").append(l.size).append(")\n")
            l.forEach { sb.append(linha(it, false)).append('\n') }
        }
    } else shown.forEach { sb.append(linha(it, console.isBlank())).append('\n') }
    return sb.toString().trimEnd()
}

/** Opções de ordenação da lista (melhoria 12). */
fun sortOptions(lista: Lista): List<Pair<String, String>> = listOf(
    "recentes" to tr("Adicionados por último"), "antigos" to tr("Adicionados primeiro"), "az" to tr("Nome (A–Z)"), "za" to tr("Nome (Z–A)"),
    "lanc_antigo" to tr("Lançamento: mais antigos"), "lanc_novo" to tr("Lançamento: mais novos"), "console" to tr("Console e nome"))

/** Data em que entrou na lista: coluna ADICIONADO EM (coleção e procurados) ou DATA (compras). */
fun addedDate(m: AppModel, i: Item): String? {
    val cfg = m.repo.state.value.config ?: return null
    val col = when (i.lista) { Lista.COLECAO -> cfg.colecao.adicionado; Lista.PROCURADO -> cfg.procurados.getOrNull(i.wi)?.adicionado ?: -1; Lista.COMPRADO -> return i.data.ifBlank { null } }
    return if (col >= 0) i.raw.getOrNull(col)?.ifBlank { null } else null
}

/** "dd/MM/aaaa" → número aaaammdd para ordenar (null se vazio ou ilegível). */
fun dateKey(s: String?): Int? {
    val m = "(\\d{1,2})/(\\d{1,2})/(\\d{4})".toRegex().find(s ?: return null) ?: return null
    return m.groupValues[3].toInt() * 10000 + m.groupValues[2].toInt() * 100 + m.groupValues[1].toInt()
}

/** "AAAA-MM-DD" do Wikidata → "dd/MM/aaaa" (ou "MM/aaaa", "aaaa"). */
fun fmtDate(s: String): String = s.split('-').reversed().joinToString("/")

fun sortItems(m: AppModel, l: List<Item>, ordem: String): List<Item> = when (ordem) {
    "az" -> l.sortedBy { T.norm(it.nome) }
    "za" -> l.sortedByDescending { T.norm(it.nome) }
    "console" -> l.sortedWith(compareBy({ T.norm(it.console) }, { T.norm(it.nome) }))
    "antigos" -> l.sortedWith(compareBy<Item>({ dateKey(addedDate(m, it)) ?: 0 }, { it.linha }))
    "lanc_antigo" -> l.sortedWith(compareBy<Item>({ m.resolver.date(it) == null }, { m.resolver.date(it) ?: "" }, { T.norm(it.nome) }))
    "lanc_novo" -> l.sortedWith(compareBy<Item>({ m.resolver.date(it) == null }).thenByDescending { m.resolver.date(it) ?: "" }.thenBy { T.norm(it.nome) })
    // linhas com data primeiro (mais novas no topo); as antigas, sem data, pela posição na tabela (de baixo para cima)
    else -> l.sortedWith(compareByDescending<Item> { dateKey(addedDate(m, it)) ?: 0 }.thenByDescending { it.linha })
}

@Composable
fun ItemRow(m: AppModel, i: Item, extra: String? = null, selecionado: Boolean? = null, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            // modo de seleção (recebimento em lote): caixa de marcar antes da capa
            if (selecionado != null) androidx.compose.material3.Checkbox(checked = selecionado, onCheckedChange = { onClick() })
            Cover(m.coverFor(i), cn(i.console), Modifier.width(52.dp), title = i.nome)
            Column(Modifier.weight(1f)) {
                Text(i.nome, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Hint(listOf(cn(i.console), i.regiao, if (i.lista == Lista.PROCURADO) cn(i.aba) else "", if (i.lista == Lista.COMPRADO) tr("comprado {0}", i.data) else "").filter { it.isNotBlank() }.joinToString(" · "))
                if (i.lista == Lista.PROCURADO && i.info.isNotBlank()) Hint(i.info)
                extra?.let { Hint(it) }
            }
        }
    }
}

/** Ficha do jogo: capa, dados da planilha e ações. */
@Composable
fun DetailScreen(m: AppModel, item0: Item, onBack: () -> Unit) {
    val st by m.repo.state.collectAsState()
    // depois de atualizar, acha a mesma linha de novo (pode ter mudado de posição)
    val item = remember(st) { st.items.firstOrNull { it.id == item0.id && it.chave == item0.chave } ?: st.items.firstOrNull { it.lista == item0.lista && it.chave == item0.chave } ?: item0 }
    @Suppress("UNUSED_VARIABLE") val pv = m.photosVersion
    var dialog by remember { mutableStateOf<String?>(null) }
    var zoom by remember { mutableStateOf<Any?>(null) }
    val repoId = m.repo.platformOf(item.console)
    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onBack) { Text(tr("‹ Voltar")) } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { val cv = m.coverFor(item, "capa"); Cover(cv, cn(item.console), Modifier.fillMaxWidth().clickable(enabled = cv != null) { zoom = cv }, title = item.nome); TextButton(onClick = { dialog = "capa" }) { Text(tr("Trocar capa")) } }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { val md = m.coverFor(item, "midia"); Cover(md, tr("Foto do cartucho/disco"), Modifier.fillMaxWidth().clickable(enabled = md != null) { zoom = md }); TextButton(onClick = { dialog = "midia" }) { Text(tr("Foto da mídia")) } }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.nome, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Hint(tr("{0} · aba {1} · linha {2}", tr(item.lista.titulo), cn(item.aba), item.linha))
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val consoleCol = st.config?.colecao?.console ?: -1
                    if (item.lista == Lista.COLECAO) item.raw.forEachIndexed { k, v -> if (v.isNotBlank()) Row { Text(m.colName(k) + ": ", fontWeight = FontWeight.SemiBold); Text(if (k == consoleCol) cn(v) else v) } }
                    else {
                        listOf(tr("Console") to cn(item.console), tr("Região") to item.regiao, tr("Status") to item.status, tr("Observação") to item.info.ifBlank { item.obs }, tr("Data da compra") to item.data)
                            .filter { it.second.isNotBlank() }.forEach { (k, v) -> Row { Text("$k: ", fontWeight = FontWeight.SemiBold); Text(v) } }
                    }
                }
            }
        }
        item {
            Chips {
                when (item.lista) {
                    Lista.COLECAO -> {
                        Button(onClick = { dialog = "editar" }) { Text(tr("Editar dados")) }
                        OutlinedButton(onClick = { dialog = "comprei" }) { Text(tr("Comprei outra cópia")) }
                    }
                    Lista.PROCURADO -> Button(onClick = { dialog = "comprei" }) { Text(tr("Comprei")) }
                    Lista.COMPRADO -> Button(onClick = { dialog = "recebi" }) { Text(tr("Recebi")) }
                }
                // excluir o jogo da lista: botão vermelho, sempre com aviso antes de apagar
                Button(onClick = { dialog = "excluir" }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) {
                    Icon(Icons.Default.Delete, null, Modifier.padding(end = 6.dp)); Text(tr("Excluir"))
                }
            }
        }
        item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { PriceBox(m, item.nome, item.console, repoId, key = item.chave) } }
        item { Spacer8() }
    }
    when (dialog) {
        "editar" -> EditDialog(m, item) { dialog = null }
        "comprei" -> BuyDialog(m, item.console, item.nome, if (item.lista == Lista.PROCURADO) item else null) { dialog = null }
        "recebi" -> ReceiveDialog(m, item) { dialog = null }
        "excluir" -> DeleteDialog(m, item, onClose = { dialog = null }, onDeleted = onBack)
        "capa", "midia" -> CoverDialog(m, item, dialog!!) { dialog = null }
    }
    zoom?.let { ImageViewer(it, item.nome) { zoom = null } }
}

/** Trocar a capa: sugestões do catálogo por semelhança de nome, busca livre, ou uma foto sua. */
@Composable
fun CoverDialog(m: AppModel, item: Item, tipo: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf(item.nome) }
    val repoId = m.repo.platformOf(item.console)
    val sug = remember(q, m.catalog) { m.catalog?.let { c -> c.search(q, listOfNotNull(repoId.ifEmpty { null }), limit = 12, minScore = 0.5).mapNotNull { r -> c.coverUrl(r.repo, r.nomeAcervo)?.let { r.nomeAcervo to it } } } ?: emptyList() }
    fun keep(src: File) {
        val f = File(m.photoDir(), "${tipo}-${System.currentTimeMillis()}.jpg"); src.copyTo(f, overwrite = true)
        m.photo(item.chave, tipo)?.delete(); m.setPhoto(item.chave, tipo, f); onClose()
    }
    val camera = rememberTakePicture { keep(it) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val tmp = File(File(ctx.cacheDir, "fotos").apply { mkdirs() }, "g-${System.currentTimeMillis()}.jpg")
            withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { i.copyTo(it) } } }
            keep(tmp)
        }
    }
    // recortador de documentos do Android (melhoria 19): acha as bordas da caixa, endireita e corta o fundo
    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val uri = runCatching { com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult.fromActivityResultIntent(res.data)?.pages?.firstOrNull()?.imageUri }.getOrNull()
        if (res.resultCode == android.app.Activity.RESULT_OK && uri != null) scope.launch {
            val tmp = File(File(ctx.cacheDir, "fotos").apply { mkdirs() }, "r-${System.currentTimeMillis()}.jpg")
            val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { i.copyTo(it) } } }.isSuccess }
            if (ok && tmp.length() > 0) keep(tmp)
        }
    }
    fun scan() = runCatching {
        val act = generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull() ?: return
        val opts = com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.Builder().setGalleryImportAllowed(true).setPageLimit(1)
            .setResultFormats(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_BASE).build()
        com.google.mlkit.vision.documentscanner.GmsDocumentScanning.getClient(opts).getStartScanIntent(act)
            .addOnSuccessListener { runCatching { scanLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(it).build()) } }
            .addOnFailureListener { m.message = tr("O recorte automático não está disponível neste celular. Use Fotografar.") }
    }.let { }
    ConfirmDialog(if (tipo == "capa") tr("Escolher a capa") else tr("Foto da mídia"), tr("Fechar"), onClose, onConfirm = onClose) {
        Button(onClick = { scan() }, modifier = Modifier.fillMaxWidth()) { Text(tr("Fotografar com recorte automático")) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { val f = File(File(ctx.cacheDir, "fotos").apply { mkdirs() }, "c-${System.currentTimeMillis()}.jpg"); camera(f) }) { Text(tr("Fotografar")) }
            OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(tr("Galeria")) }
        }
        Hint(tr("Fotos suas ficam só neste aparelho."))
        if (tipo == "capa") {
            HorizontalDivider()
            OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text(tr("Buscar capas pelo nome")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (sug.isEmpty()) Hint(tr("Nenhuma capa parecida no catálogo") + (if (repoId.isEmpty()) tr(" (console {0} sem acervo associado).", cn(item.console)) else "."))
            sug.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (nome, url) ->
                        Column(Modifier.weight(1f).clickable {
                            onClose(); m.photo(item.chave, "capa")?.let { it.delete(); m.setPhoto(item.chave, "capa", null) }
                            m.run { m.repo.setCapa(item.chave, "capa", url, nome); m.message = tr("Capa trocada para todos que usam a planilha.") }
                        }) { Cover(url, "", Modifier.fillMaxWidth()); Text(nome, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                    repeat(3 - row.size) { Column(Modifier.weight(1f)) {} }
                }
            }
            // outras fontes: Wikipédia, PriceCharting, VGDB, Tec Toy, TheGamesDB (melhoria 18)
            var more by remember(q) { mutableStateOf<List<io.github.vprodc83.gamecatalog.core.CoverSources.Hit>?>(null) }
            var asked by remember(q) { mutableStateOf(false) }
            if (!asked) TextButton(onClick = { asked = true }) { Text(tr("Procurar também na internet")) }
            else {
                androidx.compose.runtime.LaunchedEffect(q) { more = m.resolver.suggestions(item.copy(nome = q)).filter { it.fonte != "libretro" } }
                val mm = more
                if (mm == null) Hint(tr("Procurando em todas as fontes…"))
                else if (mm.none { it.tipo == "capa" }) Hint(tr("Nenhuma outra fonte tem capa para este nome."))
                else SuggestionGrid(mm, item.console) { h ->
                    onClose(); m.photo(item.chave, "capa")?.let { it.delete(); m.setPhoto(item.chave, "capa", null) }
                    m.run { m.repo.setCapa(item.chave, "capa", h.url, h.fonte + ": " + h.titulo); m.message = tr("Capa trocada para todos que usam a planilha.") }
                }
            }
            HorizontalDivider()
        }
        AssistChip(onClick = {
            onClose(); m.photo(item.chave, tipo)?.let { it.delete(); m.setPhoto(item.chave, tipo, null) }
            if (m.repo.state.value.capas[item.chave]?.get(tipo) != null) m.run { m.repo.setCapa(item.chave, tipo, "", "") }
        }, label = { Text(if (tipo == "capa") tr("Voltar à capa automática") else tr("Remover a foto")) })
    }
}

/** Imagem em tela cheia: pinça para aproximar, arrastar para mover, dois toques para aproximar/voltar. */
@Composable
fun ImageViewer(model: Any, title: String, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableStateOf(1f) }
        var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
            coil3.compose.AsyncImage(model = model, contentDescription = title, contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; offset = androidx.compose.ui.geometry.Offset.Zero } else scale = 2.5f }) }
                    .pointerInput(Unit) { detectTransformGestures { _, pan, zoomBy, _ -> scale = (scale * zoomBy).coerceIn(1f, 6f); offset = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan } }
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y))
            androidx.compose.material3.FilledTonalButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp)) { Text(tr("‹ Voltar")) }
            Text(tr("Pinça para aproximar · dois toques para ampliar"), color = androidx.compose.ui.graphics.Color.White.copy(alpha = .7f), style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp))
        }
    }
}
