package io.github.andrexagris.rachaconta.dados

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import io.github.andrexagris.rachaconta.logica.Divisao
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Ordem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "pessoa", indices = [Index(value = ["nome"], unique = true)])
data class PessoaEnt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val apelido: String? = null,
    val telefone: String? = null,
    /** A pessoa fixa "Eu", criada na instalação. */
    val eu: Boolean = false,
    val arquivada: Boolean = false,
    /** Só na pessoa "Eu": a chave Pix, guardada como texto para ir nas mensagens de cobrança. */
    val pix: String? = null,
)

@Serializable
@Entity(tableName = "evento")
data class EventoEnt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val data: Long,
    val fechado: Boolean = false,
    /** Identifica o rolê nos arquivos mandados para outro celular, para avisar se o mesmo chegar de novo. */
    val codigo: String? = null,
)

@Serializable
@Entity(tableName = "participante_evento", primaryKeys = ["eventoId", "pessoaId"])
data class ParticipanteEventoEnt(val eventoId: Long, val pessoaId: Long)

@Serializable
@Entity(tableName = "lancamento", indices = [Index("eventoId"), Index(value = ["recorrenciaId", "periodo"], unique = true)])
data class LancamentoEnt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** GASTO, PAGAMENTO ou DIVIDA. */
    val tipo: String,
    val titulo: String,
    val total: Long,
    val dataHora: Long,
    val eventoId: Long? = null,
    /** IGUAL, VALORES ou PARTES. */
    val modo: String = "IGUAL",
    val observacao: String? = null,
    /** Nome do arquivo da foto na pasta de fotos do app (ver [Fotos]). */
    val foto: String? = null,
    /** A recorrência que lançou este gasto e o dia do período (dias desde 1970): o mesmo período não entra duas vezes. */
    val recorrenciaId: Long? = null,
    val periodo: Long? = null,
)

@Serializable
@Entity(tableName = "pagador", primaryKeys = ["lancamentoId", "pessoaId"])
data class PagadorEnt(val lancamentoId: Long, val pessoaId: Long, val centavos: Long)

@Serializable
@Entity(tableName = "participacao", primaryKeys = ["lancamentoId", "pessoaId"])
data class ParticipacaoEnt(
    val lancamentoId: Long, val pessoaId: Long, val valor: Long,
    /** Centavos da sobra da divisão que ficaram com esta pessoa: a escolha do rodízio, gravada no gasto. */
    @ColumnInfo(defaultValue = "0") val sobra: Long = 0,
)

@Serializable
@Entity(tableName = "linha_evento", indices = [Index("eventoId")])
data class LinhaEventoEnt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventoId: Long,
    val devedor: Long,
    val credor: Long,
    val centavos: Long,
)

/** Um gasto que se repete. As datas são dias desde 1970 (LocalDate.toEpochDay). */
@Serializable
@Entity(tableName = "recorrencia")
data class RecorrenciaEnt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val titulo: String,
    val total: Long,
    /** IGUAL, VALORES ou PARTES. */
    val modo: String = "IGUAL",
    val observacao: String? = null,
    /** DIA, SEMANA, MES ou ANO; repete a cada [cada] deles. */
    val intervalo: String,
    val cada: Int = 1,
    val inicio: Long,
    /** Hora dos lançamentos, em minutos desde a meia-noite. */
    val minuto: Int = 720,
    /** Último dia em que ainda lança; null = sem fim. */
    val fim: Long? = null,
    /** Quantos períodos, contados do início, já foram resolvidos (lançados ou pulados na pausa). */
    val feitas: Int = 0,
    /** O último período lançado: nada é lançado nele nem antes dele, mesmo que as datas sejam editadas. */
    val ultimo: Long? = null,
    val pausada: Boolean = false,
    /** Foto escolhida ao criar com data no futuro: vai para o primeiro lançamento. */
    val foto: String? = null,
)

/** Uma pessoa de um gasto recorrente: [pago] se ela paga (centavos), [valor] se entra na divisão. */
@Serializable
@Entity(tableName = "recorrencia_pessoa", primaryKeys = ["recorrenciaId", "pessoaId"])
data class RecorrenciaPessoaEnt(val recorrenciaId: Long, val pessoaId: Long, val pago: Long? = null, val valor: Long? = null)

@Serializable
data class RecorrenciaCompleta(val r: RecorrenciaEnt, val pessoas: List<RecorrenciaPessoaEnt>)

/** Um lançamento completo, como é salvo e restaurado (inclusive no Desfazer). */
@Serializable
data class LancamentoCompleto(val l: LancamentoEnt, val pagadores: List<PagadorEnt>, val participacoes: List<ParticipacaoEnt>)

