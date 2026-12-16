package io.github.vprodc83.gamecatalog

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import io.github.vprodc83.gamecatalog.ui.tr
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.LayoutDirection
import io.github.vprodc83.gamecatalog.data.Config
import io.github.vprodc83.gamecatalog.data.Lista
import io.github.vprodc83.gamecatalog.google.GoogleAuth
import io.github.vprodc83.gamecatalog.ui.AppModel
import io.github.vprodc83.gamecatalog.ui.DetailScreen
import io.github.vprodc83.gamecatalog.ui.I18n
import io.github.vprodc83.gamecatalog.ui.IdentifyScreen
import io.github.vprodc83.gamecatalog.ui.ListScreen
import io.github.vprodc83.gamecatalog.ui.SettingsScreen
import io.github.vprodc83.gamecatalog.ui.SplashScreen
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RConfig
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Desenha as telas principais (com uma planilha de exemplo) e salva imagens para conferência. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RConfig(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val out = File("build/screens").apply { mkdirs() }

    private fun seed(extra: Int = 0, maisCompras: Boolean = false): AppModel {
        val ctx = rule.activity
        val cfg = Config.build(Config.Colecao("GAMES", 0, 1, 2, 3), listOf(Config.Procurado("SFC", 0, 1, -1, "SFC", -1)), "BUYING", null)
        File(ctx.filesDir, "ajustes.json").writeText(JSONObject().put("sheetId", "teste").toString())
        val games = listOf(listOf("CONSOLE", "NOME", "EU/USA/BR/JAP/ASIA", "CIB"), listOf("SNES", "Super Mario World", "USA", "SIM"),
            listOf("SFC", "Rockman X", "JAP", ""), listOf("MD", "Sonic the Hedgehog", "BR", "SIM")) +
            (1..extra).map { listOf("SNES", "Jogo de teste %02d".format(it), "USA", "") }
        val sfc = listOf(listOf("NOME", "STATUS"), listOf("Final Fantasy VI", ""), listOf("Seiken Densetsu 3", "COMPRADO"), listOf("Rockman X", "COMPRADO"))
        val buy = listOf(listOf("DATA", "CONSOLE", "NOME", "REGIAO", "LISTA", "STATUS", "RECEBIDO_EM", "OBS"), listOf("01/11/2026", "N64", "Zelda Ocarina of Time", "USA", "", "COMPRADO", "", "OLX")) +
            (if (maisCompras) listOf(listOf("02/11/2026", "SFC", "Gradius III", "JP", "SFC", "COMPRADO", "", ""), listOf("03/11/2026", "FAMICOM", "Argus", "JP", "FC", "COMPRADO", "", "")) else emptyList())
        val vals = JSONArray(listOf(games, sfc, buy).map { t -> JSONArray(t.map { JSONArray(it) }) })
        File(ctx.filesDir, "planilha-cache.json").writeText(JSONObject().put("sheetId", "teste").put("title", "JOGOS").put("config", cfg.toString()).put("em", 0L).put("vals", vals)
            .put("dropdowns", JSONObject().put("GAMES", JSONObject().put("0", JSONArray(listOf("FAMICOM", "MD", "SFC", "SNES"))).put("2", JSONArray(listOf("US", "BR", "JP"))))).toString())
        I18n.init(ctx)
        return AppModel(ctx, GoogleAuth(ctx))
    }

    private fun shot(name: String, rtl: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                io.github.vprodc83.gamecatalog.ui.TemaDoApp(false) { Surface(Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color.Transparent) { Box(Modifier.fillMaxSize()) { content() } } }
            }
        }
        rule.mainClock.advanceTimeBy(7000)
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Captura a tela como está agora (sem trocar o conteúdo). */
    private fun shot2(name: String) {
        rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun telas() {
        val m = seed()
        assertTrue(m.repo.state.value.items.isNotEmpty())
        // a cada setContent a composição anterior é substituída; uma tela por teste deixa as imagens independentes
        shot("1-colecao") { ListScreen(m, Lista.COLECAO) {} }
    }

    // os visuais retrô (Ajustes → Visual do app)
    private fun noVisual(v: io.github.vprodc83.gamecatalog.ui.Visual, bloco: () -> Unit) {
        io.github.vprodc83.gamecatalog.ui.VisualAtual.visual = v
        try { bloco() } finally { io.github.vprodc83.gamecatalog.ui.VisualAtual.visual = io.github.vprodc83.gamecatalog.ui.Visual.ATUAL }
    }
    @Test fun console16Colecao() { val m = seed(); noVisual(io.github.vprodc83.gamecatalog.ui.Visual.CONSOLE) { shot("8a-console16-colecao") { ListScreen(m, Lista.COLECAO) {} } } }
    @Test fun console16Ajustes() { val m = seed(); noVisual(io.github.vprodc83.gamecatalog.ui.Visual.CONSOLE) { shot("8b-console16-ajustes") { SettingsScreen(m, {}, {}, {}) } } }
    @Test fun crtColecao() { val m = seed(); noVisual(io.github.vprodc83.gamecatalog.ui.Visual.CRT) { shot("9a-crt-colecao") { ListScreen(m, Lista.COLECAO) {} } } }
    @Test fun crtFicha() { val m = seed(); noVisual(io.github.vprodc83.gamecatalog.ui.Visual.CRT) { shot("9b-crt-ficha") { DetailScreen(m, m.repo.state.value.of(Lista.COLECAO)[1]) {} } } }
    @Test fun revistaColecao() { val m = seed(); noVisual(io.github.vprodc83.gamecatalog.ui.Visual.REVISTA) { shot("10a-revista-colecao") { ListScreen(m, Lista.COLECAO) {} } } }
    @Test fun revistaAjustes() { val m = seed(); noVisual(io.github.vprodc83.gamecatalog.ui.Visual.REVISTA) { shot("10b-revista-ajustes") { SettingsScreen(m, {}, {}, {}) } } }

    /** Melhoria 28: abrir um jogo e voltar mantém a lista na mesma posição. */
    @Test fun listaMantemPosicao() {
        val m = seed(40)
        var aberto by androidx.compose.runtime.mutableStateOf<io.github.vprodc83.gamecatalog.data.Item?>(null)
        rule.setContent {
            io.github.vprodc83.gamecatalog.ui.TemaDoApp(false) {
                val h = androidx.compose.runtime.saveable.rememberSaveableStateHolder(); val o = aberto
                if (o != null) DetailScreen(m, o) { aberto = null }
                else h.SaveableStateProvider("lista-COLECAO") { ListScreen(m, Lista.COLECAO) { aberto = it } }
            }
        }
        rule.onNode(androidx.compose.ui.test.hasScrollToIndexAction()).performScrollToIndex(30)
        rule.waitForIdle()
        fun visiveis() = rule.onAllNodes(androidx.compose.ui.test.hasText("Jogo de teste", substring = true)).fetchSemanticsNodes()
            .mapNotNull { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.joinToString { t -> t.text } }.sorted()
        val antes = visiveis()
        assertTrue("rolou: $antes", antes.isNotEmpty())
        rule.runOnIdle { aberto = m.repo.state.value.of(Lista.COLECAO).first() }
        rule.waitForIdle()
        rule.runOnIdle { aberto = null }
        rule.waitForIdle()
        org.junit.Assert.assertEquals(antes, visiveis())
    }

    /** Melhoria 29: texto copiado para o WhatsApp respeita filtro e ordem. */
    @Test fun copiarLista() {
        val m = seed()
        val col = m.repo.state.value.of(Lista.COLECAO)
        val porConsole = io.github.vprodc83.gamecatalog.ui.textoParaCopiar(m, Lista.COLECAO, io.github.vprodc83.gamecatalog.ui.sortItems(m, col, "console"), "", "", "console")
        println(porConsole)
        assertTrue(porConsole, porConsole.startsWith("*" + io.github.vprodc83.gamecatalog.ui.tr(Lista.COLECAO.titulo) + "* — " + io.github.vprodc83.gamecatalog.ui.tr("{0} jogo(s)", 3)))
        assertTrue(porConsole, porConsole.contains("• Super Mario World (USA · CIB)") || porConsole.contains("• Super Mario World (USA)"))
        assertTrue(porConsole, porConsole.indexOf("Sonic") < porConsole.indexOf("Rockman") && porConsole.indexOf("Rockman") < porConsole.indexOf("Mario"))
        val snes = col.filter { it.console == "SNES" }
        val filtrado = io.github.vprodc83.gamecatalog.ui.textoParaCopiar(m, Lista.COLECAO, snes, "", "SNES", "az")
        println(filtrado)
        assertTrue(filtrado, filtrado.contains("_" + io.github.vprodc83.gamecatalog.ui.tr("Console: {0}", "").trim()) && !filtrado.contains("Sonic") && filtrado.lines().last().startsWith("• Super Mario World ("))
    }

    /** Excluir em qualquer lista: botão vermelho na ficha e aviso antes de apagar. */
    @Test fun excluirEmTodasAsListas() {
        val m = seed()
        val alvo = m.repo.state.value.of(Lista.COMPRADO).first()
        rule.setContent { io.github.vprodc83.gamecatalog.ui.TemaDoApp(false) { DetailScreen(m, alvo) {} } }
        val excluir = io.github.vprodc83.gamecatalog.ui.tr("Excluir")
        rule.onNode(androidx.compose.ui.test.hasText(excluir) and androidx.compose.ui.test.hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithText(io.github.vprodc83.gamecatalog.ui.tr("Excluir {0}?", alvo.nome)).assertExists()
        rule.onNodeWithText(io.github.vprodc83.gamecatalog.ui.tr("Sim, excluir da planilha")).assertExists()
        rule.onNodeWithText(io.github.vprodc83.gamecatalog.ui.tr("Atenção: a linha {0} da aba {1} será apagada da planilha, para todas as pessoas que usam ela. Isso não pode ser desfeito pelo app.", alvo.linha, io.github.vprodc83.gamecatalog.ui.cn(alvo.aba))).assertExists()
    }

    /** Melhoria 31: Compras com "Todos recebidos" e seleção por caixas de marcar. */
    @Test fun receberEmLote() {
        val m = seed(maisCompras = true)
        shot("compras_lote") { ListScreen(m, Lista.COMPRADO) {} }
        rule.onNodeWithText(tr("Todos recebidos ({0})", 3)).assertExists()
        rule.onNodeWithText(tr("Selecionar")).performClick()
        rule.onNodeWithText(tr("Apenas os selecionados recebidos ({0})", 0)).assertIsNotEnabled()
        rule.onNodeWithText("Gradius III").performClick()
        rule.onNodeWithText("Argus").performClick()
        rule.waitForIdle()
        shot2("compras_lote_selecao")
        rule.onNodeWithText(tr("Apenas os selecionados recebidos ({0})", 2)).assertIsEnabled().performClick()
        rule.onNodeWithText(tr("Marcar {0} jogo(s) como recebidos?", 2)).assertExists()
        rule.onAllNodesWithText("Zelda", substring = true).assertCountEquals(1)   // só o card da lista; o diálogo lista apenas os 2 marcados
        shot2("compras_lote_dialogo")
    }

    /** Adicionar jogo direto nos procurados: botão na lista e aviso de jogo já na aba. */
    @Test fun adicionarNosProcurados() {
        val m = seed()
        shot("procurados_adicionar") { ListScreen(m, Lista.PROCURADO) {} }
        rule.onNodeWithText(tr("Adicionar jogo")).assertIsEnabled()
        val st = m.repo.state.value
        // em aberto, já comprado (some da lista, mas conta), outra aba e nome novo
        org.junit.Assert.assertEquals("Final Fantasy VI", io.github.vprodc83.gamecatalog.ui.procuradoRepetido(st, "SFC", "final fantasy vi")?.nome)
        org.junit.Assert.assertEquals("COMPRADO", io.github.vprodc83.gamecatalog.ui.procuradoRepetido(st, "SFC", "Seiken Densetsu 3")?.status)
        org.junit.Assert.assertNull(io.github.vprodc83.gamecatalog.ui.procuradoRepetido(st, "FC", "Final Fantasy VI"))
        org.junit.Assert.assertNull(io.github.vprodc83.gamecatalog.ui.procuradoRepetido(st, "SFC", "Axelay"))
    }

    @Test fun ficha() { val m = seed(); shot("2-ficha") { DetailScreen(m, m.repo.state.value.of(Lista.COLECAO)[1]) {} } }
    @Test fun identificar() { val m = seed(); shot("3-identificar") { IdentifyScreen(m) {} } }
    @Test fun ajustes() { val m = seed(); shot("4-ajustes") { SettingsScreen(m, {}, {}, {}) } }
    @Test fun abertura() { seed(); rule.mainClock.autoAdvance = false; shot("5-abertura") { SplashScreen("0.6.0") {} } }
    @Test fun hebraico() { val m = seed(); I18n.set("he-IL"); shot("6-colecao-hebraico", rtl = true) { ListScreen(m, Lista.COLECAO) {} }; I18n.set("pt-BR") }
    @Test fun varredura() {
        val m = seed()
        val miss = io.github.vprodc83.gamecatalog.ui.findMissing(m)
        // Seiken Densetsu 3 (COMPRADO em SFC) falta em GAMES; Rockman X já está lá; o recebido "Zelda" ainda não foi recebido (pendente em BUYING, não entra)
        org.junit.Assert.assertEquals(listOf("Seiken Densetsu 3"), miss.map { it.origem.nome })
        org.junit.Assert.assertEquals("SFC", miss[0].row[0])
        org.junit.Assert.assertEquals("JP", m.repo.snap("GAMES", 2, "JAP"))
    }
    @Test fun japones() { val m = seed(); I18n.set("ja-JP"); shot("7-ajustes-japones") { SettingsScreen(m, {}, {}, {}) }; I18n.set("pt-BR") }
}
