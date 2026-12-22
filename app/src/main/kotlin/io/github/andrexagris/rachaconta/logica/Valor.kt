package io.github.andrexagris.rachaconta.logica

import kotlin.math.abs

/**
 * Campo de valor: guarda só os dígitos dos centavos ("123456") e mostra "R$ 1.234,56".
 * O cursor pode ficar em qualquer ponto: as funções abaixo convertem a posição entre o texto guardado (dígitos) e o
 * texto mostrado (formatado), e limpam o que foi digitado mantendo o cursor no lugar certo.
 */
object Valor {
    const val MAX_DIGITOS = 11

    /** R$ 1.234,56 (valor absoluto). */
    fun formatar(centavos: Long): String {
        val v = abs(centavos)
        val inteiro = (v / 100).toString().reversed().chunked(3).joinToString(".").reversed()
        return "R$ $inteiro,${(v % 100).toString().padStart(2, '0')}"
    }

    fun centavos(digitos: String): Long = digitos.filter { it.isDigit() }.take(MAX_DIGITOS).toLongOrNull() ?: 0L

    /** Texto mostrado para os dígitos guardados ("" mostra vazio: o campo exibe a dica "R$ 0,00" apagada). */
    fun mostrar(digitos: String): String = if (digitos.isEmpty()) "" else formatar(centavos(digitos))

    /**
     * Posição no texto mostrado de cada posição do texto guardado (0..n). O texto mostrado completa com zeros à
     * esquerda ("5" → "R$ 0,05"); o cursor antes do primeiro dígito guardado fica antes do dígito correspondente.
     */
    fun paraMostrado(digitos: String, pos: Int): Int {
        if (digitos.isEmpty()) return 0
        val texto = mostrar(digitos)
        val posicoesDigitos = texto.indices.filter { texto[it].isDigit() }
        val completados = posicoesDigitos.size - digitos.length // zeros acrescentados à esquerda
        val p = pos.coerceIn(0, digitos.length)
        return if (p == digitos.length) texto.length else posicoesDigitos[p + completados]
    }

    /** Posição no texto guardado de uma posição do texto mostrado: conta os dígitos reais antes dela. */
    fun paraGuardado(digitos: String, pos: Int): Int {
        if (digitos.isEmpty()) return 0
        val texto = mostrar(digitos)
        val p = pos.coerceIn(0, texto.length)
        val completados = texto.count { it.isDigit() } - digitos.length
        return (texto.substring(0, p).count { it.isDigit() } - completados).coerceIn(0, digitos.length)
    }

    /**
     * Limpa o texto vindo do teclado (só dígitos, sem zeros à esquerda, no máximo [MAX_DIGITOS]) e devolve o novo
     * texto com o cursor ajustado pelo que foi tirado antes dele.
     */
    fun limpar(texto: String, cursor: Int): Pair<String, Int> {
        val c = cursor.coerceIn(0, texto.length)
        val antes = texto.substring(0, c).filter { it.isDigit() }
        val depois = texto.substring(c).filter { it.isDigit() }
        var tudo = antes + depois
        var novoCursor = antes.length
        val zeros = tudo.length - tudo.trimStart('0').length
        tudo = tudo.substring(zeros)
        novoCursor = (novoCursor - zeros).coerceAtLeast(0)
        if (tudo.length > MAX_DIGITOS) tudo = tudo.take(MAX_DIGITOS)
        return tudo to novoCursor.coerceAtMost(tudo.length)
    }
}
