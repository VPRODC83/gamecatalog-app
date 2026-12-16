package io.github.vprodc83.gamecatalog.ui

import io.github.vprodc83.gamecatalog.core.Text
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.vprodc83.gamecatalog.core.Prices
import io.github.vprodc83.gamecatalog.core.Regions
import io.github.vprodc83.gamecatalog.data.Item
import io.github.vprodc83.gamecatalog.data.Lista
import io.github.vprodc83.gamecatalog.data.Repo
import io.github.vprodc83.gamecatalog.google.Sheets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Campo de uma coluna da planilha: se a coluna é uma lista suspensa na tabela, mostra um menu com
 * exatamente as mesmas opções; senão, um campo de texto. Um valor antigo fora da lista continua visível.
 */
@Composable
fun ColField(m: AppModel, tab: String, col: Int, label: String, value: String, onChange: (String) -> Unit) {
    val opts = m.repo.options(tab, col)
    if (opts == null) { Field(label, value, onChange); return }
    val list = buildList {
        add("" to tr("(vazio)"))
        opts.filter { it.isNotBlank() }.forEach { add(it to cn(it)) }
        if (value.isNotBlank() && opts.none { it == value }) add(value to tr("{0} (fora da lista)", value))
    }
    Picker(label, value, list) { onChange(it) }
}