@Serializable
data class Backup(
    val app: String = "RachaConta",
    val versao: Int = VERSAO,
    val pessoas: List<PessoaEnt>,
    val eventos: List<EventoEnt>,
    val participantesEvento: List<ParticipanteEventoEnt>,
    val lancamentos: List<LancamentoEnt>,
    val pagadores: List<PagadorEnt>,
    val participacoes: List<ParticipacaoEnt>,
    val linhasEvento: List<LinhaEventoEnt>,
    val recorrencias: List<RecorrenciaEnt> = emptyList(),
    val recorrenciaPessoas: List<RecorrenciaPessoaEnt> = emptyList(),
) {
    companion object {
        /** Versão do formato do arquivo: suba se um app antigo não puder ler o novo. A 2 trouxe o rodízio, fotos e recorrências. */
        const val VERSAO = 2
    }
}

@Dao
interface Dao_ {
    @Query("SELECT COUNT(*) FROM pessoa WHERE eu = 1") suspend fun contarEu(): Int
    @Query("SELECT * FROM pessoa") suspend fun todasPessoas(): List<PessoaEnt>
    @Query("SELECT * FROM evento") suspend fun todosEventos(): List<EventoEnt>
    @Query("SELECT * FROM participante_evento") suspend fun todosParticipantes(): List<ParticipanteEventoEnt>
    @Query("SELECT * FROM lancamento") suspend fun todosLancamentos(): List<LancamentoEnt>
    @Query("SELECT * FROM pagador") suspend fun todosPagadores(): List<PagadorEnt>
    @Query("SELECT * FROM participacao") suspend fun todasParticipacoes(): List<ParticipacaoEnt>
    @Query("SELECT * FROM linha_evento") suspend fun todasLinhas(): List<LinhaEventoEnt>
    @Query("SELECT * FROM recorrencia") suspend fun todasRecorrencias(): List<RecorrenciaEnt>
    @Query("SELECT * FROM recorrencia_pessoa") suspend fun todasRecorrenciaPessoas(): List<RecorrenciaPessoaEnt>

    @Query("SELECT foto FROM lancamento WHERE foto IS NOT NULL UNION SELECT foto FROM recorrencia WHERE foto IS NOT NULL") suspend fun fotosUsadas(): List<String>

    @Upsert suspend fun salvarPessoa(p: PessoaEnt): Long
    @Query("DELETE FROM pessoa WHERE id = :id") suspend fun apagarPessoa(id: Long)

    @Upsert suspend fun salvarEvento(e: EventoEnt): Long
    @Query("DELETE FROM evento WHERE id = :id") suspend fun apagarEventoSo(id: Long)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun inserirParticipantes(p: List<ParticipanteEventoEnt>)
    @Query("DELETE FROM participante_evento WHERE eventoId = :eventoId AND pessoaId = :pessoaId") suspend fun tirarParticipante(eventoId: Long, pessoaId: Long)
    @Query("DELETE FROM participante_evento WHERE eventoId = :eventoId") suspend fun tirarParticipantes(eventoId: Long)

