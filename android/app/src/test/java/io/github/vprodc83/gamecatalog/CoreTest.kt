package io.github.vprodc83.gamecatalog

import io.github.vprodc83.gamecatalog.core.Catalog
import io.github.vprodc83.gamecatalog.core.Identify
import io.github.vprodc83.gamecatalog.core.Platforms
import io.github.vprodc83.gamecatalog.core.Prices
import io.github.vprodc83.gamecatalog.core.Text
import io.github.vprodc83.gamecatalog.data.Xlsx
import io.github.vprodc83.gamecatalog.google.Sheets
import io.github.vprodc83.gamecatalog.ui.Updates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import androidx.compose.ui.graphics.luminance
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class CoreTest {
    companion object {
        lateinit var cat: Catalog
        @BeforeClass @JvmStatic fun load() { cat = File("src/main/assets/catalog.json.gz").inputStream().use { Catalog.load(it) } }
    }

    @Test fun text() {
        assertEquals("MEGADRIVE", Text.norm("Mega Drive"))
        assertEquals("pokemon red", Text.words("Pokémon Red (USA)"))
        assertEquals(1.0, Text.score("Super Mario World", "Super Mario World"), 0.0)
        assertTrue(Text.score("mario wrld", "Super Mario World") > 0.6)
        assertTrue(Text.score("zelda", "Sonic the Hedgehog") < 0.5)
    }

    @Test fun platforms() {
        assertEquals(Platforms.repoOf("SNES"), Platforms.repoOf("SFC"))
        assertTrue(Platforms.repoOf("MD").isNotEmpty())
        assertTrue(Platforms.fromPrintedText("SHVC-MW").isNotEmpty())
    }

    @Test fun catalogSearch() {
        val snes = Platforms.repoOf("SNES")
        val r = cat.search("Super Mario World", listOf(snes), limit = 3)
        assertTrue(r.isNotEmpty()); assertEquals("Super Mario World", r.first().tituloLimpo)
        assertNotNull(cat.coverUrl(r.first().repo, r.first().nomeAcervo))
        val br = cat.search("Sonic the Hedgehog", listOf(Platforms.repoOf("MD")), limit = 1, regiao = "BR").first()
        assertFalse(br.nomeAcervo.contains("Beta"))
    }

    @Test fun identifyTwoCartridges() {
        val blocks = listOf(
            Identify.Block("SUPER NINTENDO\nENTERTAINMENT SYSTEM", 0.05f, 0.05f, 0.45f, 0.1f),
            Identify.Block("Donkey Kong Country", 0.05f, 0.2f, 0.45f, 0.3f),
            Identify.Block("Super Mario World", 0.55f, 0.2f, 0.95f, 0.3f),
            Identify.Block("LICENSED BY NINTENDO", 0.05f, 0.9f, 0.45f, 0.95f))
        val f = Identify.find(cat, blocks, blocks.joinToString("\n") { it.text }, emptyList())
        assertEquals(listOf("Donkey Kong Country", "Super Mario World"), f.map { it.match.tituloLimpo })
    }

    /** Melhoria 22: PS5, Switch 2 e Switch pelo catálogo do Wikidata e pelos códigos impressos. */
    @Test fun modernConsoles() {
        val modern = File("src/main/assets/modern.json.gz").inputStream().use { Catalog.load(it) }
        val all = cat.plus(modern)
        assertEquals("@PS5", Platforms.repoOf("PS5")); assertEquals("@NSW2", Platforms.repoOf("NSW2")); assertEquals("@NSW", Platforms.repoOf("NSW"))
        assertEquals("@NSW2", Platforms.repoOf("SWITCH 2")); assertEquals("@PS4", Platforms.repoOf("PS4"))
        assertEquals("@PS5", Platforms.fromPrintedText("PPSA-01284").first())
        assertEquals("@NSW", Platforms.fromPrintedText("HAC-P-AAACA").first())
        assertEquals("@NSW2", Platforms.fromPrintedText("NINTENDO SWITCH 2\nBEE-P-AAAAA").first())
        assertFalse(Platforms.fromPrintedText("PLAYSTATION 5").contains("Sony_-_PlayStation"))
        assertTrue(Platforms.fromPrintedText("Super Mario Odyssey").isEmpty())
        assertEquals("Magnavox_-_Odyssey2", Platforms.fromPrintedText("PHILIPS ODYSSEY").first())
        // caixa do Switch 2, com o console do texto impresso
        val b2 = listOf(Identify.Block("NINTENDO SWITCH 2", .1f, .02f, .9f, .08f), Identify.Block("MARIO KART WORLD", .1f, .3f, .9f, .4f))
        val f2 = Identify.find(all, b2, b2.joinToString("\n") { it.text }, emptyList())
        assertEquals("Mario Kart World", f2.first().match.tituloLimpo); assertEquals("@NSW2", f2.first().match.repo)
        // caixa de PS5 só com o código do produto
        val b5 = listOf(Identify.Block("Marvel's Spider-Man 2", .1f, .3f, .9f, .4f), Identify.Block("PPSA 03016", .1f, .9f, .4f, .95f))
        val f5 = Identify.find(all, b5, b5.joinToString("\n") { it.text }, emptyList())
        assertEquals("@PS5", f5.first().match.repo); assertTrue(f5.first().match.tituloLimpo.contains("Spider-Man 2"))
        // Switch 1, sem console impresso, mas o console está na coleção
        val b1 = listOf(Identify.Block("Super Mario Odyssey", .1f, .3f, .9f, .4f))
        assertEquals("@NSW", Identify.find(all, b1, "Super Mario Odyssey", listOf("@NSW")).first().match.repo)
        // sem capa do libretro, mas com data de lançamento
        assertNull(all.coverUrl("@NSW2", "Mario Kart World"))
        assertEquals("2025-06-05", all.releaseDate("@NSW2", "Mario Kart World"))
        assertTrue(all.repo("@NSW")!!.names.size > 3000)
    }

    /** O mesmo jogo em nacionalidades diferentes: regiões escritas de jeitos diferentes viram o mesmo grupo. */
    @Test fun regionsGroupVersions() {
        val R = io.github.vprodc83.gamecatalog.core.Regions
        assertEquals("JP", R.group("JAP")); assertEquals("JP", R.group("Japão")); assertEquals("JP", R.group("NTSC-J"))
        assertEquals("US", R.group("USA")); assertEquals("US", R.group("US")); assertEquals("BR", R.group("Brasil")); assertEquals("EU", R.group("PAL"))
        assertTrue(R.same("USA", "US")); assertFalse(R.same("JAP", "USA")); assertTrue(R.same("", "JAP"))
        assertEquals("US", R.fromCatalogName("Super Mario World (USA)")); assertEquals("JP", R.fromCatalogName("Super Mario World (Japan)"))
        assertEquals("US", R.fromCatalogName("Sonic (USA, Europe)")); assertEquals("", R.fromCatalogName("Sonic"))
        assertEquals("EU", R.fromPcConsole("pal-super-nintendo")); assertEquals("JP", R.fromPcConsole("jp-super-famicom")); assertEquals("US", R.fromPcConsole("super-nintendo"))
    }

    /** Etiqueta diz a lista e diferencia outra versão (região). */
    @Test fun etiquetasDeSituacao() {
        fun it0(l: io.github.vprodc83.gamecatalog.data.Lista, reg: String) = io.github.vprodc83.gamecatalog.data.Item(l, "GAMES", 12, emptyList(), "SFC", "Star Fox", reg)
        val c = androidx.compose.ui.graphics.Color.Black
        fun e(f: List<io.github.vprodc83.gamecatalog.data.Item>, r: String) = io.github.vprodc83.gamecatalog.ui.etiquetas(f, r, c).map { it.texto }
        assertTrue(e(listOf(it0(io.github.vprodc83.gamecatalog.data.Lista.COLECAO, "JAP")), "US").single().contains("outra versão (JAP)"))
        assertTrue(e(listOf(it0(io.github.vprodc83.gamecatalog.data.Lista.COLECAO, "JAP")), "JP").single().startsWith("✔ Já tenho (JAP)"))
        assertTrue(e(listOf(it0(io.github.vprodc83.gamecatalog.data.Lista.COLECAO, "JAP")), "").single().startsWith("✔ Já tenho (JAP)"))
        assertTrue(e(listOf(it0(io.github.vprodc83.gamecatalog.data.Lista.COMPRADO, "")), "").single().contains("nas compras"))
        assertTrue(e(listOf(it0(io.github.vprodc83.gamecatalog.data.Lista.PROCURADO, "")), "").single().contains("procurados"))
        assertTrue(e(listOf(it0(io.github.vprodc83.gamecatalog.data.Lista.PROCURADO, ""), it0(io.github.vprodc83.gamecatalog.data.Lista.COMPRADO, "")), "").single().contains("nas compras"))
        assertTrue(e(emptyList(), "").single().contains("fora das listas"))
    }

    /** Melhoria 27: CIB? e LOOSE? da coleção e das compras. */
    @Test fun condicaoCibLoose() {
        val C = io.github.vprodc83.gamecatalog.data.Condicao
        fun it0(flags: List<Pair<String, String>>) = io.github.vprodc83.gamecatalog.data.Item(io.github.vprodc83.gamecatalog.data.Lista.COLECAO, "GAMES", 5, emptyList(), "SFC", "Star Fox", "JAP", flags = flags)
        assertEquals(C.CIB, C.de(it0(listOf("CIB?" to "S", "LOOSE?" to ""))))
        assertEquals(C.LOOSE, C.de(it0(listOf("CIB?" to "", "LOOSE?" to "s"))))
        assertEquals("", C.de(it0(listOf("CIB?" to "", "LOOSE?" to ""))))
        assertEquals(C.CIB, C.de(it0(listOf("CIB" to "Sim"))))
        val head = listOf("CONSOLE", "NOME", "EU/USA/BR/JAP/ASIA?", "CIB?", "LOOSE?", "CAIXA?")
        assertEquals(3, C.colunaCib(head)); assertEquals(4, C.colunaLoose(head))
        // a etiqueta mostra a condição do que você tem
        val e = io.github.vprodc83.gamecatalog.ui.etiquetas(listOf(it0(listOf("CIB?" to "", "LOOSE?" to "S"))), "", androidx.compose.ui.graphics.Color.Black).single().texto
        assertTrue(e, e.contains("JAP · loose"))
    }

    /** Todo texto legível em qualquer visual: contraste de pelo menos 4,5:1 (WCAG AA) entre cada cor de texto e cada fundo. */
    @Test fun visuaisLegiveis() {
        fun cr(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
            val x = a.luminance().toDouble(); val y = b.luminance().toDouble()
            return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
        }
        val falhas = ArrayList<String>()
        for (v in io.github.vprodc83.gamecatalog.ui.Visual.entries) for (escuro in listOf(false, true)) {
            val e = io.github.vprodc83.gamecatalog.ui.estiloDe(v, escuro); val c = e.cores
            val textos = mapOf("onSurface" to c.onSurface, "onSurfaceVariant" to c.onSurfaceVariant, "primary" to c.primary, "error" to c.error,
                "ok" to e.ok, "warn" to e.warn, "info" to e.info, "outra" to e.outra)
            val fundos = mapOf("background" to c.background, "surface" to c.surface, "surfaceVariant" to c.surfaceVariant,
                "surfaceContainer" to c.surfaceContainer, "surfaceContainerHighest" to c.surfaceContainerHighest)
            for ((tn, t) in textos) for ((fn, f) in fundos) { val r = cr(t, f); if (r < 4.5) falhas.add("${v.chave}${if (escuro) "/escuro" else ""}: $tn sobre $fn = ${"%.2f".format(r)}") }
            // botão cheio: texto sobre a cor principal
            cr(c.onPrimary, c.primary).let { if (it < 4.5) falhas.add("${v.chave}: onPrimary sobre primary = ${"%.2f".format(it)}") }
            // botão vermelho de excluir
            cr(c.onError, c.error).let { if (it < 4.5) falhas.add("${v.chave}${if (escuro) "/escuro" else ""}: onError sobre error = ${"%.2f".format(it)}") }
        }
        assertTrue(falhas.joinToString("\n"), falhas.isEmpty())
    }

    @Test fun pricechartingParse() {
        val html = """<td id="used_price"><span class="price js-price">$45.10</span></td><td id="complete_price"><span class="price">$1,120.00</span></td><td id="new_price"><span>N/A</span></td>"""
        val (l, c, n) = Prices.parseProduct(html)
        assertEquals(45.10, l!!, 0.001); assertEquals(1120.0, c!!, 0.001); assertEquals(null, n)
        assertTrue(Prices.links("Super Mario World", "SNES").first().url.contains("super-mario-world-snes"))
    }

    @Test fun xlsxRoundTrip() {
        val sheets = listOf(Xlsx.Sheet("GAMES", listOf(listOf("CONSOLE", "NOME"), listOf("SNES", "Ação & <Aventura> \"1\""))), Xlsx.Sheet("SFC", listOf(listOf("NOME"))))
        val out = ByteArrayOutputStream(); Xlsx.write(sheets, out)
        val back = Xlsx.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(sheets.map { it.name }, back.map { it.name })
        assertEquals("Ação & <Aventura> \"1\"", back[0].rows[1][1])
    }

    @Test fun catalogUncompressed() {
        // o APK guarda o asset sem o .gz: o carregamento precisa aceitar os dois formatos
        val raw = java.util.zip.GZIPInputStream(File("src/main/assets/catalog.json.gz").inputStream()).readBytes()
        val c = Catalog.load(ByteArrayInputStream(raw))
        assertEquals(cat.repos.size, c.repos.size)
    }

    @Test fun clip() {
        assertEquals("Super Mario World", io.github.vprodc83.gamecatalog.ui.cleanClip("Super Mario World - Wikipédia\nmais texto"))
        assertEquals("Donkey Kong Country", io.github.vprodc83.gamecatalog.ui.cleanClip("  \nDonkey Kong Country | eBay"))
    }

    @Test fun consoleNames() {
        assertEquals("SUPER FAMICOM", io.github.vprodc83.gamecatalog.ui.cn("SFC"))
        assertEquals("FAMICOM", io.github.vprodc83.gamecatalog.ui.cn("fc "))
        assertEquals("SNES", io.github.vprodc83.gamecatalog.ui.cn("SNES"))
    }

    @Test fun translationsCoverEveryText() {
        // todo texto tr("…") do código precisa existir em cada idioma completo, com os mesmos {0}, {1}…
        val code = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }
        val keys = Regex("tr\\(\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(code).map { it.groupValues[1].replace("\\\"", "\"") }.toSet() +
            setOf("Coleção", "Procurados", "Compras", "Identificar", "Ajustes")
        assertTrue("só ${keys.size} textos encontrados", keys.size > 240)
        val dir = File("src/main/assets/i18n")
        for (f in dir.listFiles()!!.filter { it.name != "en-GB.json" }) {
            val o = org.json.JSONObject(f.readText())
            val missing = keys.filter { !o.has(it) }
            assertTrue("${f.name} sem: ${missing.take(5)}", missing.isEmpty())
            for (k in keys) {
                val ph = Regex("\\{\\d}").findAll(k).map { it.value }.sorted().toList()
                assertEquals("${f.name}: $k", ph, Regex("\\{\\d}").findAll(o.getString(k)).map { it.value }.sorted().toList())
            }
        }
        assertEquals(13, dir.listFiles()!!.size)
    }

    @Test fun trFormats() {
        io.github.vprodc83.gamecatalog.ui.I18n.useTable("en-US", mapOf("Versão {0}" to "Version {0}"))
        assertEquals("Version 1.2", io.github.vprodc83.gamecatalog.ui.tr("Versão {0}", "1.2"))
        assertEquals("Sem tradução 3", io.github.vprodc83.gamecatalog.ui.tr("Sem tradução {0}", 3))
        io.github.vprodc83.gamecatalog.ui.I18n.useTable("pt-BR", emptyMap())
    }

    @Test fun snapToTableOptions() {
        val reg = listOf("US", "BR", "JP", "EU", "ASIA"); val con = listOf("FAMICOM", "SFC", "SNES", "MD", "ODYSSEY", "ODYSSEY ")
        assertEquals("US", io.github.vprodc83.gamecatalog.data.Repo.snapTo("USA", reg))
        assertEquals("JP", io.github.vprodc83.gamecatalog.data.Repo.snapTo("jap", reg))
        assertEquals("FAMICOM", io.github.vprodc83.gamecatalog.data.Repo.snapTo("FC", con))
        assertEquals("ODYSSEY", io.github.vprodc83.gamecatalog.data.Repo.snapTo("ODYSSEY", con))
        assertEquals("NEOGEO", io.github.vprodc83.gamecatalog.data.Repo.snapTo("NEOGEO", con))
    }

    @Test fun nameVariantsCleanSheetNotes() {
        val v = Text.nameVariants("MICROMACHINES WORLD SERIES *LACRADO*")
        assertTrue(v.contains("MICROMACHINES WORLD SERIES"))
        val k = Text.nameVariants("KILLER INSTINCT EDIÇÃO DEFINITIVA")
        assertTrue(k.contains("KILLER INSTINCT DEFINITIVE EDITION")); assertTrue(k.contains("KILLER INSTINCT"))
        assertEquals("Tom & Jerry", Text.unescapeHtml("Tom &amp; Jerry"))
    }

    @Test fun libretroFindsCleanedNames() {
        // nome com anotação da planilha e erro de digitação ainda acha a capa
        val snes = Platforms.repoOf("SNES")
        val hit = Text.nameVariants("SUPER MARIO WORL *LACRADO*").firstNotNullOfOrNull { cat.search(it, listOf(snes), limit = 1, minScore = 0.78).firstOrNull() }
        assertEquals("Super Mario World", hit?.tituloLimpo)
    }

    @Test fun priceChartingImage() {
        val html = """<img src='https://storage.googleapis.com/images.pricecharting.com/abc123/240.jpg'><a href="https://storage.googleapis.com/images.pricecharting.com/abc123/1600.jpg">"""
        assertEquals("https://storage.googleapis.com/images.pricecharting.com/abc123/1600.jpg", Prices.parseImage(html))
    }

    @Test fun vgdbIndexMatches() {
        val v = io.github.vprodc83.gamecatalog.core.CoverSources.Vgdb.load(File("src/main/assets/vgdb.json.gz").inputStream())
        assertEquals("https://www.vgdb.com.br/super-nintendo/jogos/super-mario-world/", v.page("SUPER MARIO WORLD", "SNES", Platforms.repoOf("SNES")))
        assertEquals("https://www.vgdb.com.br/xbox-one/jogos/forza-horizon-4/", v.page("FORZA HORIZON 4", "XONE", ""))
    }

    @Test fun serialCodesFromLabelText() {
        val s = io.github.vprodc83.gamecatalog.core.Serials.load(File("src/main/assets/serials.json.gz").inputStream())
        val hits = s.find("SUPER NINTENDO\nSNS-MW-USA\nMADE IN JAPAN\nNUS-NSME-USA")
        assertEquals(listOf("Super Mario World", "Super Mario 64"), hits.map { Catalog.cleanTitle(it.nome) })
        assertEquals("Metal Gear Solid", Catalog.cleanTitle(s.find("SLUS-00594 ©1998 KONAMI").first().nome))
        assertTrue(s.find("LICENSED BY NINTENDO MADE IN USA").isEmpty())
    }

    @Test fun misc() {
        assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz0123", Sheets.idFromLink("https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123/edit?usp=sharing"))
        assertEquals("AA", Sheets.col(26))
        assertTrue(Updates.newer("v0.5.1", "0.5.0")); assertFalse(Updates.newer("v0.5.0", "0.5.0")); assertFalse(Updates.newer("0.4.9", "0.5"))
    }

    /** Abas de procurados novas são reconhecidas pelo cabeçalho (nome + status); compras e outras abas não. */
    @Test fun detectaAbasDeProcurados() {
        val ps1 = io.github.vprodc83.gamecatalog.data.Config.guessProcurado("PS1", listOf("Jogo", "Ano", "Nome por região", "Preço aprox. (vendas eBay EUA)", "Genero", "Status"))!!
        assertEquals(0, ps1.nome); assertEquals(5, ps1.status); assertEquals(-1, ps1.consoleCol); assertEquals("PS1", ps1.console)
        val ody = io.github.vprodc83.gamecatalog.data.Config.guessProcurado("ODYSSEY", listOf("Código", "Título", "Código do Manual", "Código do Estojo", "Status"))!!
        assertEquals(1, ody.nome); assertEquals(4, ody.status)
        assertEquals("FAMICOM", io.github.vprodc83.gamecatalog.data.Config.guessProcurado("FC", listOf("Jogo", "Status"))!!.console)
        val comConsole = io.github.vprodc83.gamecatalog.data.Config.guessProcurado("PROCURADOS", listOf("CONSOLE", "NOME", "STATUS", "OBS"))!!
        assertEquals(0, comConsole.consoleCol); assertEquals("", comConsole.console); assertEquals(3, comConsole.info)
        assertNull(io.github.vprodc83.gamecatalog.data.Config.guessProcurado("BUYING", listOf("DATA", "CONSOLE", "NOME", "REGIÃO", "LISTA", "STATUS", "DATA RECEBIDO", "OBS")))
        assertNull(io.github.vprodc83.gamecatalog.data.Config.guessProcurado("COMPRAS", io.github.vprodc83.gamecatalog.data.Config.BUY_HEAD))
        assertNull(io.github.vprodc83.gamecatalog.data.Config.guessProcurado("LPs", listOf("Artista", "Album")))
        assertNull(io.github.vprodc83.gamecatalog.data.Config.guessProcurado("CONTROLES", listOf("CONSOLE", "FABRICANTE", "MODELO")))
        assertNull(io.github.vprodc83.gamecatalog.data.Config.guessProcurado("GAMES", listOf("CONSOLE", "NOME", "EU/USA/BR/JAP/ASIA?", "CIB?")))
        // abas tiradas à mão ficam em "ignorar" e a lista nova substitui a antiga
        val c = io.github.vprodc83.gamecatalog.data.Config.build(io.github.vprodc83.gamecatalog.data.Config.Colecao("GAMES", 0, 1, 2, 9), listOf(ody), "BUYING", null)
            .withProcurados(listOf(ody, ps1), listOf("PS2"))
        assertEquals(listOf("ODYSSEY", "PS1"), c.procurados.map { it.aba }); assertEquals(listOf("PS2"), c.ignorados)
        assertEquals(listOf("PS2"), io.github.vprodc83.gamecatalog.data.Config.parse(c.toString())!!.ignorados)
    }

    /** Versão da Play: só imagens da Wikipédia com licença livre entram como capa. */
    @Test fun wikipediaLicense() {
        fun js(nonFree: String?, lic: String?) = """{"query":{"pages":{"-1":{"imageinfo":[{"extmetadata":{""" +
            listOfNotNull(nonFree?.let { "\"NonFree\":{\"value\":\"$it\"}" }, lic?.let { "\"LicenseShortName\":{\"value\":\"$it\"}" }).joinToString(",") + "}}]}}}}"
        assertTrue(io.github.vprodc83.gamecatalog.core.CoverSources.freeFromImageInfo(js(null, "CC BY-SA 4.0")))
        assertTrue(io.github.vprodc83.gamecatalog.core.CoverSources.freeFromImageInfo(js(null, "Public domain")))
        assertFalse(io.github.vprodc83.gamecatalog.core.CoverSources.freeFromImageInfo(js("true", "Fair use")))
        assertFalse(io.github.vprodc83.gamecatalog.core.CoverSources.freeFromImageInfo(js(null, null)))
        assertFalse(io.github.vprodc83.gamecatalog.core.CoverSources.freeFromImageInfo("{}"))
    }

    /** A versão do GitHub mantém o atualizador; a da Play não tem. */
    @Test fun distribution() {
        val d = io.github.vprodc83.gamecatalog.core.Dist
        assertEquals(!BuildConfig.PLAY, d.autoUpdate)
        assertEquals(!BuildConfig.PLAY, d.sitePages)
        assertEquals(BuildConfig.PLAY, d.freeImagesOnly)
    }
}
