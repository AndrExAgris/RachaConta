package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.Arquivos
import io.github.andrexagris.rachaconta.dados.Backup
import io.github.andrexagris.rachaconta.dados.Conteudo
import io.github.andrexagris.rachaconta.dados.EstadoApp
import io.github.andrexagris.rachaconta.dados.Fotos
import io.github.andrexagris.rachaconta.dados.PessoaEnt
import io.github.andrexagris.rachaconta.dados.RoleArquivo
import io.github.andrexagris.rachaconta.dados.RoleLancamento
import io.github.andrexagris.rachaconta.dados.RolePessoa
import io.github.andrexagris.rachaconta.dados.comSobrasGravadas
import io.github.andrexagris.rachaconta.dados.lerRole
import io.github.andrexagris.rachaconta.dados.nomesNovos
import io.github.andrexagris.rachaconta.dados.paraArquivo
import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.dados.sugerirLigacoes
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RoleArquivoTest : BaseTelas() {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun d() = runBlocking { dao.tudo().paraDados() }
    private val role get() = Exemplo.cheio.comSobrasGravadas().paraDados().paraArquivo(2, "codigo-1", "André")
    private fun texto(r: RoleArquivo) = Json { encodeDefaults = true }.encodeToString(RoleArquivo.serializer(), r)
    private fun recusado(r: RoleArquivo) = assertThrows(IllegalArgumentException::class.java) { lerRole(texto(r)) }.message!!
    private fun zip(vararg partes: Pair<String, ByteArray>) = File.createTempFile("role", ".rachaconta").also { f ->
        ZipOutputStream(f.outputStream()).use { z -> for ((n, b) in partes) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }

    @Test fun soVaoOsNomesEOsLancamentos() {
        val r = role; val t = texto(r)
        assertEquals(listOf("André", "Ana", "Bruno", "Carla", "Diego Albuquerque", "Elisa"), r.pessoas); assertEquals(3, r.lancamentos.size); assertEquals(r, lerRole(t))
        for (segredo in listOf("99999", "Aninha", "exemplo.com", "pix")) assertTrue(segredo, !t.contains(segredo))
    }

    @Test fun importarDaAsMesmasContas() = runBlocking {
        dao.restaurar(Exemplo.backup(listOf(PessoaEnt(1, "Eu", eu = true), PessoaEnt(5, "ANA"), PessoaEnt(6, "Zeca"))))
        val r = lerRole(texto(role)); val aqui = d()
        assertEquals(mapOf(1 to 5L), aqui.sugerirLigacoes(r))
        val ligadas = mapOf(0 to 6L, 1 to 5L, 2 to 1L) // o André do arquivo é o Zeca daqui, e eu sou o Bruno
        val feito = dao.importarRole(r, ligadas, aqui.nomesNovos(r, ligadas).mapValues { PessoaEnt(nome = it.value) })
        val la = Exemplo.cheio.comSobrasGravadas().paraDados().liqEvento(2); val ca = d()
        val nomes = mapOf("Zeca" to 1L, "ANA" to 2L, "Eu" to 3L, "Carla" to 4L, "Diego Albuquerque" to 5L, "Elisa" to 6L)
        assertEquals(la, ca.liqEvento(feito.eventoId).mapKeys { nomes.getValue(ca.nome(it.key)) }); assertEquals("codigo-1", ca.eventoPorId.getValue(feito.eventoId).codigo)
        assertEquals(3, feito.pessoas.size); assertTrue("conta geral não muda", ca.liqGeral.isEmpty())
        dao.desfazerRole(feito); assertEquals(3, d().pessoas.size); assertTrue(d().eventos.isEmpty() && d().lancamentos.isEmpty())
    }

    /** Todo rolê que o app consegue mandar, o app consegue ler. */
    @Test fun rolesDaVersaoAnteriorVaoEVoltam() {
        val d = io.github.andrexagris.rachaconta.dados.lerBackup(javaClass.getResource("/v0.5.0/backup-v0.5.0.json")!!.readText()).paraDados()
        assertTrue(d.eventos.isNotEmpty()); for (e in d.eventos) d.paraArquivo(e.id, "x", "Meu nome").let { assertEquals(it, lerRole(texto(it))) }
    }

    @Test fun nomeQueJaExisteViraOutroNome() {
        val aqui = Exemplo.cheio.paraDados(); val r = role
        assertEquals("Ana (2)", aqui.nomesNovos(r, emptyMap()).getValue(1)); assertEquals("André", aqui.nomesNovos(r, emptyMap()).getValue(0)); assertEquals(5, aqui.sugerirLigacoes(r).size)
        // José e Jose são duas pessoas: cada uma liga à sua.
        val dois = Exemplo.backup(listOf(PessoaEnt(1, "Eu", eu = true), PessoaEnt(2, "Jose"), PessoaEnt(3, "José"))).paraDados()
        assertEquals(mapOf(0 to 3L, 1 to 2L), dois.sugerirLigacoes(r.copy(pessoas = listOf("José", "Jose"))))
    }

    @Test fun arquivoAdulteradoERecusado() {
        val r = role; val l = r.lancamentos.first { it.titulo == "Carne" }
        fun com(x: RoleLancamento) = r.copy(lancamentos = listOf(x))
        val ruim = "O arquivo do rolê está danificado e não dá para importar."
        val p = l.pagadores.first()
        for (x in listOf(
            l.copy(total = -5), l.copy(total = Long.MAX_VALUE), l.copy(tipo = "ROUBO"), l.copy(modo = "X"), l.copy(dataHora = Long.MIN_VALUE),
            l.copy(pagadores = listOf(p.copy(pessoa = 99))), l.copy(pagadores = listOf(p.copy(pessoa = -1))), l.copy(pagadores = listOf(p, p)), l.copy(pagadores = listOf(p.copy(valor = p.valor - 1))),
            l.copy(partes = l.partes + l.partes.first()), l.copy(partes = listOf(RolePessoa(0, -1), RolePessoa(1, 1))), l.copy(modo = "VALORES"), l.copy(modo = "PARTES", partes = listOf(RolePessoa(0, 0))),
            l.copy(modo = "PARTES", partes = listOf(RolePessoa(0, Long.MAX_VALUE), RolePessoa(1, Long.MAX_VALUE))), l.copy(tipo = "PAGAMENTO"),
            l.copy(tipo = "DIVIDA", pagadores = listOf(p), partes = listOf(RolePessoa(p.pessoa, 1))), l.copy(partes = l.partes.map { it.copy(sobra = -3) }),
        )) assertEquals("$x", ruim, recusado(com(x)))
        assertEquals(ruim, recusado(r.copy(participantes = listOf(0, 77)))); assertEquals(ruim, recusado(r.copy(pessoas = r.pessoas.map { "Ana" }))); assertEquals(ruim, recusado(r.copy(pessoas = r.pessoas.map { " " })))
        assertTrue(recusado(r.copy(versao = 9)).contains("versão mais nova")); assertTrue(recusado(r.copy(pessoas = List(5000) { "P$it" })).contains("grande demais"))
        assertThrows(IllegalArgumentException::class.java) { lerRole("[".repeat(200_000)) }; assertThrows(IllegalArgumentException::class.java) { lerRole("{\"x\":" + "[".repeat(200_000)) }
        // Escolha do centavo que não fecha: volta à regra padrão, sem mudar o total. Texto malicioso é limpo.
        val limpo = lerRole(texto(com(l.copy(titulo = "Gelo\u202E\u0000 frio", foto = "../../databases/rachaconta.db", observacao = "a".repeat(9000), partes = l.partes.map { it.copy(sobra = 7) })))).lancamentos.single()
        assertEquals("Gelo frio", limpo.titulo); assertNull(limpo.foto); assertEquals(1000, limpo.observacao!!.length); assertEquals(l.total % l.partes.size, limpo.partes.sumOf { it.sobra })
    }

    @Test fun arquivosQueNaoSaoRole() {
        fun erro(f: File) = assertThrows(IllegalArgumentException::class.java) { Arquivos.ler(f) }.message!!
        val f = File.createTempFile("xyz", ".rachaconta")
        f.writeBytes(ByteArray(0)); erro(f); f.writeText("oi"); erro(f); f.writeBytes("PK".toByteArray() + ByteArray(5000) { it.toByte() }); assertTrue(erro(f).contains("danificado"))
        assertTrue(erro(zip("outra.txt" to "x".toByteArray())).contains("não é um backup nem um rolê"))
        // Um arquivo cortado no meio do envio.
        val bom = File.createTempFile("bom", ".rachaconta").also { a -> a.outputStream().use { Arquivos.escreverRole(app, role, it) } }
        assertTrue(Arquivos.ler(bom) is Conteudo.DeRole); f.writeBytes(bom.readBytes().let { it.copyOf(it.size / 2) }); erro(f)
        // JSON que incha ao descompactar: para no limite.
        assertThrows(IllegalArgumentException::class.java) { Arquivos.ler(zip("role.json" to ByteArray(8_000_000) { ' '.code.toByte() })) }
        assertThrows(IllegalArgumentException::class.java) { Arquivos.copiar(ByteArray(2000).inputStream(), f, 1000) }
        // O JSON de um backup dentro de um role.json não passa por rolê.
        assertTrue(erro(zip("role.json" to Json.encodeToString(Backup.serializer(), Exemplo.cheio).toByteArray())).contains("não é um rolê"))
    }

    @Test fun fotoInvalidaFicaDeFora() {
        val boa = Fotos.nomeNovo(); val texto = Fotos.nomeNovo(); val falta = Fotos.nomeNovo(); val grande = Fotos.nomeNovo(); val falsa = Fotos.nomeNovo()
        val jpeg = Fotos.comprimir { imagemDeTeste(800, 600).inputStream() }!!
        val z = zip("fotos/$boa" to jpeg, "fotos/$texto" to "isto não é foto".toByteArray(), "fotos/$grande" to ByteArray(Fotos.MAX_ARQUIVO + 1), "fotos/$falsa" to jpeg.copyOf(3) + ByteArray(300))
        val vieram = Arquivos.trazerFotos(app, z, setOf(boa, texto, falta, grande, falsa), recomprimir = true)
        assertEquals(setOf(boa), vieram.keys); assertTrue(vieram.getValue(boa) != boa && Fotos.arquivo(app, vieram.getValue(boa)).isFile)
    }

    private fun receber(r: RoleArquivo) {
        val f = File(app.cacheDir, "chegou.rachaconta"); f.outputStream().use { Arquivos.escreverRole(app, r, it) }
        val vm = androidx.lifecycle.ViewModelProvider(tela.activity)[EstadoApp::class.java]
        tela.runOnUiThread { vm.abrirArquivo(android.net.Uri.fromFile(f)) }
    }

    /** Pela tela: prévia, dizer quem sou, ligar pessoas, importar, desfazer e o aviso de repetido. */
    @Test fun importarPelaTela() {
        abrir(Exemplo.backup(Exemplo.pessoas.take(4))); receber(role); esperar { existe("Importar rolê") && existe("Falta dizer qual das pessoas é você.") }; foto("importar")
        tocar("André"); tocar("Carla", true, indice = contar("Carla", true) - 1 - contar("Carla pagou", true)); foto("importar-quem"); tocar("Pessoa nova"); esperar { existe("pessoa nova, com o nome Carla (2)") }
        foto("importar-pronto"); tocar("Importar"); esperar { existe("Fechar evento") }; assertEquals(listOf("Churrasco na praia"), d().eventos.map { it.nome }); assertEquals(7, d().pessoas.size)
        assertEquals(18000L - 3000L - d().lancamentos.first { it.titulo == "Bebidas" }.let { io.github.andrexagris.rachaconta.logica.Divisao.partes(it, d().ordem).getValue(1) }, d().meuSaldoEvento(d().eventos.single().id))
        receber(role); esperar { existe("Este rolê já está no app") }; foto("importar-repetido"); assertTrue(existe("Importar outra cópia")); tocar("Abrir o que já tenho"); esperar { existe("Fechar evento") }; assertEquals(1, d().eventos.size)
        esperar { existe("Desfazer") }; tocar("Desfazer"); esperar { d().eventos.isEmpty() && d().pessoas.size == 4 }
    }

    @Test fun exportarPedeOMeuNome() {
        abrir(Exemplo.cheio); tocar("Churrasco", true); tocar("Exportar ou mandar o rolê"); esperar { existe("Seu nome no arquivo") }; foto("exportar")
        digitar("Seu nome", "Ana"); esperar { existe("Já existe alguém com esse nome no app") }; digitar("Seu nome", " Beatriz"); tocar("Arquivo"); foto("exportar-arquivo"); tocar("Compartilhar")
        esperar("arquivo gerado") { File(app.cacheDir, "compartilhar").walk().any { it.name == "churrasco-na-praia.rachaconta" } }
        esperar { d().eventos.first { it.id == 2L }.codigo != null }
        val arq = File(app.cacheDir, "compartilhar").walk().first { it.name == "churrasco-na-praia.rachaconta" }; val lido = (Arquivos.ler(arq) as Conteudo.DeRole).r
        assertEquals(d().eventos.first { it.id == 2L }.codigo, lido.codigo); assertTrue(lido.pessoas.any { it.contains("Beatriz") } && "Eu" !in lido.pessoas)
    }
}

/** Um PNG com desenho (não comprime a quase nada, como uma foto de verdade). */
fun imagemDeTeste(w: Int, h: Int): ByteArray {
    val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val p = android.graphics.Paint()
    c.drawColor(android.graphics.Color.rgb(90, 120, 60)); for (i in 0 until 60) { p.color = android.graphics.Color.rgb(i * 4, 255 - i * 4, i * 40 % 255); c.drawCircle((i * 97 % w).toFloat(), (i * 61 % h).toFloat(), 20f + i, p) }
    return ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}