    @Upsert suspend fun salvarLancamentoSo(l: LancamentoEnt): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun inserirPagadores(p: List<PagadorEnt>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun inserirParticipacoes(p: List<ParticipacaoEnt>)
    @Query("DELETE FROM pagador WHERE lancamentoId = :id") suspend fun apagarPagadores(id: Long)
    @Query("DELETE FROM participacao WHERE lancamentoId = :id") suspend fun apagarParticipacoes(id: Long)
    @Query("DELETE FROM lancamento WHERE id = :id") suspend fun apagarLancamentoSo(id: Long)
    @Query("SELECT * FROM lancamento WHERE eventoId = :eventoId") suspend fun lancamentosDoEvento(eventoId: Long): List<LancamentoEnt>

    @Upsert suspend fun salvarRecorrenciaSo(r: RecorrenciaEnt): Long
    @Insert suspend fun inserirRecorrenciaPessoas(p: List<RecorrenciaPessoaEnt>)
    @Query("DELETE FROM recorrencia_pessoa WHERE recorrenciaId = :id") suspend fun apagarRecorrenciaPessoas(id: Long)
    @Query("DELETE FROM recorrencia WHERE id = :id") suspend fun apagarRecorrenciaSo(id: Long)
    @Query("SELECT COUNT(*) FROM lancamento WHERE recorrenciaId = :id AND periodo = :periodo") suspend fun contarPeriodo(id: Long, periodo: Long): Int

    @Insert suspend fun inserirLinhas(l: List<LinhaEventoEnt>)
    @Query("DELETE FROM linha_evento WHERE eventoId = :eventoId") suspend fun apagarLinhas(eventoId: Long)

    @Insert suspend fun inserirPessoas(p: List<PessoaEnt>)
    @Insert suspend fun inserirEventos(e: List<EventoEnt>)
    @Insert suspend fun inserirLancamentos(l: List<LancamentoEnt>)
    @Insert suspend fun inserirRecorrencias(r: List<RecorrenciaEnt>)
    @Query("DELETE FROM pessoa") suspend fun limparPessoas()
    @Query("DELETE FROM evento") suspend fun limparEventos()
    @Query("DELETE FROM participante_evento") suspend fun limparParticipantes()
    @Query("DELETE FROM lancamento") suspend fun limparLancamentos()
    @Query("DELETE FROM pagador") suspend fun limparPagadores()
    @Query("DELETE FROM participacao") suspend fun limparParticipacoes()
    @Query("DELETE FROM linha_evento") suspend fun limparLinhas()
    @Query("DELETE FROM recorrencia") suspend fun limparRecorrencias()
    @Query("DELETE FROM recorrencia_pessoa") suspend fun limparRecorrenciaPessoas()

    /** Todas as tabelas de uma vez, na mesma transação: nunca um lançamento sem os pagadores dele. */
    @Transaction
    suspend fun tudo() = Backup(
        pessoas = todasPessoas(), eventos = todosEventos(), participantesEvento = todosParticipantes(), lancamentos = todosLancamentos(),
        pagadores = todosPagadores(), participacoes = todasParticipacoes(), linhasEvento = todasLinhas(),
        recorrencias = todasRecorrencias(), recorrenciaPessoas = todasRecorrenciaPessoas(),
    )

    /** Salva o lançamento com pagadores e participantes, trocando os antigos. Devolve o id. */
    @Transaction
    suspend fun salvarLancamento(c: LancamentoCompleto): Long {
        val id = if (c.l.id == 0L) salvarLancamentoSo(c.l) else { salvarLancamentoSo(c.l); c.l.id }
        apagarPagadores(id); apagarParticipacoes(id)
        inserirPagadores(c.pagadores.map { it.copy(lancamentoId = id) })
        inserirParticipacoes(c.participacoes.map { it.copy(lancamentoId = id) })
        return id
    }

    @Transaction
    suspend fun apagarLancamento(id: Long) { apagarPagadores(id); apagarParticipacoes(id); apagarLancamentoSo(id) }

    @Transaction
    suspend fun salvarLancamentos(cs: List<LancamentoCompleto>): List<Long> = cs.map { salvarLancamento(it) }

    @Transaction
    suspend fun apagarLancamentos(ids: List<Long>) = ids.forEach { apagarLancamento(it) }

    @Transaction
    suspend fun salvarRecorrencia(c: RecorrenciaCompleta): Long {
        val id = salvarRecorrenciaSo(c.r).let { if (c.r.id != 0L) c.r.id else it }
        apagarRecorrenciaPessoas(id); inserirRecorrenciaPessoas(c.pessoas.map { it.copy(recorrenciaId = id) })
        return id
    }

    /** Salva a recorrência e o gasto que é o primeiro período dela. */
    @Transaction
    suspend fun salvarComRecorrencia(l: LancamentoCompleto, c: RecorrenciaCompleta) {
        val id = salvarRecorrencia(c)
        salvarLancamento(l.copy(l = l.l.copy(recorrenciaId = id, periodo = c.r.inicio)))
    }

    /** Apaga só a recorrência: os gastos que ela já lançou continuam. */
    @Transaction
    suspend fun apagarRecorrencia(id: Long) { apagarRecorrenciaPessoas(id); apagarRecorrenciaSo(id) }

    /** Lança os períodos das recorrências que já chegaram até [hoje] (dia desde 1970), sem repetir nenhum. Devolve quantos. */
    @Transaction
    suspend fun lancarRecorrentes(hoje: Long): Int {
        val ativas = todasRecorrencias().filter { !it.pausada && it.repeticao().proxima(it.feitas)?.let { d -> d.toEpochDay() <= hoje } == true }
        if (ativas.isEmpty()) return 0
        val d = tudo().paraDados()
        val historico = d.lancamentos.toMutableList()
        var lancados = 0
        for (r in ativas.sortedBy { it.id }) {
            val pessoas = d.recorrencias.getValue(r.id).pessoas
            var atual = r
            for (dia in r.repeticao().devidas(r.feitas, java.time.LocalDate.ofEpochDay(hoje))) {
                val periodo = dia.toEpochDay()
                if ((atual.ultimo ?: Long.MIN_VALUE) < periodo && contarPeriodo(r.id, periodo) == 0) {
                    val c = atual.lancamento(pessoas, periodo, historico, d.ordem)
                    val id = salvarLancamento(c)
                    historico += c.copy(l = c.l.copy(id = id)).paraLogica()
                    atual = atual.copy(ultimo = periodo, foto = null); lancados++
                }
                atual = atual.copy(feitas = atual.feitas + 1)
            }
            salvarRecorrenciaSo(atual)
        }
        return lancados
    }

    /** Põe um rolê recebido por arquivo, com as pessoas novas ([novas]: posição no arquivo → pessoa). Ver [RoleArquivo]. */
    @Transaction
    suspend fun importarRole(role: RoleArquivo, existentes: Map<Int, Long>, novas: Map<Int, PessoaEnt>): RoleImportado {
        val criadas = novas.mapValues { salvarPessoa(it.value).also { id -> check(id > 0) { "nome repetido" } } }
        val ids = existentes + criadas
        val evento = salvarEvento(EventoEnt(nome = role.nome, data = role.data, codigo = role.codigo))
        inserirParticipantes(role.envolvidos().map { ParticipanteEventoEnt(evento, ids.getValue(it)) })
        salvarLancamentos(role.lancamentos.map { it.paraBanco(evento, ids) })
        return RoleImportado(evento, criadas.values.toList())
    }

    /** O código do evento, criado na primeira vez que ele é mandado. */
    @Transaction
    suspend fun codigoDoEvento(id: Long, novo: () -> String): String {
        val e = todosEventos().first { it.id == id }
        return e.codigo ?: novo().also { salvarEvento(e.copy(codigo = it)) }
    }

    /** Desfaz a importação de um rolê: apaga o evento e as pessoas criadas por ela que ficaram sem uso. */
    @Transaction
    suspend fun desfazerRole(i: RoleImportado) {
        apagarEvento(i.eventoId)
        val d = tudo().paraDados()
        for (p in i.pessoas) if (!d.temHistorico(p)) apagarPessoa(p)
    }

    @Transaction
    suspend fun fecharEvento(e: EventoEnt, linhas: List<LinhaEventoEnt>) {
        apagarLinhas(e.id); inserirLinhas(linhas); salvarEvento(e.copy(fechado = true))
    }

    @Transaction
    suspend fun reabrirEvento(e: EventoEnt) { apagarLinhas(e.id); salvarEvento(e.copy(fechado = false)) }

    /** Apaga o evento e tudo o que foi lançado nele. */
    @Transaction
    suspend fun apagarEvento(id: Long) {
        for (l in lancamentosDoEvento(id)) apagarLancamento(l.id)
        apagarLinhas(id); tirarParticipantes(id); apagarEventoSo(id)
    }

    @Transaction
    suspend fun restaurarEvento(e: EventoEnt, participantes: List<ParticipanteEventoEnt>, lancamentos: List<LancamentoCompleto>, linhas: List<LinhaEventoEnt>) {
        salvarEvento(e); inserirParticipantes(participantes); salvarLancamentos(lancamentos)
        apagarLinhas(e.id); inserirLinhas(linhas)
    }

    @Transaction
    suspend fun trocarTudo(b: Backup): Backup { val antes = tudo(); restaurar(b); return antes }

    @Transaction
    suspend fun restaurar(b: Backup) {
        limparPagadores(); limparParticipacoes(); limparLancamentos(); limparLinhas(); limparParticipantes(); limparEventos(); limparPessoas(); limparRecorrenciaPessoas(); limparRecorrencias()
        inserirPessoas(b.pessoas); inserirEventos(b.eventos); inserirParticipantes(b.participantesEvento)
        inserirLancamentos(b.lancamentos); inserirPagadores(b.pagadores); inserirParticipacoes(b.participacoes); inserirLinhas(b.linhasEvento)
        inserirRecorrencias(b.recorrencias); inserirRecorrenciaPessoas(b.recorrenciaPessoas)
    }
}

/** Versão 2: chave Pix na pessoa (usada só no "Eu"). */
val MIGRACAO_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE pessoa ADD COLUMN pix TEXT") }
}

