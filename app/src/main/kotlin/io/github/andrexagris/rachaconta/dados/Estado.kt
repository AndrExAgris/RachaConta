package io.github.andrexagris.rachaconta.dados

import io.github.andrexagris.rachaconta.ui.esquecerCobrancas
import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.andrexagris.rachaconta.logica.Selecao
import io.github.andrexagris.rachaconta.logica.PessoaBusca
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** Fotografia de todos os dados, com os cálculos feitos sob demanda. */
class Dados(
    val pessoas: List<PessoaEnt>,
    val eventos: List<EventoEnt>,
    val participantes: Map<Long, Set<Long>>,
    val completos: Map<Long, LancamentoCompleto>,
    val linhas: List<LinhaEventoEnt>,
    val recorrencias: Map<Long, RecorrenciaCompleta> = emptyMap(),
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

    /** Se a pessoa aparece em algum lançamento, evento, linha ou recorrência (não dá para apagar sem mexer no histórico). */
    fun temHistorico(id: Long): Boolean =
        lancamentos.any { id in it.pagadores || id in it.participantes } || participantes.values.any { id in it } ||
            linhas.any { it.devedor == id || it.credor == id } || recorrencias.values.any { r -> r.pessoas.any { it.pessoaId == id } }
}

fun Backup.paraDados(): Dados {
    val pagPor = pagadores.groupBy { it.lancamentoId }
    val partPor = participacoes.groupBy { it.lancamentoId }
    return Dados(
        pessoas, eventos, participantesEvento.groupBy { it.eventoId }.mapValues { (_, v) -> v.map { it.pessoaId }.toSet() },
        lancamentos.associate { it.id to LancamentoCompleto(it, pagPor[it.id].orEmpty(), partPor[it.id].orEmpty()) }, linhasEvento,
        recorrenciaPessoas.groupBy { it.recorrenciaId }.let { por -> recorrencias.associate { it.id to RecorrenciaCompleta(it, por[it.id].orEmpty()) } },
    )
}

fun LancamentoCompleto.paraLogica() = Lancamento(
    id = l.id, tipo = Tipo.valueOf(l.tipo), titulo = l.titulo, total = l.total, dataHora = l.dataHora, eventoId = l.eventoId,
    modo = ModoDivisao.valueOf(l.modo),
    pagadores = pagadores.associate { it.pessoaId to it.centavos },
    participantes = participacoes.associate { it.pessoaId to it.valor },
    sobras = participacoes.filter { it.sobra > 0 }.associate { it.pessoaId to it.sobra },
)

/** Um aviso curto do app para mostrar na tela. */
data class Aviso(val texto: String, val erro: Boolean = false)

/** Um rolê recebido, já conferido, esperando a pessoa decidir se importa. */
class RoleRecebido(val role: RoleArquivo, val arquivo: File)

/** Um backup já conferido, esperando a confirmação. */
class BackupLido(val b: Backup, val arquivo: File)

/** Formulário pedido por um atalho do ícone do app. */
enum class Pedido { GASTO, PAGAMENTO }

class EstadoApp(app: Application) : AndroidViewModel(app) {
    private val banco = Banco.de(app)
    private val dao = banco.dao()
    private val contexto get() = getApplication<Application>()

