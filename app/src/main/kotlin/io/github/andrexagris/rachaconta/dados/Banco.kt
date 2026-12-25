package io.github.andrexagris.rachaconta.dados

import android.content.Context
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
    /** App salvo para cobrar esta pessoa: whatsapp, telegram, sms ou outro. Null pergunta a cada vez. */
    val canal: String? = null,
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
)

@Serializable
@Entity(tableName = "participante_evento", primaryKeys = ["eventoId", "pessoaId"])
data class ParticipanteEventoEnt(val eventoId: Long, val pessoaId: Long)

@Serializable
@Entity(tableName = "lancamento", indices = [Index("eventoId")])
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
)

@Serializable
@Entity(tableName = "pagador", primaryKeys = ["lancamentoId", "pessoaId"])
data class PagadorEnt(val lancamentoId: Long, val pessoaId: Long, val centavos: Long)

@Serializable
@Entity(tableName = "participacao", primaryKeys = ["lancamentoId", "pessoaId"])
data class ParticipacaoEnt(val lancamentoId: Long, val pessoaId: Long, val valor: Long)

@Serializable
@Entity(tableName = "linha_evento", indices = [Index("eventoId")])
data class LinhaEventoEnt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventoId: Long,
    val devedor: Long,
    val credor: Long,
    val centavos: Long,
)

/** Um lançamento completo, como é salvo e restaurado (inclusive no Desfazer). */
@Serializable
data class LancamentoCompleto(val l: LancamentoEnt, val pagadores: List<PagadorEnt>, val participacoes: List<ParticipacaoEnt>)

@Serializable
data class Backup(
    val app: String = "RachaConta",
    val versao: Int = 1,
    val pessoas: List<PessoaEnt>,
    val eventos: List<EventoEnt>,
    val participantesEvento: List<ParticipanteEventoEnt>,
    val lancamentos: List<LancamentoEnt>,
    val pagadores: List<PagadorEnt>,
    val participacoes: List<ParticipacaoEnt>,
    val linhasEvento: List<LinhaEventoEnt>,
) {
    companion object {
        /** Versão do formato do arquivo: suba se um app antigo não puder ler o novo. */
        const val VERSAO = 1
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

    @Insert suspend fun inserirLinhas(l: List<LinhaEventoEnt>)
    @Query("DELETE FROM linha_evento WHERE eventoId = :eventoId") suspend fun apagarLinhas(eventoId: Long)

    @Insert suspend fun inserirPessoas(p: List<PessoaEnt>)
    @Insert suspend fun inserirEventos(e: List<EventoEnt>)
    @Insert suspend fun inserirLancamentos(l: List<LancamentoEnt>)
    @Query("DELETE FROM pessoa") suspend fun limparPessoas()
    @Query("DELETE FROM evento") suspend fun limparEventos()
    @Query("DELETE FROM participante_evento") suspend fun limparParticipantes()
    @Query("DELETE FROM lancamento") suspend fun limparLancamentos()
    @Query("DELETE FROM pagador") suspend fun limparPagadores()
    @Query("DELETE FROM participacao") suspend fun limparParticipacoes()
    @Query("DELETE FROM linha_evento") suspend fun limparLinhas()

    /** Todas as tabelas de uma vez, na mesma transação: nunca um lançamento sem os pagadores dele. */
    @Transaction
    suspend fun tudo() = Backup(
        pessoas = todasPessoas(), eventos = todosEventos(), participantesEvento = todosParticipantes(), lancamentos = todosLancamentos(),
        pagadores = todosPagadores(), participacoes = todasParticipacoes(), linhasEvento = todasLinhas(),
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
        limparPagadores(); limparParticipacoes(); limparLancamentos(); limparLinhas(); limparParticipantes(); limparEventos(); limparPessoas()
        inserirPessoas(b.pessoas); inserirEventos(b.eventos); inserirParticipantes(b.participantesEvento)
        inserirLancamentos(b.lancamentos); inserirPagadores(b.pagadores); inserirParticipacoes(b.participacoes); inserirLinhas(b.linhasEvento)
    }
}

/** Versão 2: chave Pix na pessoa (usada só no "Eu"). */
val MIGRACAO_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE pessoa ADD COLUMN pix TEXT") }
}

@Database(
    entities = [PessoaEnt::class, EventoEnt::class, ParticipanteEventoEnt::class, LancamentoEnt::class, PagadorEnt::class, ParticipacaoEnt::class, LinhaEventoEnt::class],
    version = 2,
    exportSchema = false,
)
abstract class Banco : RoomDatabase() {
    abstract fun dao(): Dao_

    /** Os dados inteiros, de novo a cada mudança em qualquer tabela. */
    fun mudancas(): Flow<Backup> = invalidationTracker.createFlow(
        "pessoa", "evento", "participante_evento", "lancamento", "pagador", "participacao", "linha_evento",
    ).map { dao().tudo() }

    companion object {
        @Volatile private var instancia: Banco? = null
        fun de(contexto: Context): Banco = instancia ?: synchronized(this) {
            instancia ?: Room.databaseBuilder(contexto.applicationContext, Banco::class.java, "rachaconta.db").addMigrations(MIGRACAO_1_2).build().also { instancia = it }
        }
    }
}
