package io.github.andrexagris.rachaconta.dados

import io.github.andrexagris.rachaconta.logica.Divisao
import io.github.andrexagris.rachaconta.logica.Intervalo
import io.github.andrexagris.rachaconta.logica.Lancamento
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Ordem
import io.github.andrexagris.rachaconta.logica.Repeticao
import io.github.andrexagris.rachaconta.logica.Rodizio
import io.github.andrexagris.rachaconta.logica.Tipo
import java.time.LocalDate
import java.time.ZoneId

fun RecorrenciaEnt.repeticao() = Repeticao(Intervalo.valueOf(intervalo), cada, LocalDate.ofEpochDay(inicio), fim?.let { LocalDate.ofEpochDay(it) })

/** Dia (desde 1970) e minuto de um instante, no fuso do celular. */
fun diaDe(ms: Long): Long = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
fun minutoDe(ms: Long): Int = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).let { it.hour * 60 + it.minute }
fun hoje(): Long = LocalDate.now().toEpochDay()

/** O gasto que a recorrência lança no dia [periodo]. [historico]: os lançamentos até aqui, para o rodízio do centavo. */
fun RecorrenciaEnt.lancamento(pessoas: List<RecorrenciaPessoaEnt>, periodo: Long, historico: List<Lancamento>, ordem: Ordem): LancamentoCompleto {
    val quando = LocalDate.ofEpochDay(periodo).atTime(minuto / 60, minuto % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val partes = pessoas.filter { it.valor != null }.associate { it.pessoaId to it.valor!! }
    val sobras = Divisao.distribuirSobra(total, ModoDivisao.valueOf(modo), partes, Rodizio.fila(historico, partes.keys, ordem))
    return LancamentoCompleto(
        LancamentoEnt(
            tipo = Tipo.GASTO.name, titulo = titulo, total = total, dataHora = quando, modo = modo, observacao = observacao, foto = foto,
            recorrenciaId = id, periodo = periodo,
        ),
        pessoas.filter { it.pago != null }.map { PagadorEnt(0, it.pessoaId, it.pago!!) },
        partes.map { (p, v) -> ParticipacaoEnt(0, p, v, sobras[p] ?: 0L) },
    )
}
