package io.github.andrexagris.rachaconta.dados

import android.content.Context
import android.graphics.BitmapFactory
import io.github.andrexagris.rachaconta.logica.Divisao
import io.github.andrexagris.rachaconta.logica.Intervalo
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Ordem
import io.github.andrexagris.rachaconta.logica.Tipo
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** O que tem num arquivo aberto pelo app. */
sealed interface Conteudo {
    data class DeBackup(val b: Backup) : Conteudo
    data class DeRole(val r: RoleArquivo) : Conteudo
}

/**
 * Os arquivos do app: o backup (.zip com dados.json e a pasta fotos; até a 0.5.0 era só o JSON) e o rolê mandado para
 * outro celular (.rachaconta, o mesmo formato com role.json). Tudo o que vem de fora é conferido antes de usar.
 */
object Arquivos {
    const val DADOS = "dados.json"
    const val ROLE = "role.json"
    const val FOTOS = "fotos/"
    /** Extensão própria: quem recebe pelo WhatsApp toca no arquivo e o Racha Conta aparece para abrir. */
    const val EXTENSAO_ROLE = ".rachaconta"
    private const val MAX_BACKUP_JSON = 64_000_000L
    private const val MAX_ROLE_JSON = 5_000_000L
    const val MAX_ROLE = 60_000_000L
    const val MAX_BACKUP = 2_000_000_000L
    private const val NAO_E = "Este arquivo não é um backup nem um rolê do Racha Conta."

    fun escreverBackup(contexto: Context, b: Backup, saida: OutputStream) =
        escrever(contexto, DADOS, json.encodeToString(Backup.serializer(), b), b.fotosUsadas(), saida)

    fun escreverRole(contexto: Context, r: RoleArquivo, saida: OutputStream) =
        escrever(contexto, ROLE, json.encodeToString(RoleArquivo.serializer(), r), r.lancamentos.mapNotNull { it.foto }.toSet(), saida)

    private fun escrever(contexto: Context, nome: String, texto: String, fotos: Set<String>, saida: OutputStream) = ZipOutputStream(saida.buffered()).use { z ->
        z.putNextEntry(ZipEntry(nome)); z.write(texto.toByteArray()); z.closeEntry()
        for (f in fotos) {
            val arq = Fotos.arquivo(contexto, f)
            if (!arq.isFile) continue
            z.putNextEntry(ZipEntry(FOTOS + f)); arq.inputStream().use { it.copyTo(z) }; z.closeEntry()
        }
    }

    /** Copia com limite de tamanho: um arquivo que mente sobre o tamanho não enche o celular. */
    fun copiar(de: InputStream, para: File, limite: Long) {
        para.outputStream().use { saida ->
            val pedaco = ByteArray(64 * 1024); var total = 0L
            while (true) {
                val n = de.read(pedaco); if (n < 0) break
                total += n
                require(total <= limite) { "Este arquivo é grande demais para ser do Racha Conta." }
                saida.write(pedaco, 0, n)
            }
        }
    }

    private fun ZipFile.ler(nome: String, limite: Long): ByteArray? {
        val e = getEntry(nome) ?: return null
        return getInputStream(e).use { entrada ->
            val saida = ByteArrayOutputStream(); val pedaco = ByteArray(64 * 1024)
            while (true) {
                val n = entrada.read(pedaco); if (n < 0) break
                if (saida.size() + n > limite) return null
                saida.write(pedaco, 0, n)
            }
            saida.toByteArray()
        }
    }

    /** Lê e confere um arquivo; lança IllegalArgumentException com mensagem em português se não der para usar. */
    fun ler(arq: File): Conteudo {
        val zip = arq.inputStream().use { it.read() == 'P'.code && it.read() == 'K'.code }
        if (!zip) {
            require(arq.length() <= MAX_BACKUP_JSON) { NAO_E }
            return Conteudo.DeBackup(lerBackup(arq.readBytes().decodeToString()))
        }
        try {
            ZipFile(arq).use { z ->
                z.ler(ROLE, MAX_ROLE_JSON)?.let { return Conteudo.DeRole(lerRole(it.decodeToString())) }
                z.ler(DADOS, MAX_BACKUP_JSON)?.let { return Conteudo.DeBackup(lerBackup(it.decodeToString())) }
            }
        } catch (e: IOException) { throw IllegalArgumentException("O arquivo está danificado. Peça para mandar de novo.") }
        throw IllegalArgumentException(NAO_E)
    }

    /**
     * Copia para o app as fotos de um arquivo já conferido, com nomes novos. Devolve o nome novo de cada uma; a que faltar
     * ou não for uma imagem fica de fora. [recomprimir]: refaz o JPEG, para nada do arquivo original ficar guardado.
     */
    fun trazerFotos(contexto: Context, arq: File, nomes: Set<String>, recomprimir: Boolean): Map<String, String> {
        if (nomes.isEmpty()) return emptyMap()
        val saida = HashMap<String, String>()
        try {
            ZipFile(arq).use { z ->
                for (n in nomes) {
                    val bytes = (try { z.ler(FOTOS + n, Fotos.MAX_ARQUIVO.toLong()) } catch (e: IOException) { null }) ?: continue
                    if (!ehJpeg(bytes)) continue
                    val pronta = if (recomprimir) Fotos.comprimir { bytes.inputStream() } else bytes
                    if (pronta != null) saida[n] = Fotos.gravar(contexto, pronta)
                }
            }
        } catch (e: IOException) {
            // Arquivo ilegível: quem chama compara quantas vieram.
        } catch (e: SemEspaco) { saida.values.forEach { Fotos.arquivo(contexto, it).delete() }; throw e }
        return saida
    }

