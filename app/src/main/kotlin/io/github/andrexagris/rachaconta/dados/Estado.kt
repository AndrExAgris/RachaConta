package io.github.andrexagris.rachaconta.dados

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.andrexagris.rachaconta.logica.Selecao
import io.github.andrexagris.rachaconta.logica.PessoaBusca
import io.github.andrexagris.rachaconta.logica.Acerto
import io.github.andrexagris.rachaconta.logica.Contas
import io.github.andrexagris.rachaconta.logica.EventoInfo
import io.github.andrexagris.rachaconta.logica.Lancamento
import io.github.andrexagris.rachaconta.logica.LinhaEvento
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Movimento
import io.github.andrexagris.rachaconta.logica.Ordem
import io.github.andrexagris.rachaconta.logica.SaldoPar
import io.github.andrexagris.rachaconta.logica.Saldos
import io.github.andrexagris.rachaconta.logica.Tipo
import io.github.andrexagris.rachaconta.logica.Transferencia
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Fotografia de todos os dados, com os cálculos feitos sob demanda. */
class Dados(
    val pessoas: List<PessoaEnt>,
    val eventos: List<EventoEnt>,
    val participantes: Map<Long, Set<Long>>,
    val completos: Map<Long, LancamentoCompleto>,
    val linhas: List<LinhaEventoEnt>,
) {
    val porId: Map<Long, PessoaEnt> = pessoas.associateBy { it.id }
    val eu: PessoaEnt? = pessoas.firstOrNull { it.eu }
    val euId: Long = eu?.id ?: -1
    val ordem = Ordem(pessoas.associate { it.id to it.nome })
    val ativas: List<PessoaEnt> = pessoas.filter { !it.arquivada }.sortedWith { a, b -> if (a.eu != b.eu) (if (a.eu) -1 else 1) else ordem.compare(a.id, b.id) }
    val eventoPorId: Map<Long, EventoEnt> = eventos.associateBy { it.id }
    val lancamentos: List<Lancamento> = completos.values.map { it.paraLogica() }
    val eventosInfo: Map<Long, EventoInfo> = eventos.associate { it.id to EventoInfo(it.id, it.nome, it.data, it.fechado) }
    val linhasLogica: List<LinhaEvento> = linhas.map { LinhaEvento(it.eventoId, it.devedor, it.credor, it.centavos) }

    val movGeral: List<Movimento> by lazy { Contas.geral(lancamentos, linhasLogica, eventosInfo, ordem) }
    val paresGeral: List<SaldoPar> by lazy { Saldos.pares(movGeral, ordem) }
    val liqGeral: Map<Long, Long> by lazy { Saldos.liquidos(movGeral) }

    private val doEvento: Map<Long?, List<Lancamento>> by lazy { lancamentos.groupBy { it.eventoId } }
    private val movPorEvento = java.util.concurrent.ConcurrentHashMap<Long, List<Movimento>>()
    fun movEvento(id: Long): List<Movimento> = movPorEvento.getOrPut(id) { Contas.doEvento(doEvento[id].orEmpty(), id, ordem) }

    /** Faz de uma vez as contas que as telas principais usam. */
    fun preparar() { paresGeral; liqGeral; recencia; paraBusca; eventosAbertos.forEach { movEvento(it.id) } }

    fun paresEvento(id: Long) = Saldos.pares(movEvento(id), ordem)
    fun liqEvento(id: Long) = Saldos.liquidos(movEvento(id))
    fun lancamentosDoEvento(id: Long) = doEvento[id].orEmpty().sortedByDescending { it.dataHora }
    fun pendentesDoEvento(id: Long) = Contas.pendentesDoEvento(doEvento[id].orEmpty(), id)
    fun totalGastoEvento(id: Long) = doEvento[id].orEmpty().filter { it.tipo == Tipo.GASTO }.sumOf { it.total }
    /** Quanto ainda falta acertar no evento: soma do que os devedores têm a pagar, mais os gastos ainda não pagos. */
    fun pendenteEvento(id: Long) = liqEvento(id).values.filter { it > 0 }.sum() + pendentesDoEvento(id).filter { it.semPagador }.sumOf { it.total }

    /** Quanto o evento custa para mim, e o meu saldo nele (positivo: tenho a receber). */
    fun minhaParteEvento(id: Long) = Contas.parteDe(doEvento[id].orEmpty(), euId, ordem)
    fun meuSaldoEvento(id: Long): Long = liqEvento(id)[euId] ?: 0L

    /** "Eu" primeiro, depois em ordem alfabética. */
    fun ordenar(ids: Collection<Long>): List<Long> = ids.sortedWith { a, b -> if ((a == euId) != (b == euId)) (if (a == euId) -1 else 1) else ordem.compare(a, b) }

    fun nome(id: Long): String = porId[id]?.nome ?: "?"

    /** Última vez que cada pessoa apareceu num lançamento (para a faixa de chips das recentes). */
    val recencia: Map<Long, Long> by lazy { Selecao.recencia(lancamentos) }
    val paraBusca: List<PessoaBusca> by lazy { pessoas.map { PessoaBusca(it.id, it.nome, it.apelido, it.arquivada) } }
    val eventosAbertos: List<EventoEnt> get() = eventos.filter { !it.fechado }.sortedByDescending { it.data }

    /** Se a pessoa aparece em algum lançamento, evento ou linha (não dá para apagar sem mexer no histórico). */
    fun temHistorico(id: Long): Boolean =
        lancamentos.any { id in it.pagadores || id in it.participantes } || participantes.values.any { id in it } ||
            linhas.any { it.devedor == id || it.credor == id }
}