/** Console: menu da tabela da coleção, quando a coluna é lista suspensa; senão, texto com sugestões. */
@Composable
fun ConsoleField(m: AppModel, value: String, onChange: (String) -> Unit) {
    val c = m.repo.state.value.config?.colecao
    if (c != null && m.repo.options(c.aba, c.console) != null) {
        ColField(m, c.aba, c.console, tr("Console"), value, onChange); return
    }
    OutlinedTextField(value = value, onValueChange = { onChange(it.uppercase()) }, label = { Text(tr("Console")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        supportingText = if (cn(value) != value) ({ Text(cn(value)) }) else null)
    val sug = m.repo.state.value.consoles.filter { it != value && (value.isBlank() || it.contains(value, true)) }.take(8)
    if (sug.isNotEmpty()) Chips { sug.forEach { AssistChip(onClick = { onChange(it) }, label = { Text(cn(it)) }) } }
}

/** Região: menu da tabela da coleção, quando houver. */
@Composable
fun RegionField(m: AppModel, label: String, value: String, onChange: (String) -> Unit) {
    val c = m.repo.state.value.config?.colecao
    if (c != null && c.regiao >= 0) ColField(m, c.aba, c.regiao, label, value, onChange)
    else Field(label, value, onChange)
}

/** Valor inicial já ajustado às opções da coleção (ex.: FC → FAMICOM, USA → US). */
fun snapConsole(m: AppModel, v: String) = m.repo.state.value.config?.colecao?.let { m.repo.snap(it.aba, it.console, v) } ?: v
fun snapRegion(m: AppModel, v: String): String {
    val c = m.repo.state.value.config?.colecao ?: return v
    if (c.regiao < 0 || v.isBlank()) return v
    // mesma região escrita de outro jeito (JP → JAP, USA → US, Brazil → BR…)
    val g = Regions.group(v)
    m.repo.options(c.aba, c.regiao)?.firstOrNull { g.isNotEmpty() && Regions.group(it) == g }?.let { return it }
    return m.repo.snap(c.aba, c.regiao, v)
}

/** "JAP (linha 12), US (linha 40)": as versões que você já tem. */
fun versoes(list: List<Item>): String = list.joinToString(", ") {
    val c = io.github.vprodc83.gamecatalog.data.Condicao.de(it)
    tr("{0} (linha {1})", listOf(it.regiao.ifBlank { tr("sem região") }, io.github.vprodc83.gamecatalog.data.Condicao.rotulo(c)).filter { x -> x.isNotBlank() }.joinToString(" · "), it.linha)
}

/** Condição do exemplar: CIB ou Loose, as duas opções lado a lado (tocar de novo desmarca). */
@Composable
fun CondicaoField(valor: String, onChange: (String) -> Unit) {
    val C = io.github.vprodc83.gamecatalog.data.Condicao
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tr("Condição"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.FilterChip(selected = valor == C.CIB, onClick = { onChange(if (valor == C.CIB) "" else C.CIB) },
                label = { Text(tr("CIB (completo)")) }, modifier = Modifier.heightIn(min = 44.dp))
            androidx.compose.material3.FilterChip(selected = valor == C.LOOSE, onClick = { onChange(if (valor == C.LOOSE) "" else C.LOOSE) },
                label = { Text(tr("Loose (só a mídia)")) }, modifier = Modifier.heightIn(min = 44.dp))
        }
    }
}

/**
 * Aviso de versão: você já tem o jogo? Em qual região? A nova linha seria outra versão ou uma segunda cópia
 * da mesma? Nada é bloqueado: o mesmo jogo pode ser registrado em nacionalidades diferentes.
 */
@Composable
fun VersionNotice(m: AppModel, have: List<Item>, regiao: String, cond: String = "") {
    if (have.isEmpty()) return
    val C = io.github.vprodc83.gamecatalog.data.Condicao
    val temRegiao = (m.repo.state.value.config?.colecao?.regiao ?: -1) >= 0
    val txt = tr("Você já possui esse jogo em versão {0}.", versoes(have))
    val mesma = have.filter { Regions.same(it.regiao, regiao) }
    val pequeno = MaterialTheme.typography.bodySmall
    when {
        regiao.isBlank() && temRegiao -> Text(txt + " " + tr("Escolha a região para registrar outra versão."), color = Warn, style = pequeno)
        mesma.isEmpty() -> Text(txt + " " + tr("Esta entra como outra versão."), color = Info, style = pequeno)
        // mesma versão: loose → CIB é upgrade (o loose costuma ser substituído)
        cond == C.CIB && mesma.any { C.de(it) == C.LOOSE } && mesma.none { C.de(it) == C.CIB } -> Text(tr("Você já tem este jogo loose ({0}); este seria um upgrade para CIB.", versoes(mesma)), color = Info, style = pequeno)
        cond == C.LOOSE && mesma.any { C.de(it) == C.CIB } -> Text(tr("Você já tem este jogo CIB ({0}); este loose seria uma cópia a mais.", versoes(mesma)), color = Warn, style = pequeno)
        else -> Text(txt + " " + tr("Esta seria uma segunda cópia da mesma versão."), color = MaterialTheme.colorScheme.error, style = pequeno)
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) =
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())

/** Diálogo padrão: o botão de confirmar só grava depois que você conferiu o que vai mudar. */
@Composable
fun ConfirmDialog(title: String, confirm: String, onClose: () -> Unit, enabled: Boolean = true, perigo: Boolean = false, onConfirm: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title) },
        text = { Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() } },
        // ação que apaga: botão vermelho
        confirmButton = { if (perigo) Button(onClick = onConfirm, enabled = enabled, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) { Text(confirm) }
            else TextButton(onClick = onConfirm, enabled = enabled) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancelar")) } })
}

