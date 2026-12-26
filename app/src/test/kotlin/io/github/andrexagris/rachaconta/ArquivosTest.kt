package io.github.andrexagris.rachaconta

import android.graphics.BitmapFactory
import io.github.andrexagris.rachaconta.dados.Arquivos
import io.github.andrexagris.rachaconta.dados.Conteudo
import io.github.andrexagris.rachaconta.dados.EstadoApp
import io.github.andrexagris.rachaconta.dados.Fotos
import io.github.andrexagris.rachaconta.dados.comSobrasGravadas
import io.github.andrexagris.rachaconta.dados.fotosUsadas
import io.github.andrexagris.rachaconta.dados.paraDados
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import java.io.File

/** Fotos e o backup com elas. */
class ArquivosTest : BaseTelas() {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun comFoto(nome: String) = Exemplo.cheio.comSobrasGravadas().let { b -> b.copy(lancamentos = b.lancamentos.map { if (it.id == 2L) it.copy(foto = nome, observacao = "faltou a gorjeta") else it }) }

    @Test fun fotoGrandeFicaPequena() {
        val nome = Fotos.guardar(app) { imagemDeTeste(4000, 3000).inputStream() }; val arq = Fotos.arquivo(app, nome)
        val m = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(arq.path, m)
        assertEquals(1600 to 1200, m.outWidth to m.outHeight); assertTrue("${arq.length()}", arq.length() <= Fotos.ALVO); assertTrue(Fotos.nomeValido(nome))
        assertEquals(200, Fotos.ler(app, nome, 200)!!.width); assertNull(Fotos.comprimir { "texto".byteInputStream() }); assertNull(Fotos.comprimir { null })
    }

    @Test fun limpezaSoTiraASobraAntiga() {
        fun nova(idade: Long) = Fotos.gravar(app, byteArrayOf(1)).also { Fotos.arquivo(app, it).setLastModified(System.currentTimeMillis() - idade) }
        val usada = nova(9 * Exemplo.DIA); val velha = nova(2 * Exemplo.DIA); val recente = nova(1000); Fotos.limpar(app, setOf(usada))
        assertEquals(setOf(usada, recente), Fotos.pasta(app).list()!!.toSet().intersect(setOf(usada, velha, recente)))
    }

    @Test fun backupLevaETrazAsFotos() = runBlocking {
        val nome = Fotos.guardar(app) { imagemDeTeste(900, 700).inputStream() }; val original = Fotos.arquivo(app, nome).readBytes(); val b = comFoto(nome)
        val f = File.createTempFile("backup", ".zip"); f.outputStream().use { Arquivos.escreverBackup(app, b, it) }; Fotos.arquivo(app, nome).delete()
        assertEquals(b, (Arquivos.ler(f) as Conteudo.DeBackup).b)
        val trazidas = Arquivos.trazerFotos(app, f, b.fotosUsadas(), recomprimir = false); assertArrayEquals(original, Fotos.arquivo(app, trazidas.getValue(nome)).readBytes())
    }

    /** O arquivo .json que a 0.5.0 exportava entra pela mesma porta, e a troca pede confirmação e tem Desfazer. */
    @Test fun importarBackupAntigoPelaTelaEDesfazer() {
        abrir(Exemplo.backup(Exemplo.pessoas.take(2)))
        val f = File(app.cacheDir, "antigo.json"); javaClass.getResourceAsStream("/v0.5.0/backup-v0.5.0.json")!!.use { e -> f.outputStream().use { e.copyTo(it) } }
        val vm = androidx.lifecycle.ViewModelProvider(tela.activity)[EstadoApp::class.java]
        tela.runOnUiThread { vm.abrirArquivo(android.net.Uri.fromFile(f)) }; esperar { existe("Substituir todos os dados?") }; foto("importar-backup"); tocar("Substituir")
        esperar { runBlocking { dao.tudo() }.lancamentos.size == 14 }; tocar("Desfazer"); esperar { runBlocking { dao.tudo() }.pessoas.size == 2 }
        assertEquals(0, runBlocking { dao.tudo().paraDados() }.lancamentos.size)
    }

    /** Sem espaço para as fotos, a importação para e os dados de antes continuam. */
    @Test fun semEspacoNaoImportaPelaMetade() {
        val nome = Fotos.guardar(app) { imagemDeTeste(900, 700).inputStream() }; val f = File.createTempFile("backup", ".zip"); f.outputStream().use { Arquivos.escreverBackup(app, comFoto(nome), it) }
        val pasta = Fotos.pasta(app); pasta.deleteRecursively(); pasta.writeText("no lugar da pasta")
        try { org.junit.Assert.assertThrows(io.github.andrexagris.rachaconta.dados.SemEspaco::class.java) { Arquivos.trazerFotos(app, f, setOf(nome), recomprimir = false) } } finally { pasta.delete() }
    }

    /** Exportar pela tela e abrir o arquivo de novo; num lugar onde não dá para gravar, avisa e não conta como backup feito. */
    @Test fun exportarBackup() {
        abrir(Exemplo.cheio.comSobrasGravadas()); val vm = androidx.lifecycle.ViewModelProvider(tela.activity)[EstadoApp::class.java]
        tela.runOnUiThread { vm.exportar(android.net.Uri.fromFile(File(app.filesDir, "nao/existe.zip"))) }; esperar { existe("Não deu para salvar o backup", true) }; assertEquals(0L, vm.ultimoBackup.value)
        val f = File(app.cacheDir, "bom.zip"); tela.runOnUiThread { vm.exportar(android.net.Uri.fromFile(f)) }; esperar { existe("Backup salvo.") }
        assertEquals(runBlocking { dao.tudo() }, (Arquivos.ler(f) as Conteudo.DeBackup).b); assertTrue(vm.ultimoBackup.value > 0)
    }

    /** O Desfazer da importação fica guardado fora da tela: girar o celular não o perde. */
    @Test fun desfazerFicaForaDaTela() {
        abrir(Exemplo.backup(Exemplo.pessoas.take(2))); val vm = androidx.lifecycle.ViewModelProvider(tela.activity)[EstadoApp::class.java]
        val f = File(app.cacheDir, "novo.zip"); f.outputStream().use { Arquivos.escreverBackup(app, Exemplo.cheio, it) }
        tela.runOnUiThread { vm.abrirArquivo(android.net.Uri.fromFile(f)) }; esperar { existe("Substituir todos os dados?") }; tocar("Substituir"); esperar { vm.importado.value != null }
        assertTrue(vm.importado.value!!.antes.pessoas.size == 2); tela.runOnUiThread { vm.desfazerImportacao() }; esperar { runBlocking { dao.tudo() }.pessoas.size == 2 }
    }

    @Test fun gastoComObservacaoEFotoPelaTela() {
        val nome = Fotos.guardar(app) { imagemDeTeste(900, 1200).inputStream() }; abrir(comFoto(nome)); tocar("Histórico"); tocar("Açaí"); esperar { existe("faltou a gorjeta") }
        esperar("miniatura") { contarTocaveis("Foto do gasto") > 0 }; foto("gasto-foto"); tocar("Foto do gasto"); esperar { existe("Fechar") }; foto("foto-aberta"); tocar("Fechar")
        tocar("Tirar foto do gasto"); esperar { existe("Foto") && !existe("Trocar foto") }; tocar("Foto"); foto("foto-escolher")
        tela.runOnUiThread { tela.activity.onBackPressedDispatcher.onBackPressed() }
    }
}