fun Backup.paraDados(): Dados {
    val pagPor = pagadores.groupBy { it.lancamentoId }
    val partPor = participacoes.groupBy { it.lancamentoId }
    return Dados(
        pessoas, eventos, participantesEvento.groupBy { it.eventoId }.mapValues { (_, v) -> v.map { it.pessoaId }.toSet() },
        lancamentos.associate { it.id to LancamentoCompleto(it, pagPor[it.id].orEmpty(), partPor[it.id].orEmpty()) }, linhasEvento,
    )
}

fun LancamentoCompleto.paraLogica() = Lancamento(
    id = l.id, tipo = Tipo.valueOf(l.tipo), titulo = l.titulo, total = l.total, dataHora = l.dataHora, eventoId = l.eventoId,
    modo = ModoDivisao.valueOf(l.modo),
    pagadores = pagadores.associate { it.pessoaId to it.centavos },
    participantes = participacoes.associate { it.pessoaId to it.valor },
)

private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

class EstadoApp(app: Application) : AndroidViewModel(app) {
    private val dao = Banco.de(app).dao()

    /** Fotografia de todos os dados. Lida numa transação só e já com os saldos calculados, fora da linha da interface. */
    val dados: StateFlow<Dados?> = Banco.de(app).mudancas().conflate().map { b -> b.paraDados().apply { preparar() } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch { if (dao.contarEu() == 0) dao.salvarPessoa(PessoaEnt(nome = "Eu", eu = true)) }
    }

    private fun rodar(bloco: suspend () -> Unit) { viewModelScope.launch { bloco() } }

    // Pessoas
    fun salvarPessoa(p: PessoaEnt, depois: (Long) -> Unit = {}) = rodar {
        val salvo = dao.salvarPessoa(p)
        // Nome que já existe não grava de novo (salvo = -1): usa a pessoa que já está lá.
        depois(when { p.id != 0L -> p.id; salvo > 0 -> salvo; else -> dao.todasPessoas().first { it.nome == p.nome }.id })
    }
    fun apagarPessoa(id: Long) = rodar { dao.apagarPessoa(id) }

    // Lançamentos
    fun salvarLancamento(c: LancamentoCompleto) = rodar { dao.salvarLancamento(c) }
    fun apagarLancamento(id: Long) = apagarLancamentos(listOf(id))
    fun apagarLancamentos(ids: List<Long>) = rodar { dao.apagarLancamentos(ids) }

    /** Transferências marcadas como pagas: viram pagamentos (dentro do evento, se for o caso). Devolve os ids em [depois]. */
    fun marcarPagos(ts: List<Transferencia>, eventoId: Long?, depois: (List<Long>) -> Unit = {}) = rodar {
        val agora = System.currentTimeMillis()
        depois(
            dao.salvarLancamentos(
                ts.map { t ->
                    LancamentoCompleto(
                        LancamentoEnt(tipo = Tipo.PAGAMENTO.name, titulo = "Pagamento", total = t.centavos, dataHora = agora, eventoId = eventoId),
                        listOf(PagadorEnt(0, t.de, t.centavos)), listOf(ParticipacaoEnt(0, t.para, t.centavos)),
                    )
                },
            ),
        )
    }

