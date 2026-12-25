package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.Backup
import io.github.andrexagris.rachaconta.dados.EventoEnt
import io.github.andrexagris.rachaconta.dados.LancamentoEnt
import io.github.andrexagris.rachaconta.dados.LinhaEventoEnt
import io.github.andrexagris.rachaconta.dados.PagadorEnt
import io.github.andrexagris.rachaconta.dados.ParticipacaoEnt
import io.github.andrexagris.rachaconta.dados.ParticipanteEventoEnt
import io.github.andrexagris.rachaconta.dados.PessoaEnt

/** Dados de exemplo dos testes de tela: um mês com amigos, um evento aberto, um fechado e um gasto ainda não pago. */
object Exemplo {
    const val DIA = 86_400_000L
    val base = 1_797_000_000_000L // dezembro de 2026

    fun gasto(id: Long, titulo: String, total: Long, pagador: Long?, entre: List<Long>, evento: Long? = null, dias: Long = id) =
        Triple(
            LancamentoEnt(id, "GASTO", titulo, total, base - dias * DIA, evento),
            if (pagador == null) emptyList() else listOf(PagadorEnt(id, pagador, total)),
            entre.map { ParticipacaoEnt(id, it, 1) },
        )

    fun backup(
        pessoas: List<PessoaEnt>, eventos: List<EventoEnt> = emptyList(), parts: List<ParticipanteEventoEnt> = emptyList(),
        ls: List<Triple<LancamentoEnt, List<PagadorEnt>, List<ParticipacaoEnt>>> = emptyList(), linhas: List<LinhaEventoEnt> = emptyList(),
    ) = Backup(
        pessoas = pessoas, eventos = eventos, participantesEvento = parts, lancamentos = ls.map { it.first },
        pagadores = ls.flatMap { it.second }, participacoes = ls.flatMap { it.third }, linhasEvento = linhas,
    )

    val pessoas = listOf(
        PessoaEnt(1, "Eu", eu = true, pix = "eu@exemplo.com"), PessoaEnt(2, "Ana", "Aninha", "48 99999-0000"), PessoaEnt(3, "Bruno"),
        PessoaEnt(4, "Carla"), PessoaEnt(5, "Diego Albuquerque"), PessoaEnt(6, "Elisa"), PessoaEnt(7, "Fernanda"), PessoaEnt(8, "Gustavo"), PessoaEnt(9, "Helena"),
    )

    val cheio = backup(
        pessoas,
        listOf(EventoEnt(1, "Rolê do shopping", base - 10 * DIA, fechado = true), EventoEnt(2, "Churrasco na praia", base - DIA)),
        (1L..5L).map { ParticipanteEventoEnt(1, it) } + (1L..6L).map { ParticipanteEventoEnt(2, it) },
        listOf(
            gasto(1, "Uber da UDESC", 2400, 1, listOf(1, 2)),
            gasto(2, "Açaí", 9000, 3, listOf(1, 2, 3, 4, 5, 6)),
            gasto(3, "Cinema", 6000, 6, listOf(1, 6)),
            gasto(4, "Uber de volta", 3500, 1, listOf(1, 2, 3)),
            gasto(5, "Presente da Helena", 12000, null, listOf(1, 2, 3, 4)),
            gasto(6, "Pizza", 10000, 4, listOf(1, 2, 3, 4, 5), evento = 1),
            gasto(7, "Carne", 18000, 1, listOf(1, 2, 3, 4, 5, 6), evento = 2),
            gasto(8, "Bebidas", 9500, 2, listOf(1, 2, 3, 4, 5, 6), evento = 2),
            gasto(9, "Restaurante", 24000, null, listOf(1, 2, 3), evento = 2),
        ),
        listOf(LinhaEventoEnt(1, 1, 3, 5, 1800), LinhaEventoEnt(2, 1, 1, 4, 2000)),
    )
}
