package io.github.andrexagris.rachaconta

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import io.github.andrexagris.rachaconta.dados.Backup
import io.github.andrexagris.rachaconta.dados.Banco
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.MIGRACAO_1_2
import io.github.andrexagris.rachaconta.dados.MIGRACAO_2_3
import io.github.andrexagris.rachaconta.dados.PessoaEnt
import io.github.andrexagris.rachaconta.dados.lerBackup
import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.logica.Divisao
import io.github.andrexagris.rachaconta.logica.Tipo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Quem vem da 0.5.0. Os arquivos em resources/v0.5.0 foram gravados pelo código daquela versão: o banco (versão 2, com
 * dados), o backup dele e o valor de cada parte, dívida e saldo que ela calculava.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class MigracaoTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun recurso(nome: String) = javaClass.getResourceAsStream("/v0.5.0/$nome")!!
    private val contasAntigas get() = recurso("contas-v0.5.0.txt").bufferedReader().readText()

    private fun contas(d: Dados) = (
        d.lancamentos.sortedBy { it.id }.flatMap { l ->
            Divisao.partes(l, d.ordem).toSortedMap().map { "parte ${l.id} ${it.key} ${it.value}" } +
                Divisao.movimentos(l, d.ordem).map { "divida ${l.id} ${it.devedor} ${it.credor} ${it.centavos}" }.sorted()
        } + d.paresGeral.map { "par ${it.devedor} ${it.credor} ${it.centavos}" }.sorted() + d.liqEvento(2).toSortedMap().map { "evento ${it.key} ${it.value}" }
        ).joinToString("\n")

    private fun bancoAntigo(nome: String) = app.getDatabasePath(nome).also { f -> f.parentFile!!.mkdirs(); recurso("rachaconta-v2.db").use { e -> f.outputStream().use { e.copyTo(it) } } }
    private fun abrir(nome: String) = Room.databaseBuilder(app, Banco::class.java, nome).addMigrations(MIGRACAO_1_2, MIGRACAO_2_3).build()

    @Test fun bancoDa050MigraSemMudarNenhumValor() = runBlocking {
        val f = bancoAntigo("v2.db")
        SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).use { assertEquals(2, it.version); assertTrue(colunas(it, "pessoa").contains("canal")) }
        val b = abrir("v2.db"); val tudo = b.dao().tudo(); val d = tudo.paraDados()
        assertEquals(contasAntigas, contas(d))
        // As mesmas pessoas, eventos e lançamentos que o backup feito pela 0.5.0.
        val antigo = lerBackup(recurso("backup-v0.5.0.json").bufferedReader().readText())
        assertEquals(antigo.pessoas.toSet(), tudo.pessoas.toSet()); assertEquals(antigo.lancamentos.toSet(), tudo.lancamentos.toSet()); assertEquals(antigo.participacoes.toSet(), tudo.participacoes.toSet())
        assertEquals(antigo.eventos.toSet(), tudo.eventos.toSet()); assertEquals(antigo.pagadores.toSet(), tudo.pagadores.toSet()); assertEquals(antigo.linhasEvento.toSet(), tudo.linhasEvento.toSet())
        assertEquals(9, tudo.pessoas.size); assertEquals(14, tudo.lancamentos.size); assertEquals("eu@exemplo.com", d.eu?.pix)
        // O banco migrado continua gravando.
        assertTrue(b.dao().salvarPessoa(PessoaEnt(nome = "Igor")) > 9); assertEquals(-1L, b.dao().salvarPessoa(PessoaEnt(nome = "Ana")))
        b.close()
        SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).use { assertEquals(3, it.version); assertFalse(colunas(it, "pessoa").contains("canal")) }
    }

    /** Todo gasto antigo com centavo sobrando tem a escolha gravada, e mudar o nome de alguém não muda mais o valor dele. */
    @Test fun escolhaAntigaFicaGravada() = runBlocking {
        bancoAntigo("v2n.db"); val b = abrir("v2n.db"); val d = b.dao().tudo().paraDados()
        for (l in d.lancamentos.filter { it.tipo == Tipo.GASTO }) assertEquals(l.titulo, Divisao.sobras(l.total, l.modo, l.participantes, d.ordem), l.sobras.takeIf { l.modo.name != "VALORES" } ?: emptyMap<Long, Long>())
        assertTrue(d.lancamentos.any { it.sobras.values.any { v -> v > 1 } })
        val antes = d.lancamentos.associate { it.id to Divisao.partes(it, d.ordem) }
        b.dao().salvarPessoa(d.porId.getValue(2).copy(nome = "Zulmira"))
        val depois = b.dao().tudo().paraDados(); assertEquals(antes, depois.lancamentos.associate { it.id to Divisao.partes(it, depois.ordem) })
        b.close()
    }

    /** O backup em JSON da 0.5.0, com o campo "canal" preenchido, abre com os mesmos valores. */
    @Test fun backupDa050AbreComOsMesmosValores() {
        val texto = recurso("backup-v0.5.0.json").bufferedReader().readText()
        assertTrue(texto.contains("\"canal\": \"whatsapp\""))
        val b: Backup = lerBackup(texto); assertEquals(contasAntigas, contas(b.paraDados())); assertEquals(9, b.pessoas.size)
    }

    /** Da primeira versão (sem a chave Pix) direto para a atual. */
    @Test fun migracaoDaVersao1PreservaTudo() = runBlocking {
        val f = bancoAntigo("v1.db")
        SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("CREATE TABLE p (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nome` TEXT NOT NULL, `apelido` TEXT, `telefone` TEXT, `eu` INTEGER NOT NULL, `arquivada` INTEGER NOT NULL, `canal` TEXT)")
            it.execSQL("INSERT INTO p SELECT id, nome, apelido, telefone, eu, arquivada, canal FROM pessoa"); it.execSQL("DROP TABLE pessoa"); it.execSQL("ALTER TABLE p RENAME TO pessoa")
            it.execSQL("CREATE UNIQUE INDEX `index_pessoa_nome` ON `pessoa` (`nome`)"); it.version = 1
        }
        val b = abrir("v1.db"); val d = b.dao().tudo().paraDados(); b.close()
        assertEquals(contasAntigas, contas(d)); assertEquals(null, d.eu?.pix); assertEquals("Aninha", d.porId.getValue(2).apelido)
    }

    private fun colunas(db: SQLiteDatabase, tabela: String): List<String> =
        db.rawQuery("PRAGMA table_info($tabela)", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }
}