    private fun ehJpeg(b: ByteArray): Boolean {
        if (b.size < 4 || b[0] != 0xFF.toByte() || b[1] != 0xD8.toByte()) return false
        val m = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, m)
        return m.outWidth in 1..5000 && m.outHeight in 1..5000
    }
}

/** Lê e confere o JSON de um backup; lança erro com mensagem em português se não der para usar. */
fun lerBackup(texto: String): Backup {
    val b = try { json.decodeFromString(Backup.serializer(), texto.removePrefix("\uFEFF")) } catch (e: Exception) {
        throw IllegalArgumentException("Este arquivo não é um backup do Racha Conta.")
    }
    require(b.app == "RachaConta") { "Este arquivo não é um backup do Racha Conta." }
    require(b.versao <= Backup.VERSAO) { "Este backup é de uma versão mais nova do app. Atualize o Racha Conta e tente de novo." }
    require(b.pessoas.count { it.eu } == 1) { "O backup está incompleto: falta a pessoa \"Eu\"." }
    // Um dado que o app não entende passaria pela importação e o impediria de abrir depois: melhor recusar aqui.
    val pessoas = b.pessoas.map { it.id }.toSet(); val eventos = b.eventos.map { it.id }.toSet(); val lancamentos = b.lancamentos.map { it.id }.toSet()
    val recorrencias = b.recorrencias.map { it.id }.toSet()
    val dias = -200_000L..1_000_000L // do século 15 ao 48: fora disso a conta de datas não funciona
    val inteiro = pessoas.size == b.pessoas.size && b.pessoas.distinctBy { it.nome }.size == b.pessoas.size && eventos.size == b.eventos.size &&
        lancamentos.size == b.lancamentos.size &&
        b.lancamentos.all { l -> Tipo.entries.any { it.name == l.tipo } && ModoDivisao.entries.any { it.name == l.modo } && l.total >= 0 && (l.eventoId == null || l.eventoId in eventos) } &&
        b.pagadores.all { it.pessoaId in pessoas } && b.participacoes.all { it.pessoaId in pessoas } &&
        b.participantesEvento.all { it.pessoaId in pessoas && it.eventoId in eventos } &&
        b.linhasEvento.all { it.eventoId in eventos && it.devedor in pessoas && it.credor in pessoas } &&
        recorrencias.size == b.recorrencias.size && b.recorrenciaPessoas.all { it.pessoaId in pessoas } &&
        b.recorrencias.all { r ->
            Intervalo.entries.any { it.name == r.intervalo } && ModoDivisao.entries.any { it.name == r.modo } && r.total >= 0 && r.cada in 1..999 &&
                r.inicio in dias && r.minuto in 0..1439 && r.feitas in 0..100_000 && (r.fim == null || r.fim in dias)
        }
    require(inteiro) { "O backup está danificado e não foi importado. Seus dados continuam como estavam." }
    fun foto(nome: String?) = nome?.takeIf { Fotos.nomeValido(it) }
    val periodos = HashSet<Pair<Long, Long>>()
    // Sobras de lançamentos que não existem mais não mudam nada: ficam de fora.
    return b.copy(
        lancamentos = b.lancamentos.map { l ->
            val r = l.recorrenciaId?.takeIf { it in recorrencias && l.periodo != null && periodos.add(it to l.periodo) }
            l.copy(foto = foto(l.foto), recorrenciaId = r, periodo = if (r == null) null else l.periodo)
        },
        pagadores = b.pagadores.filter { it.lancamentoId in lancamentos }, participacoes = b.participacoes.filter { it.lancamentoId in lancamentos },
        recorrencias = b.recorrencias.map { it.copy(foto = foto(it.foto)) }, recorrenciaPessoas = b.recorrenciaPessoas.filter { it.recorrenciaId in recorrencias },
    ).comSobrasGravadas()
}

/**
 * Grava em cada divisão quem fica com o centavo que sobra, pela regra antiga, onde não há uma escolha que sirva (backup
 * de antes do rodízio). Assim nenhum gasto antigo muda de valor.
 */
fun Backup.comSobrasGravadas(): Backup {
    val ordem = Ordem(pessoas.associate { it.id to it.nome })
    val porId = lancamentos.associateBy { it.id }
    val sobras = participacoes.groupBy { it.lancamentoId }.mapValues { (id, ps) ->
        val l = porId[id] ?: return@mapValues emptyMap()
        Divisao.sobras(l.total, ModoDivisao.valueOf(l.modo), ps.associate { it.pessoaId to it.valor }, ordem, ps.associate { it.pessoaId to it.sobra })
    }
    return copy(participacoes = participacoes.map { p ->
        if (porId[p.lancamentoId]?.modo == ModoDivisao.VALORES.name) p.copy(sobra = p.sobra.coerceAtLeast(0)) else p.copy(sobra = sobras[p.lancamentoId]?.get(p.pessoaId) ?: 0L)
    })
}