@Composable
fun BuyDialog(m: AppModel, console0: String, nome0: String, want: Item?, regiao0: String = "", onClose: () -> Unit) {
    var console by remember { mutableStateOf(snapConsole(m, console0)) }; var nome by remember { mutableStateOf(nome0) }
    var regiao by remember { mutableStateOf(snapRegion(m, want?.regiao?.ifBlank { null } ?: regiao0)) }; var obs by remember { mutableStateOf("") }
    var cond by remember { mutableStateOf("") }; var criar by remember { mutableStateOf(true) }
    val cfg = m.repo.state.value.config
    val temColunas = m.repo.buyHasCondicao()
    val have = remember(nome, console) { m.repo.find(nome, console.ifBlank { null }).filter { it.item.lista == Lista.COLECAO }.map { it.item } }
    ConfirmDialog(tr("Comprei"), tr("Anotar na planilha"), onClose, enabled = nome.isNotBlank(), onConfirm = {
        onClose(); m.run {
            // se não der para criar as colunas, a compra é anotada assim mesmo (a condição vai na observação)
            val falhaColunas = if (cond.isNotBlank() && !temColunas && criar) runCatching { m.repo.createBuyCondicao() }.exceptionOrNull() else null
            // sem as colunas (e sem criar), a condição vai na observação
            val obs2 = if (cond.isNotBlank() && !m.repo.buyHasCondicao()) listOf(obs, io.github.vprodc83.gamecatalog.data.Condicao.rotulo(cond).uppercase()).filter { it.isNotBlank() }.joinToString(" · ") else obs
            val w = m.repo.buy(console, nome.trim(), regiao, obs2, want, cond); m.repo.refresh()
            m.message = listOfNotNull(w ?: tr("Anotado em {0}. Quando chegar, toque em Recebi.", cfg?.compras),
                falhaColunas?.let { tr("Não consegui criar as colunas CIB? e LOOSE? ({0}); a condição foi na observação.", it.message ?: "") }).joinToString(" ")
        }
    }) {
        ConsoleField(m, console) { console = it }
        Field(tr("Nome"), nome) { nome = it }
        RegionField(m, tr("Região (versão)"), regiao) { regiao = it }
        CondicaoField(cond) { cond = it }
        if (cond.isNotBlank() && !temColunas) androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(checked = criar, onCheckedChange = { criar = it })
            Text(tr("Criar as colunas CIB? e LOOSE? na aba {0} (colunas I e J) para guardar a condição", cfg?.compras ?: "COMPRAS"), style = MaterialTheme.typography.bodySmall)
        }
        VersionNotice(m, have, regiao, cond)
        Field(tr("Observação (onde, preço…)"), obs) { obs = it }
        Hint(tr("Vai para a aba {0} como uma linha nova.", cfg?.compras ?: "COMPRAS") + if (want != null) tr(" Na aba {0}, a linha {1} será marcada COMPRADO.", cn(want.aba), want.linha) else "")
    }
}

/**
 * Jogo novo na coleção: primeiro Console, Nome e Região (a versão), depois as outras colunas de GAMES em
 * "Detalhes", com os menus da tabela e o nome de cada coluna; confere antes de gravar.
 * O mesmo jogo pode entrar de novo em outra região: o aviso diz o que você já tem.
 */
