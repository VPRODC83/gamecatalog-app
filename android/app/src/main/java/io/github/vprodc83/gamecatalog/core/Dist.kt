package io.github.vprodc83.gamecatalog.core

import io.github.vprodc83.gamecatalog.BuildConfig

/**
 * Qual distribuição do app está rodando.
 *
 * Na versão da Google Play:
 * - não existe "Procurar atualização" (a Play só aceita atualização pela própria loja);
 * - não se leem páginas do PriceCharting e do VGDB (os sites não autorizam leitura automática);
 * - da Wikipédia só entram imagens com licença livre (capas de uso não livre valem só dentro da Wikipédia).
 */
object Dist {
    val play: Boolean = BuildConfig.PLAY

    /** Atualizador próprio pelo GitHub (só na versão do GitHub). */
    val autoUpdate: Boolean get() = !play

    /** Leitura de páginas de sites sem API aberta: PriceCharting e VGDB (só na versão do GitHub). */
    val sitePages: Boolean get() = !play

    /** Aceitar da Wikipédia só imagens com licença livre. */
    val freeImagesOnly: Boolean get() = play
}
