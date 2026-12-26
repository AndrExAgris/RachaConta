package io.github.andrexagris.rachaconta.logica

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

enum class Intervalo { DIA, SEMANA, MES, ANO }

/** De quanto em quanto tempo um gasto se repete: a cada [cada] dias, semanas, meses ou anos, a partir de [inicio]. */
data class Repeticao(val intervalo: Intervalo, val cada: Int, val inicio: LocalDate, val fim: LocalDate? = null) {
    /**
     * Data do período número [n] (0 é o [inicio]). Conta sempre a partir do início: todo dia 31 vira 28 em fevereiro e
     * volta a ser 31 em março.
     */
    fun data(n: Int): LocalDate {
        val passos = cada.toLong() * n
        return when (intervalo) {
            Intervalo.DIA -> inicio.plusDays(passos)
            Intervalo.SEMANA -> inicio.plusWeeks(passos)
            Intervalo.MES -> inicio.plusMonths(passos)
            Intervalo.ANO -> inicio.plusYears(passos)
        }
    }

    /** Data do próximo lançamento, com [feitas] períodos já resolvidos, ou null se já terminou. */
    fun proxima(feitas: Int): LocalDate? = data(feitas).takeIf { fim == null || it <= fim }

    /** Períodos que já chegaram e ainda não foram resolvidos, do mais antigo ao mais novo, no máximo [limite]. */
    fun devidas(feitas: Int, hoje: LocalDate, limite: Int = LIMITE): List<LocalDate> =
        generateSequence(feitas) { it + 1 }.map { proxima(it) }.takeWhile { it != null && it <= hoje }.take(limite).map { it!! }.toList()

    /** Pula o que passou durante a pausa: quantos períodos ficam resolvidos para o próximo cair em [hoje] ou depois. */
    fun pularAte(feitas: Int, hoje: LocalDate): Int {
        var n = feitas
        while (data(n) < hoje) n++
        return n
    }

    companion object {
        /** Quantos períodos atrasados são lançados de uma vez. */
        const val LIMITE = 400

        /** Se [a] e [b] caem no mesmo dia, semana, mês ou ano: a mesma conta não pode ser lançada nos dois. */
        fun mesmoPeriodo(intervalo: Intervalo, a: LocalDate, b: LocalDate): Boolean = when (intervalo) {
            Intervalo.DIA -> a == b
            Intervalo.SEMANA -> a.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) == b.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) &&
                a.get(IsoFields.WEEK_BASED_YEAR) == b.get(IsoFields.WEEK_BASED_YEAR)
            Intervalo.MES -> a.year == b.year && a.month == b.month
            Intervalo.ANO -> a.year == b.year
        }

        /** "Todo mês", "A cada 2 semanas". */
        fun descrever(intervalo: Intervalo, cada: Int): String = when (intervalo) {
            Intervalo.DIA -> if (cada == 1) "Todo dia" else "A cada $cada dias"
            Intervalo.SEMANA -> if (cada == 1) "Toda semana" else "A cada $cada semanas"
            Intervalo.MES -> if (cada == 1) "Todo mês" else "A cada $cada meses"
            Intervalo.ANO -> if (cada == 1) "Todo ano" else "A cada $cada anos"
        }
    }
}

/** Lembrete de dívida antiga: quando avisar de novo sobre uma dívida que passou do prazo. */
object DividaAntiga {
    fun dias(desde: LocalDate, hoje: LocalDate): Int = ChronoUnit.DAYS.between(desde, hoje).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

    /**
     * Avisa quando a dívida completa o prazo e, enquanto ela existir, de novo a cada prazo. [ultimoAviso]: o dia do último
     * aviso sobre esta pessoa; um aviso de antes da dívida atual não conta.
     */
    fun avisar(desde: LocalDate, ultimoAviso: LocalDate?, prazo: Int, hoje: LocalDate): Boolean =
        dias(desde, hoje) >= prazo && (ultimoAviso == null || ultimoAviso < desde || dias(ultimoAviso, hoje) >= prazo)
}
