package io.github.andrexagris.rachaconta

import androidx.room.Room
import io.github.andrexagris.rachaconta.dados.Backup
import io.github.andrexagris.rachaconta.dados.Banco
import io.github.andrexagris.rachaconta.dados.MIGRACAO_1_2
import io.github.andrexagris.rachaconta.dados.PagadorEnt
import io.github.andrexagris.rachaconta.dados.lerBackup
import io.github.andrexagris.rachaconta.dados.paraDados
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class BancoTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun texto(b: Backup) = Json { encodeDefaults = true }.encodeToString(Backup.serializer(), b)
    private fun recusado(b: Backup) = assertThrows(IllegalArgumentException::class.java) { lerBackup(texto(b)) }.message!!

    /** Quem vem da primeira versão (sem a coluna da chave Pix) atualiza sem perder nada. */
    @Test fun migracaoDaVersao1PreservaTudo() {
        val cheio = Exemplo.cheio.copy(pessoas = Exemplo.cheio.pessoas.map { it.copy(pix = null) })
        val novo = Room.databaseBuilder(app, Banco::class.java, "novo.db").build()
        runBlocking { novo.dao().restaurar(cheio) }
        // Monta o banco da versão 1 copiando as tabelas de hoje, sem a coluna que a versão 2 trouxe.
        val velho = app.openOrCreateDatabase("velho.db", 0, null)
        velho.execSQL("ATTACH DATABASE '${app.getDatabasePath("novo.db").path}' AS n")
        val esquema = mutableListOf<Triple<String, String, String>>()
        velho.rawQuery("SELECT type, name, sql FROM n.sqlite_master WHERE sql IS NOT NULL AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'room_%' AND name NOT LIKE 'android_%' ORDER BY type DESC", null)
            .use { while (it.moveToNext()) esquema += Triple(it.getString(0), it.getString(1), it.getString(2)) }
        for ((tipo, nome, sql) in esquema) {
            velho.execSQL(sql.replace(", `pix` TEXT", ""))
            if (tipo == "table") {
                val colunas = mutableListOf<String>()
                velho.rawQuery("PRAGMA main.table_info(`$nome`)", null).use { while (it.moveToNext()) colunas += "`${it.getString(1)}`" }
                velho.execSQL("INSERT INTO main.`$nome` SELECT ${colunas.joinToString()} FROM n.`$nome`")
            }
        }
        assertTrue(esquema.any { it.third.contains("`pix`") })
        velho.version = 1; velho.close(); novo.close()
        val aberto = Room.databaseBuilder(app, Banco::class.java, "velho.db").addMigrations(MIGRACAO_1_2).build()
        val lido = runBlocking { aberto.dao().tudo() }; aberto.close()
        assertEquals(cheio, lido)
        assertEquals(cheio.paraDados().liqGeral, lido.paraDados().liqGeral)
    }

    @Test fun importarDevolveOsDadosDeAntes() = runBlocking {
        val b = Room.inMemoryDatabaseBuilder(app, Banco::class.java).build(); val dao = b.dao()
        dao.restaurar(Exemplo.cheio)
        val pequeno = Exemplo.backup(Exemplo.pessoas.take(2))
        val antes = dao.trocarTudo(pequeno)
        assertEquals(pequeno, dao.tudo()); dao.trocarTudo(antes); assertEquals(Exemplo.cheio, dao.tudo()); b.close()
    }

    /** Um dado que o app não entende não pode entrar: ele deixaria de abrir. */
    @Test fun arquivoDanificadoERecusado() {
        val c = Exemplo.cheio
        assertEquals(c, lerBackup(texto(c)))
        val danificado = "O backup está danificado e não foi importado. Seus dados continuam como estavam."
        assertEquals(danificado, recusado(c.copy(lancamentos = c.lancamentos.map { it.copy(tipo = "DOACAO") })))
        assertEquals(danificado, recusado(c.copy(lancamentos = c.lancamentos.map { it.copy(modo = "") })))
        assertEquals(danificado, recusado(c.copy(pessoas = c.pessoas.dropLast(5))))
        assertEquals(danificado, recusado(c.copy(eventos = emptyList())))
        assertEquals(danificado, recusado(c.copy(pessoas = c.pessoas + c.pessoas.last().copy(id = 99))))
        assertTrue(recusado(c.copy(versao = 99)).contains("versão mais nova"))
        assertTrue(recusado(c.copy(pessoas = c.pessoas.map { it.copy(eu = false) })).contains("falta a pessoa"))
        assertThrows(IllegalArgumentException::class.java) { lerBackup("{\"a\": 1}") }
        // Sobra sem lançamento não atrapalha: fica de fora.
        assertEquals(c, lerBackup(texto(c.copy(pagadores = c.pagadores + PagadorEnt(777, 1, 10)))))
    }
}
