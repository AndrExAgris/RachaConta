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

    /** "Oi, B! Ficou R$ 23,50 entre a gente (rolê do shopping, Uber e açaí)." Sem artigo: serve para qualquer título. */
    fun curta(nome: String, motivos: List<Motivo>, total: Long, pix: String?): String {
        val titulos = motivos.filter { it.centavos > 0 }.sortedByDescending { it.origem.data }.map { it.origem.titulo.trim() }
            .filter { it != "Dívida" && it != "Pagamento" }.distinct()
        val de = when {
            titulos.isEmpty() -> ""
            titulos.size == 1 -> " (${titulos[0]})"
            titulos.size <= 4 -> " (" + titulos.dropLast(1).joinToString(", ") + " e ${titulos.last()})"
            else -> " (" + titulos.take(3).joinToString(", ") + " e mais ${titulos.size - 3})"
        }
        return "Oi, $nome! Ficou ${valor(total)} entre a gente$de." + rodapePix(pix)
    }

    /**
     * O acerto de um evento, para mandar no grupo: quem paga quanto a quem. [nome] dá o nome de cada pessoa; [eu] aparece
     * em primeira pessoa. A chave Pix só entra se alguém tiver que me pagar.
     */
    fun resumoEvento(evento: String, total: Long, acerto: List<Transferencia>, eu: Long, nome: (Long) -> String, pix: String?): String {
        val linhas = acerto.map { t ->
            when (eu) {
                t.de -> "• Eu pago ${valor(t.centavos)} para ${nome(t.para)}"
                t.para -> "• ${nome(t.de)} paga ${valor(t.centavos)} para mim"
                else -> "• ${nome(t.de)} paga ${valor(t.centavos)} para ${nome(t.para)}"
            }
        }
        return "$evento: ${valor(total)} no total.\n" + (if (linhas.isEmpty()) "Tudo acertado!" else "Para acertar:\n" + linhas.joinToString("\n")) +
            rodapePix(pix.takeIf { acerto.any { t -> t.para == eu } })
    }

    /**
     * Número para o link do WhatsApp (só dígitos, com o país), ou null se faltar o DDD. Sem "+", é do Brasil: aceita o
     * zero antes do DDD (048…) e o código da operadora (0 15 48…).
     */
    fun numeroWhatsApp(telefone: String): String? {
        val t = telefone.trim(); val d = t.filter { it.isDigit() }
        if (t.startsWith("+")) return d.takeIf { it.length >= 8 }
        if (d.startsWith("00")) return d.drop(2).takeIf { it.length >= 8 }
        val semZero = d.trimStart('0').let { if (d.startsWith("0") && it.length in 12..13) it.drop(2) else it }
        return when {
            semZero.length in 10..11 -> "55$semZero"
            semZero.length in 12..13 && semZero.startsWith("55") -> semZero
            else -> null
        }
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