/**
 * Versão 3: sai a coluna "canal" da pessoa; entram a observação e a foto do gasto, os gastos recorrentes, o código do
 * evento e quem ficou com o centavo que sobrou. Os gastos que já existem ficam com a escolha da regra antiga gravada, e
 * por isso nenhum muda de valor.
 */
val MIGRACAO_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // O SQLite do Android 13 e anteriores não garante o DROP COLUMN: a tabela é refeita sem a coluna.
        db.execSQL("CREATE TABLE IF NOT EXISTS `pessoa_nova` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nome` TEXT NOT NULL, `apelido` TEXT, `telefone` TEXT, `eu` INTEGER NOT NULL, `arquivada` INTEGER NOT NULL, `pix` TEXT)")
        db.execSQL("INSERT INTO `pessoa_nova` (id, nome, apelido, telefone, eu, arquivada, pix) SELECT id, nome, apelido, telefone, eu, arquivada, pix FROM `pessoa`")
        db.execSQL("DROP TABLE `pessoa`")
        db.execSQL("ALTER TABLE `pessoa_nova` RENAME TO `pessoa`")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pessoa_nome` ON `pessoa` (`nome`)")
        db.execSQL("ALTER TABLE `evento` ADD COLUMN `codigo` TEXT")
        db.execSQL("ALTER TABLE `lancamento` ADD COLUMN `observacao` TEXT")
        db.execSQL("ALTER TABLE `lancamento` ADD COLUMN `foto` TEXT")
        db.execSQL("ALTER TABLE `lancamento` ADD COLUMN `recorrenciaId` INTEGER")
        db.execSQL("ALTER TABLE `lancamento` ADD COLUMN `periodo` INTEGER")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_lancamento_recorrenciaId_periodo` ON `lancamento` (`recorrenciaId`, `periodo`)")
        db.execSQL("ALTER TABLE `participacao` ADD COLUMN `sobra` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE IF NOT EXISTS `recorrencia` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `titulo` TEXT NOT NULL, `total` INTEGER NOT NULL, `modo` TEXT NOT NULL, `observacao` TEXT, `intervalo` TEXT NOT NULL, `cada` INTEGER NOT NULL, `inicio` INTEGER NOT NULL, `minuto` INTEGER NOT NULL, `fim` INTEGER, `feitas` INTEGER NOT NULL, `ultimo` INTEGER, `pausada` INTEGER NOT NULL, `foto` TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `recorrencia_pessoa` (`recorrenciaId` INTEGER NOT NULL, `pessoaId` INTEGER NOT NULL, `pago` INTEGER, `valor` INTEGER, PRIMARY KEY(`recorrenciaId`, `pessoaId`))")
        gravarSobrasAntigas(db)
    }

    private fun gravarSobrasAntigas(db: SupportSQLiteDatabase) {
        val nomes = HashMap<Long, String>()
        db.query("SELECT id, nome FROM pessoa").use { while (it.moveToNext()) nomes[it.getLong(0)] = it.getString(1) }
        val partes = HashMap<Long, MutableMap<Long, Long>>()
        db.query("SELECT lancamentoId, pessoaId, valor FROM participacao").use { while (it.moveToNext()) partes.getOrPut(it.getLong(0)) { mutableMapOf() }[it.getLong(1)] = it.getLong(2) }
        val ordem = Ordem(nomes)
        db.query("SELECT id, total, modo FROM lancamento").use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0); val modo = ModoDivisao.entries.firstOrNull { it.name == c.getString(2) } ?: continue
                for ((pessoa, v) in Divisao.sobras(c.getLong(1), modo, partes[id].orEmpty(), ordem))
                    db.execSQL("UPDATE participacao SET sobra = ? WHERE lancamentoId = ? AND pessoaId = ?", arrayOf<Any>(v, id, pessoa))
            }
        }
    }
}

@Database(
    entities = [PessoaEnt::class, EventoEnt::class, ParticipanteEventoEnt::class, LancamentoEnt::class, PagadorEnt::class, ParticipacaoEnt::class, LinhaEventoEnt::class, RecorrenciaEnt::class, RecorrenciaPessoaEnt::class],
    version = 3,
    exportSchema = true,
)
abstract class Banco : RoomDatabase() {
    abstract fun dao(): Dao_

    /** Os dados inteiros, de novo a cada mudança em qualquer tabela. */
    fun mudancas(): Flow<Backup> = invalidationTracker.createFlow(
        "pessoa", "evento", "participante_evento", "lancamento", "pagador", "participacao", "linha_evento", "recorrencia", "recorrencia_pessoa",
    ).map { dao().tudo() }

    companion object {
        @Volatile private var instancia: Banco? = null
        fun de(contexto: Context): Banco = instancia ?: synchronized(this) {
            instancia ?: Room.databaseBuilder(contexto.applicationContext, Banco::class.java, "rachaconta.db").addMigrations(MIGRACAO_1_2, MIGRACAO_2_3).build().also { instancia = it }
        }
    }
}