@Composable
fun AddCollectionDialog(m: AppModel, console0: String, nome0: String, regiao0: String = "", cond0: String = "", onClose: () -> Unit) {
    val c = m.repo.state.value.config?.colecao ?: return
    val vals = remember { mutableStateListOf<String>().apply { addAll(m.repo.emptyCollectionRow(console0, nome0, snapRegion(m, regiao0), cond0)) } }
    val head = m.repo.state.value.head
    val ci = io.github.vprodc83.gamecatalog.data.Condicao.colunaCib(head); val li = io.github.vprodc83.gamecatalog.data.Condicao.colunaLoose(head)
    val cond = when { ci in vals.indices && io.github.vprodc83.gamecatalog.data.Condicao.marcado(vals[ci]) -> io.github.vprodc83.gamecatalog.data.Condicao.CIB
        li in vals.indices && io.github.vprodc83.gamecatalog.data.Condicao.marcado(vals[li]) -> io.github.vprodc83.gamecatalog.data.Condicao.LOOSE; else -> "" }
    var review by remember { mutableStateOf(false) }
    val have = remember(vals[c.nome], vals[c.console]) { m.repo.find(vals[c.nome], vals[c.console].ifBlank { null }).filter { it.item.lista == Lista.COLECAO }.map { it.item } }
    val principais = listOfNotNull(c.console, c.nome, c.regiao.takeIf { it >= 0 })
    val detalhes = vals.indices.filter { it !in principais && it != ci && it != li }
    fun label(i: Int) = m.colName(i).ifBlank { tr("Coluna {0}", Sheets.col(i)) }
    if (!review) ConfirmDialog(tr("Novo jogo na coleção"), tr("Revisar"), onClose, enabled = vals[c.nome].isNotBlank() && vals[c.console].isNotBlank(), onConfirm = { review = true }) {
        ConsoleField(m, vals[c.console]) { vals[c.console] = it }
        ColField(m, c.aba, c.nome, tr("Nome"), vals[c.nome]) { vals[c.nome] = it }
        if (c.regiao >= 0) ColField(m, c.aba, c.regiao, tr("Região (versão)"), vals[c.regiao]) { vals[c.regiao] = it }
        if (ci >= 0 || li >= 0) CondicaoField(cond) { m.repo.setCondicao(vals, it) }
        VersionNotice(m, have, if (c.regiao >= 0) vals[c.regiao] else "", cond)
        if (detalhes.isNotEmpty()) {
            SectionTitle(tr("Detalhes"))
            detalhes.forEach { i -> ColField(m, c.aba, i, label(i), vals[i]) { vals[i] = it } }
        }
    } else ConfirmDialog(tr("Incluir em {0}?", c.aba), tr("Incluir linha"), { review = false }, onConfirm = {
        onClose(); val v = vals.toList()
        m.run { m.repo.addToCollection(v); m.repo.refresh(); m.message = tr("Incluído na coleção.") }
    }) {
        (principais + listOf(ci, li).filter { it >= 0 } + detalhes).forEach { i -> val v = vals[i]; if (v.isNotBlank()) Text("${label(i)}: ${if (i == c.console) cn(v) else v}") }
        if (have.isNotEmpty()) Hint(tr("Você já possui esse jogo em versão {0}.", versoes(have)))
        Hint(tr("Será uma linha nova no fim da aba {0}. Nenhuma linha existente é alterada.", c.aba))
    }
}

/** O mesmo jogo já na aba de procurados (em aberto ou já COMPRADO), ou null. */
fun procuradoRepetido(st: io.github.vprodc83.gamecatalog.data.Repo.State, aba: String?, nome: String): Item? {
    val n = Text.norm(nome)
    if (n.isBlank() || aba == null) return null
    return (st.items + st.wantedBought).firstOrNull { it.lista == Lista.PROCURADO && it.aba == aba && Text.norm(it.nome) == n }
}

@Composable
fun WantDialog(m: AppModel, console0: String, nome0: String, aba0: String? = null, onClose: () -> Unit) {
    val tabs = m.repo.state.value.config?.procurados ?: emptyList()
    var wi by remember { mutableStateOf((aba0?.let { a -> tabs.indexOfFirst { it.aba == a } } ?: -1).takeIf { it >= 0 }
        ?: tabs.indexOfFirst { it.console.isNotBlank() && m.repo.platformOf(it.console) == m.repo.platformOf(console0) }.coerceAtLeast(0)) }
    var console by remember { mutableStateOf(console0) }; var nome by remember { mutableStateOf(nome0) }; var info by remember { mutableStateOf("") }
    var cond by remember { mutableStateOf("") }
    // aba com console fixo (SFC, PS1…): o console é o da aba
    val consoleEf = tabs.getOrNull(wi)?.let { if (it.consoleCol >= 0) console else it.console.ifBlank { console } } ?: console
    val have = remember(nome, consoleEf) { m.repo.find(nome, consoleEf.ifBlank { null }).filter { it.item.lista == Lista.COLECAO }.map { it.item } }
    // o mesmo jogo já na aba escolhida (em aberto ou já comprado)
    val repetido = remember(nome, wi) { procuradoRepetido(m.repo.state.value, tabs.getOrNull(wi)?.aba, nome) }
    ConfirmDialog(tr("Quero este jogo"), tr("Incluir nos procurados"), onClose, enabled = nome.isNotBlank() && tabs.isNotEmpty(), onConfirm = {
        onClose(); m.run { m.repo.addWanted(console, nome.trim(), wi, info); m.repo.refresh(); m.message = tr("Incluído em {0}.", cn(tabs[wi].aba)) }
    }) {
        Picker(tr("Aba de procurados"), wi, tabs.mapIndexed { i, t -> i to cn(t.aba) }) { wi = it }
        if (tabs.getOrNull(wi)?.consoleCol ?: -1 >= 0) ConsoleField(m, console) { console = it }
        Field(tr("Nome"), nome) { nome = it }
        if (tabs.getOrNull(wi)?.info ?: -1 >= 0) Field(tr("Observação"), info) { info = it }
        // a condição desejada não é gravada nos procurados: serve para o aviso (ex.: procurar o CIB de um loose)
        CondicaoField(cond) { cond = it }
        VersionNotice(m, have, "", cond)
        repetido?.let { r -> Text(tr("Já está na lista {0} (linha {1}).", cn(r.aba), r.linha) + if (Text.norm(r.status) == "COMPRADO") " " + tr("Lá ele está marcado COMPRADO.") else "", color = MaterialTheme.colorScheme.error) }
        Hint(tr("Será uma linha nova no fim da aba."))
    }
}

