package io.github.andrexagris.rachaconta.logica

import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class FormatoCobranca { CURTA, DETALHADA }

/** Uma linha da tabela da cobrança detalhada. [data] nula: linha sem data (ajuste). */
data class LinhaCobranca(val data: Long?, val descricao: String, val centavos: Long)

/**
 * Mensagens do Cobrar. [motivos] são os do par (quem deve → eu): positivo aumenta a dívida, negativo abate (algo que a
 * pessoa pagou para mim, um pagamento já feito). Um evento fechado já chega como um motivo só, com o nome do evento.
 */
object Cobranca {
    /** Largura da tabela, em caracteres: cabe num bloco monoespaçado do WhatsApp num celular em pé. */
    const val LARGURA = 32
    private const val LARGURA_DATA = 5
    private const val MIN_DESCRICAO = 8

    fun mensagem(formato: FormatoCobranca, nome: String, motivos: List<Motivo>, total: Long, pix: String?, zona: ZoneId = ZoneId.systemDefault()): String =
        when (formato) {
            FormatoCobranca.CURTA -> curta(nome, motivos, total, pix)
            FormatoCobranca.DETALHADA -> detalhada(nome, motivos, total, pix, zona)
        }

    /** "Oi, B! Pelo rolê do shopping e pelos Ubers, ficou R$ 23,50." */
    fun curta(nome: String, motivos: List<Motivo>, total: Long, pix: String?): String {
        val titulos = motivos.filter { it.centavos > 0 }.sortedByDescending { it.origem.data }.map { it.origem.titulo }.distinct()
        val pelos = when {
            titulos.isEmpty() -> ""
            titulos.size == 1 -> "Pelo ${titulos[0]}, "
            titulos.size <= 4 -> "Pelo " + titulos.dropLast(1).joinToString(", pelo ") + " e pelo ${titulos.last()}, "
            else -> "Pelo " + titulos.take(3).joinToString(", pelo ") + " e outros, "
        }
        return "Oi, $nome! ${pelos}ficou ${valor(total)}." + rodapePix(pix)
    }

    /** Linhas da tabela, da mais antiga para a mais nova; se os motivos não somarem o total, uma linha de ajuste fecha a conta. */
    fun linhas(motivos: List<Motivo>, total: Long): List<LinhaCobranca> {
        val ls = motivos.filter { it.centavos != 0L }.sortedBy { it.origem.data }.map { LinhaCobranca(it.origem.data, it.origem.titulo, it.centavos) }
        val dif = total - ls.sumOf { it.centavos }
        return if (dif == 0L) ls else ls + LinhaCobranca(null, "Outros", dif)
    }

    /**
     * Tabela em bloco monoespaçado (entre ```), que o WhatsApp e o Telegram mostram alinhado:
     * data (dd/MM), descrição cortada para caber e valor alinhado à direita; o total no fim.
     */
    fun detalhada(nome: String, motivos: List<Motivo>, total: Long, pix: String?, zona: ZoneId = ZoneId.systemDefault(), largura: Int = LARGURA): String =
        "Oi, $nome! Segue o que ficou entre a gente:\n```\n" + tabela(linhas(motivos, total), total, zona, largura) + "\n```" + rodapePix(pix)

    fun tabela(linhas: List<LinhaCobranca>, total: Long, zona: ZoneId, largura: Int = LARGURA): String {
        val dataFmt = DateTimeFormatter.ofPattern("dd/MM").withZone(zona)
        val larguraValor = (linhas.map { valor(it.centavos) } + valor(total)).maxOf { it.length }
        val larguraDescricao = maxOf(MIN_DESCRICAO, largura - LARGURA_DATA - 1 - 1 - larguraValor)
        val corpo = linhas.map { l ->
            val data = l.data?.let { dataFmt.format(Instant.ofEpochMilli(it)) } ?: " ".repeat(LARGURA_DATA)
            data + " " + caber(l.descricao, larguraDescricao) + " " + valor(l.centavos).padStart(larguraValor)
        }
        val linhaTotal = "Total".padEnd(LARGURA_DATA + 1 + larguraDescricao) + " " + valor(total).padStart(larguraValor)
        return (corpo + "" + linhaTotal).joinToString("\n")
    }

    /** Corta (com "…") ou completa com espaços para ocupar exatamente [n] caracteres. */
    fun caber(texto: String, n: Int): String {
        val t = Normalizer.normalize(texto.trim().replace(Regex("\\s+"), " "), Normalizer.Form.NFC)
        return if (t.length <= n) t.padEnd(n) else t.take(n - 1).trimEnd() .padEnd(n - 1) + "…"
    }

    /** "R$ 8,00" e, para o que abate, "-R$ 4,50". */
    fun valor(centavos: Long): String = (if (centavos < 0) "-" else "") + Valor.formatar(centavos)

    private fun rodapePix(pix: String?): String = pix?.trim()?.takeIf { it.isNotEmpty() }?.let { "\n\nPix: $it" } ?: ""
}