    /** Fotografia de todos os dados. Lida numa transação só e já com os saldos calculados, fora da linha da interface. */
    val dados: StateFlow<Dados?> = banco.mudancas().conflate().map { b -> b.paraDados().apply { preparar() } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val filaAvisos = Channel<Aviso>(Channel.BUFFERED)
    val avisos = filaAvisos.receiveAsFlow()

    init {
        viewModelScope.launch {
            if (dao.contarEu() == 0) dao.salvarPessoa(PessoaEnt(nome = "Eu", eu = true))
            withContext(Dispatchers.IO) { Fotos.limpar(contexto, dao.fotosUsadas().toSet()); limparTemporarios(contexto) }
            Lembrete.agendar(contexto)
        }
    }

    private val _pedido = MutableStateFlow<Pedido?>(null)
    val pedido: StateFlow<Pedido?> = _pedido
    fun pedir(p: Pedido?) { _pedido.value = p }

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

    // Gastos recorrentes
    /** Lança o que já venceu. Chamado ao abrir ou voltar para o app e depois de mudar uma recorrência. */
    fun lancarRecorrentes() = rodar { lancarVencidos() }
    private suspend fun lancarVencidos() {
        // Um modelo com defeito não pode impedir o app de abrir.
        val n = try { dao.lancarRecorrentes(hoje()) } catch (e: CancellationException) { throw e } catch (e: Exception) { filaAvisos.send(Aviso("Não deu para lançar os gastos recorrentes.", erro = true)); return }
        if (n > 0) filaAvisos.send(Aviso(if (n == 1) "1 gasto recorrente lançado." else "$n gastos recorrentes lançados."))
    }
    /** [primeiro]: o gasto que já é o primeiro período (ao tornar recorrente um gasto que existe). */
    fun salvarRecorrencia(c: RecorrenciaCompleta, primeiro: LancamentoCompleto? = null) = rodar {
        if (primeiro != null) dao.salvarComRecorrencia(primeiro, c) else dao.salvarRecorrencia(c)
        lancarVencidos()
    }
    fun pausarRecorrencia(c: RecorrenciaCompleta) = rodar { dao.salvarRecorrencia(c.copy(r = c.r.copy(pausada = true))) }
    /** Volta a lançar a partir de hoje: o que passou durante a pausa não é cobrado de uma vez. */
    fun retomarRecorrencia(c: RecorrenciaCompleta) = rodar {
        dao.salvarRecorrencia(c.copy(r = c.r.copy(pausada = false, feitas = c.r.repeticao().pularAte(c.r.feitas, LocalDate.now()))))
        lancarVencidos()
    }
    fun apagarRecorrencia(id: Long) = rodar { dao.apagarRecorrencia(id) }
    fun restaurarRecorrencia(c: RecorrenciaCompleta) = rodar { dao.salvarRecorrencia(c) }

    // Fotos
    /** Comprime e guarda a imagem escolhida. Devolve o nome, ou null se não for uma imagem que dá para abrir. */
    suspend fun guardarFoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        try { Fotos.guardar(contexto) { contexto.contentResolver.openInputStream(uri) } } catch (e: Exception) { null }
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

    // Mandar um rolê
    /** Gera o arquivo do rolê para outro celular. Na primeira vez, grava no evento o código que identifica as cópias. */
    suspend fun gerarRole(eventoId: Long, meuNome: String): File = withContext(Dispatchers.IO) {
        val codigo = dao.codigoDoEvento(eventoId) { UUID.randomUUID().toString() }
        val d = dao.tudo().paraDados()
        val r = d.paraArquivo(eventoId, codigo, meuNome)
        arquivoParaMandar(contexto, r.nome, Arquivos.EXTENSAO_ROLE).also { f ->
            f.outputStream().use { Arquivos.escreverRole(contexto, r, it) }
            if (f.length() > Arquivos.MAX_ROLE) { f.delete(); throw IllegalArgumentException("Este rolê tem fotos demais para mandar num arquivo só. Use o PDF ou tire algumas fotos.") }
        }
    }

    private val _recebido = MutableStateFlow<RoleRecebido?>(null)
    val recebido: StateFlow<RoleRecebido?> = _recebido
    private val _backup = MutableStateFlow<BackupLido?>(null)
    val backup: StateFlow<BackupLido?> = _backup

    /** Abre um arquivo de fora (rolê ou backup), confere e deixa em [recebido] ou [backup] para a tela confirmar. */
    fun abrirArquivo(uri: Uri) = rodar {
        try {
            withContext(Dispatchers.IO) {
                val arq = File(pastaTemporaria(contexto, "recebidos"), "${UUID.randomUUID()}")
                try {
                    (contexto.contentResolver.openInputStream(uri) ?: throw java.io.IOException()).use { Arquivos.copiar(it, arq, Arquivos.MAX_BACKUP) }
                    when (val c = Arquivos.ler(arq)) {
                        is Conteudo.DeRole -> { require(arq.length() <= Arquivos.MAX_ROLE) { "Este rolê é grande demais para importar." }; _recebido.value = RoleRecebido(c.r, arq) }
                        is Conteudo.DeBackup -> _backup.value = BackupLido(c.b, arq)
                    }
                } catch (e: Throwable) { arq.delete(); throw e }
            }
        } catch (e: IllegalArgumentException) { filaAvisos.send(Aviso(e.message ?: "Arquivo inválido.", erro = true))
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { filaAvisos.send(Aviso("Não deu para abrir esse arquivo.", erro = true))
        } catch (e: OutOfMemoryError) { filaAvisos.send(Aviso("Este arquivo é grande demais para este celular.", erro = true)) }
    }

    fun descartarRecebido() { _recebido.value?.arquivo?.delete(); _recebido.value = null }
    fun descartarBackup() { _backup.value?.arquivo?.delete(); _backup.value = null }

    /**
     * Importa o rolê recebido como um evento novo. [ligadas]: pessoa do arquivo → pessoa daqui; as outras são criadas. Em
     * [depois], o que foi criado e quantas fotos não deram para ler.
     */
    fun importarRole(x: RoleRecebido, ligadas: Map<Int, Long>, depois: (RoleImportado?, Int) -> Unit) = rodar {
        val feito = try {
            withContext(Dispatchers.IO) {
                val fotos = Arquivos.trazerFotos(contexto, x.arquivo, x.role.fotos, recomprimir = true)
                val role = x.role.copy(lancamentos = x.role.lancamentos.map { it.copy(foto = fotos[it.foto]) })
                val d = dao.tudo().paraDados()
                val validas = ligadas.filterValues { it in d.porId }.filterKeys { it in role.envolvidos() }
                dao.importarRole(role, validas, d.nomesNovos(role, validas).mapValues { PessoaEnt(nome = it.value) }) to (x.role.fotos.size - fotos.size)
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        if (feito != null) { dados.first { it != null && feito.first.eventoId in it.eventoPorId }; descartarRecebido() }
        depois(feito?.first, feito?.second ?: 0)
    }
    fun desfazerRole(i: RoleImportado) = rodar { dao.desfazerRole(i) }

    // Backup. Tudo roda aqui, e não na tela: girar o celular ou trocar de aba no meio não deixa um arquivo pela metade.
    private val guardaBackup = app.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val _ultimoBackup = MutableStateFlow(guardaBackup.getLong("ultimo", 0L))
    /** Quando foi salvo o último backup (0: nunca). */
    val ultimoBackup: StateFlow<Long> = _ultimoBackup

    fun exportar(uri: Uri) = rodar {
        try {
            withContext(Dispatchers.IO) {
                val b = dao.tudo()
                (contexto.contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException()).use { Arquivos.escreverBackup(contexto, b, it) }
            }
            _ultimoBackup.value = System.currentTimeMillis(); guardaBackup.edit().putLong("ultimo", _ultimoBackup.value).apply()
            avisar("Backup salvo.")
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            // Um arquivo pela metade pareceria um backup bom.
            withContext(Dispatchers.IO) { try { DocumentsContract.deleteDocument(contexto.contentResolver, uri) } catch (x: Exception) { false } }
            filaAvisos.send(Aviso("Não deu para salvar o backup nesse lugar.", erro = true))
        }
    }
    suspend fun avisar(texto: String) = filaAvisos.send(Aviso(texto))

    /** O que havia antes de importar um backup, enquanto dá para desfazer. */
    class Importado(val antes: Backup, val fotosFaltando: Int)
    private val _importado = MutableStateFlow<Importado?>(null)
    val importado: StateFlow<Importado?> = _importado

    /** Troca todos os dados pelos do backup, numa transação só. */
    fun importar(x: BackupLido) = rodar {
        if (_backup.value !== x) return@rodar // segundo toque
        _backup.value = null
        try {
            val usadas = x.b.fotosUsadas()
            val fotos = withContext(Dispatchers.IO) { Arquivos.trazerFotos(contexto, x.arquivo, usadas, recomprimir = false) }
            val antes = dao.trocarTudo(
                x.b.copy(lancamentos = x.b.lancamentos.map { it.copy(foto = fotos[it.foto]) }, recorrencias = x.b.recorrencias.map { it.copy(foto = fotos[it.foto]) }),
            )
            Lembrete.esquecerAvisos(contexto); esquecerCobrancas(contexto)
            _importado.value = Importado(antes, usadas.size - fotos.size)
            lancarVencidos()
        } catch (e: CancellationException) { throw e
        } catch (e: SemEspaco) { filaAvisos.send(Aviso("${e.message} Nada foi importado.", erro = true))
        } catch (e: Exception) { filaAvisos.send(Aviso("O backup está danificado e não foi importado. Seus dados continuam como estavam.", erro = true))
        } finally { x.arquivo.delete() }
    }
    fun desfazerImportacao() = rodar { _importado.value?.let { dao.trocarTudo(it.antes); Lembrete.esquecerAvisos(contexto); esquecerCobrancas(contexto) }; _importado.value = null }
    fun esquecerImportacao() { _importado.value = null }
}

/** Pasta de arquivos temporários (na área que o Android pode limpar). */
fun pastaTemporaria(contexto: Context, nome: String) = File(contexto.cacheDir, nome).apply { mkdirs() }

/** Um arquivo para compartilhar, com o nome do rolê: "churrasco-na-praia.pdf". Cada um na sua pasta, para não trocar o de um envio em curso. */
fun arquivoParaMandar(contexto: Context, nome: String, extensao: String): File {
    val limpo = Selecao.normalizar(nome).replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "role" }
    return File(File(pastaTemporaria(contexto, "compartilhar"), UUID.randomUUID().toString()).apply { mkdirs() }, limpo + extensao)
}

/** Apaga os temporários de mais de um dia. */
fun limparTemporarios(contexto: Context, agora: Long = System.currentTimeMillis()) {
    for (p in listOf("compartilhar", "recebidos", "camera")) File(contexto.cacheDir, p).listFiles().orEmpty().filter { agora - it.lastModified() > 86_400_000L }.forEach { it.deleteRecursively() }
}
