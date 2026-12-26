package io.github.andrexagris.rachaconta

import androidx.room.Room
import io.github.andrexagris.rachaconta.dados.Backup
import io.github.andrexagris.rachaconta.dados.Banco
import io.github.andrexagris.rachaconta.dados.PagadorEnt
import io.github.andrexagris.rachaconta.dados.lerBackup
import io.github.andrexagris.rachaconta.dados.comSobrasGravadas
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

    @Test fun importarDevolveOsDadosDeAntes() = runBlocking {
        val b = Room.inMemoryDatabaseBuilder(app, Banco::class.java).build(); val dao = b.dao()
        dao.restaurar(Exemplo.cheio)
        val pequeno = Exemplo.backup(Exemplo.pessoas.take(2))
        val antes = dao.trocarTudo(pequeno)
        assertEquals(pequeno, dao.tudo()); dao.trocarTudo(antes); assertEquals(Exemplo.cheio, dao.tudo()); b.close()
    }

    /** Um dado que o app não entende não pode entrar: ele deixaria de abrir. */
    @Test fun arquivoDanificadoERecusado() {
        val c = Exemplo.cheio.comSobrasGravadas()
        assertEquals(c, lerBackup(texto(c)))
        assertEquals(c, lerBackup(texto(Exemplo.cheio)))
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