/** Edição de uma linha da coleção: primeiro você muda, depois confere o antes → depois e aceita. */
@Composable
fun EditDialog(m: AppModel, item: Item, onClose: () -> Unit) {
    val head = m.repo.state.value.head
    val vals = remember { mutableStateListOf<String>().apply { addAll(item.raw) } }
    var review by remember { mutableStateOf(false) }
    val diffs = vals.indices.filter { vals[it] != item.raw[it] }
    fun label(i: Int) = "${Sheets.col(i)} · ${m.colName(i)}"
    if (!review) ConfirmDialog(tr("Editar {0}", item.nome), tr("Revisar"), onClose, enabled = diffs.isNotEmpty(), onConfirm = { review = true }) {
        Hint(tr("Aba {0}, linha {1}.", cn(item.aba), item.linha))
        vals.indices.forEach { i -> ColField(m, item.aba, i, label(i), vals[i]) { vals[i] = it } }
    } else ConfirmDialog(tr("Confirmar alteração"), tr("Sim, alterar a planilha"), { review = false }, onConfirm = {
        onClose(); val novos = vals.toList()
        m.run {
            m.message = when (val r = m.repo.editRow(item, novos)) {
                Repo.EditResult.Ok -> tr("Linha {0} alterada.", item.linha)
                Repo.EditResult.Moved -> tr("A linha {0} mudou na planilha desde a leitura (alguém editou?). Nada foi gravado; atualize e tente de novo.", item.linha)
                is Repo.EditResult.Partial -> tr("Parte não foi gravada: {0}. Confira na planilha.", r.wrong.joinToString())
            }
            m.repo.refresh()
        }
    }) {
        Text(tr("Atenção: isto altera uma linha que já existe na planilha (aba {0}, linha {1}).", cn(item.aba), item.linha), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
        diffs.forEach { i ->
            Column { Text(label(i), fontWeight = FontWeight.SemiBold); Text(tr("Antes: ") + item.raw[i].ifEmpty { tr("(vazio)") }); Text(tr("Depois: ") + vals[i].ifEmpty { tr("(vazio)") }, color = MaterialTheme.colorScheme.primary) }
        }
        Hint(tr("Toque em Cancelar para voltar e corrigir."))
    }
}

/** Excluir: aviso claro, mostra a linha inteira e só apaga se ela continuar igual na planilha. */
@Composable
fun DeleteDialog(m: AppModel, item: Item, onClose: () -> Unit, onDeleted: () -> Unit) {
    ConfirmDialog(tr("Excluir {0}?", item.nome), tr("Sim, excluir da planilha"), onClose, perigo = true, onConfirm = {
        onClose()
        m.run {
            when (m.repo.deleteRow(item)) {
                Repo.DeleteResult.Ok -> {
                    m.repo.refresh()
                    if (m.repo.state.value.items.none { it.chave == item.chave }) { for (t in listOf("capa", "midia")) { m.photo(item.chave, t)?.delete(); m.setPhoto(item.chave, t, null) } }
                    m.message = if (item.lista == Lista.COLECAO) tr("{0} foi excluído da coleção.", item.nome) else tr("{0} foi excluído de {1}.", item.nome, tr(item.lista.titulo)); onDeleted()
                }
                Repo.DeleteResult.Moved -> { m.message = tr("A linha {0} mudou na planilha desde a leitura. Nada foi excluído; atualize e confira.", item.linha); m.repo.refresh() }
            }
        }
    }) {
        Text(tr("Atenção: a linha {0} da aba {1} será apagada da planilha, para todas as pessoas que usam ela. Isso não pode ser desfeito pelo app.", item.linha, cn(item.aba)), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
        if (item.lista == Lista.COLECAO) item.raw.forEachIndexed { k, v -> if (v.isNotBlank()) Text("${m.colName(k)}: $v") }
        else {
            val head = if (item.lista == Lista.COMPRADO) m.repo.state.value.buyHead else emptyList()
            item.raw.forEachIndexed { k, v -> if (v.isNotBlank()) Text("${head.getOrNull(k)?.ifBlank { null } ?: tr("Coluna {0}", k + 1)}: $v") }
        }
        // a compra que veio de um procurado: a marcação COMPRADO na aba de procurados fica como está
        if (item.lista == Lista.COMPRADO) m.repo.state.value.wantedBought.firstOrNull { it.chave == item.chave }?.let { w ->
            Hint(tr("O jogo continua marcado como COMPRADO na aba {0} (linha {1}); essa linha não é alterada.", cn(w.aba), w.linha))
        }
        Hint(tr("Se precisar recuperar, use o histórico de versões do Google Sheets (Arquivo → Histórico de versões)."))
    }
}

/** Recebi: confere a linha que vai entrar na coleção e marca RECEBIDO nas compras. */
@Composable
fun ReceiveDialog(m: AppModel, buy: Item, onClose: () -> Unit) {
    val head = m.repo.state.value.head
    val c = m.repo.state.value.config?.colecao ?: return
    val vals = remember { mutableStateListOf<String>().apply { addAll(m.repo.emptyCollectionRow(buy.console, buy.nome, buy.regiao, io.github.vprodc83.gamecatalog.data.Condicao.de(buy))) } }
    ConfirmDialog(tr("Recebi {0}", buy.nome), tr("Pôr na coleção"), onClose, enabled = vals[c.nome].isNotBlank(), onConfirm = {
        onClose(); val v = vals.toList()
        m.run {
            m.message = when (m.repo.receive(buy, v)) {
                Repo.ReceiveResult.Ok -> tr("{0} entrou na coleção.", buy.nome)
                Repo.ReceiveResult.Done -> tr("Essa compra já estava marcada como recebida.")
                Repo.ReceiveResult.Moved -> tr("A lista de compras mudou desde a leitura. Nada foi gravado; atualize e tente de novo.")
            }
            m.repo.refresh()
        }
    }) {
        Hint(tr("Linha nova no fim da aba {0}. Preencha o que quiser:", c.aba))
        vals.indices.forEach { i -> ColField(m, c.aba, i, "${Sheets.col(i)} · ${m.colName(i)}", vals[i]) { vals[i] = it } }
    }
}

/** Recebimento em lote (melhoria 31): confirma a lista e põe todos na coleção de uma vez. */
@Composable
fun ReceiveBatchDialog(m: AppModel, itens: List<Item>, onClose: () -> Unit, onDone: () -> Unit) {
    val c = m.repo.state.value.config?.colecao ?: return
    ConfirmDialog(tr("Marcar {0} jogo(s) como recebidos?", itens.size), tr("Pôr na coleção"), onClose, onConfirm = {
        onClose()
        m.run {
            val r = m.repo.receiveMany(itens)
            m.message = listOfNotNull(
                if (r.ok.isNotEmpty()) tr("{0} jogo(s) entraram na coleção.", r.ok.size) else null,
                if (r.jaRecebidos.isNotEmpty()) tr("{0} já estavam marcados como recebidos.", r.jaRecebidos.size) else null,
                if (r.mudaram.isNotEmpty()) tr("{0} não foram gravados porque a lista de compras mudou desde a leitura; atualize e tente de novo: {1}.", r.mudaram.size, r.mudaram.joinToString(", ") { it.nome }) else null
            ).joinToString(" ")
            onDone()
            m.repo.refresh()
        }
    }) {
        Hint(tr("Cada jogo entra numa linha nova no fim da aba {0}, com console, nome, região, condição e a data de hoje. Nas compras, fica RECEBIDO. Para preencher outros campos, use Recebi em cada jogo.", c.aba))
        itens.forEach { i ->
            val cond = io.github.vprodc83.gamecatalog.data.Condicao.rotulo(io.github.vprodc83.gamecatalog.data.Condicao.de(i))
            Text("• " + i.nome + " (" + listOf(cn(i.console), i.regiao, cond).filter { it.isNotBlank() }.joinToString(" · ") + ")")
        }
    }
}

/** Preços: links das lojas do Brasil e valores do PriceCharting (em dólar e convertidos). */
@Composable
fun PriceBox(m: AppModel, titulo: String, plataforma: String, repo: String, key: String?) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val st by m.repo.state.collectAsState()
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var data by remember(key, st.precos[key ?: ""]) { mutableStateOf(key?.let { st.precos[it] }?.let { runCatching { JSONObject(it) }.getOrNull() }) }
    SectionTitle(tr("Preços"))
    Chips { Prices.links(titulo, plataforma).forEach { l -> AssistChip(onClick = { openUrl(ctx, l.url) }, label = { Text(l.loja) }) } }
    data?.let { d ->
        val dol = d.optDouble("dolar").takeIf { !it.isNaN() }
        fun v(k: String) = d.optDouble(k).takeIf { !it.isNaN() }
        Column {
            Text(tr("Mundo (PriceCharting · {0})", d.optString("produto")), fontWeight = FontWeight.SemiBold)
            listOf("loose" to tr("Só o jogo"), "cib" to tr("Completo"), "novo" to tr("Lacrado")).forEach { (k, t) ->
                v(k)?.let { Text("$t: ${usd(it)}" + (dol?.let { x -> " ≈ ${brl(it * x)}" } ?: "")) }
            }
            Hint(tr("Consultado em {0}", d.optString("data")) + (dol?.let { tr(" · dólar {0}", brl(it)) } ?: ""))
            TextButton(onClick = { openUrl(ctx, d.optString("url")) }) { Text(tr("Ver no PriceCharting")) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled = !loading, onClick = {
            loading = true; err = null
            scope.launch {
                try {
                    val (w, dol) = withContext(Dispatchers.IO) { Prices.world(titulo, repo) to Prices.dollar() }
                    if (w == null) err = tr("Não achei esse jogo no PriceCharting. Use os links das lojas.")
                    else {
                        val o = JSONObject().put("produto", w.produto).put("url", w.url).put("data", Repo.today())
                        w.loose?.let { o.put("loose", it) }; w.cib?.let { o.put("cib", it) }; w.novo?.let { o.put("novo", it) }; dol?.let { o.put("dolar", it) }
                        data = o
                        if (key != null) m.run { m.repo.savePrice(key, o.toString()) }
                    }
                } catch (e: Exception) { err = tr("Sem resposta do PriceCharting agora ({0}).", e.message) } finally { loading = false }
            }
        }) { Text(if (data == null) tr("Consultar valor mundial") else tr("Consultar de novo")) }
        if (loading) CircularProgressIndicator()
    }
    err?.let { Hint(it) }
}