    // Eventos
    fun salvarEvento(e: EventoEnt, participantes: Set<Long>, depois: (Long) -> Unit = {}) = rodar {
        val id = dao.salvarEvento(e).let { if (e.id != 0L) e.id else it }
        dao.inserirParticipantes(participantes.map { ParticipanteEventoEnt(id, it) })
        // A tela do evento precisa encontrá-lo nos dados: sem esperar, ela abria antes e voltava sozinha para o início.
        dados.first { d -> d != null && id in d.eventoPorId && d.participantes[id].orEmpty().containsAll(participantes) }
        depois(id)
    }
    fun adicionarParticipante(eventoId: Long, vararg pessoas: Long) = rodar { dao.inserirParticipantes(pessoas.map { ParticipanteEventoEnt(eventoId, it) }) }
    fun tirarParticipante(eventoId: Long, pessoaId: Long) = rodar { dao.tirarParticipante(eventoId, pessoaId) }
    fun apagarEvento(id: Long) = rodar { dao.apagarEvento(id) }
    /** Desfaz o apagar: devolve o evento como estava em [d], com participantes, lançamentos e linhas na conta geral. */
    fun restaurarEvento(d: Dados, e: EventoEnt) = rodar {
        dao.restaurarEvento(e, d.participantes[e.id].orEmpty().map { ParticipanteEventoEnt(e.id, it) }, d.completos.values.filter { it.l.eventoId == e.id }, d.linhas.filter { it.eventoId == e.id })
    }

    /** Fecha o evento levando o saldo que sobrou para a conta geral. Devolve as linhas (vazio = todos acertaram). */
    fun fecharEvento(d: Dados, e: EventoEnt): List<LinhaEvento> {
        val linhas = Contas.fecharEvento(d.lancamentos, e.id, d.ordem)
        rodar { dao.fecharEvento(e, linhas.map { LinhaEventoEnt(eventoId = e.id, devedor = it.devedor, credor = it.credor, centavos = it.centavos) }) }
        return linhas
    }
    fun reabrirEvento(e: EventoEnt) = rodar { dao.reabrirEvento(e) }

    // Backup
    suspend fun exportar(): String = json.encodeToString(Backup.serializer(), dao.tudo())

    /** Troca todos os dados pelos do backup, numa transação só. Devolve os dados de antes, para desfazer. */
    suspend fun importar(b: Backup): Backup = dao.trocarTudo(b)
}

/** Lê e confere um arquivo de backup; lança erro com mensagem em português se não der para usar. */
fun lerBackup(texto: String): Backup {
    val b = try { json.decodeFromString(Backup.serializer(), texto.removePrefix("\uFEFF")) } catch (e: Exception) {
        throw IllegalArgumentException("Este arquivo não é um backup do Racha Conta.")
    }
    require(b.app == "RachaConta") { "Este arquivo não é um backup do Racha Conta." }
    require(b.versao <= Backup.VERSAO) { "Este backup é de uma versão mais nova do app. Atualize o Racha Conta e tente de novo." }
    require(b.pessoas.count { it.eu } == 1) { "O backup está incompleto: falta a pessoa \"Eu\"." }
    // Um dado que o app não entende passaria pela importação e o impediria de abrir depois: melhor recusar aqui.
    val pessoas = b.pessoas.map { it.id }.toSet(); val eventos = b.eventos.map { it.id }.toSet(); val lancamentos = b.lancamentos.map { it.id }.toSet()
    val inteiro = pessoas.size == b.pessoas.size && b.pessoas.distinctBy { it.nome }.size == b.pessoas.size && eventos.size == b.eventos.size &&
        lancamentos.size == b.lancamentos.size &&
        b.lancamentos.all { l -> Tipo.entries.any { it.name == l.tipo } && ModoDivisao.entries.any { it.name == l.modo } && l.total >= 0 && (l.eventoId == null || l.eventoId in eventos) } &&
        b.pagadores.all { it.pessoaId in pessoas } && b.participacoes.all { it.pessoaId in pessoas } &&
        b.participantesEvento.all { it.pessoaId in pessoas && it.eventoId in eventos } &&
        b.linhasEvento.all { it.eventoId in eventos && it.devedor in pessoas && it.credor in pessoas }
    require(inteiro) { "O backup está danificado e não foi importado. Seus dados continuam como estavam." }
    // Sobras de lançamentos que não existem mais não mudam nada: ficam de fora.
    return b.copy(pagadores = b.pagadores.filter { it.lancamentoId in lancamentos }, participacoes = b.participacoes.filter { it.lancamentoId in lancamentos })
}

/** Acerto de um conjunto de movimentos nos dois modos. */
fun acertoDireto(pares: List<SaldoPar>) = Acerto.direto(pares)
fun acertoOtimizado(liq: Map<Long, Long>, ordem: Ordem) = Acerto.otimizado(liq, ordem)
