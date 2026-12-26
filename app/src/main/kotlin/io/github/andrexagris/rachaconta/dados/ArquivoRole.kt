package io.github.andrexagris.rachaconta.dados

import io.github.andrexagris.rachaconta.logica.Divisao
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Ordem
import io.github.andrexagris.rachaconta.logica.Selecao
import io.github.andrexagris.rachaconta.logica.Tipo
import io.github.andrexagris.rachaconta.logica.Valor
import kotlinx.serialization.Serializable

/**
 * Um rolê para mandar a outro celular: só os nomes das pessoas (nada de telefone, apelido ou chave Pix) e os lançamentos.
 * As pessoas são citadas pela posição na lista [pessoas].
 */
@Serializable
data class RoleArquivo(
    val app: String = "RachaConta",
    val tipo: String = "role",
    val versao: Int = VERSAO,
    /** O mesmo em todas as cópias deste rolê (ver [EventoEnt.codigo]). */
    val codigo: String,
    val nome: String,
    val data: Long,
    val pessoas: List<String>,
    val participantes: List<Int>,
    val lancamentos: List<RoleLancamento>,
) {
    /** Os participantes e quem mais aparece nos lançamentos. */
    fun envolvidos(): Set<Int> = participantes.toSet() + lancamentos.flatMap { l -> l.pagadores.map { it.pessoa } + l.partes.map { it.pessoa } }
    val total: Long get() = lancamentos.filter { it.tipo == Tipo.GASTO.name }.sumOf { it.total }
    val fotos: Set<String> get() = lancamentos.mapNotNull { it.foto }.toSet()

    companion object { const val VERSAO = 1 }
}

@Serializable data class RolePessoa(val pessoa: Int, val valor: Long, val sobra: Long = 0)

@Serializable
data class RoleLancamento(
    val tipo: String, val titulo: String, val total: Long, val dataHora: Long, val modo: String,
    val observacao: String? = null, val foto: String? = null,
    val pagadores: List<RolePessoa>, val partes: List<RolePessoa>,
) {
    fun paraBanco(evento: Long, ids: Map<Int, Long>) = LancamentoCompleto(
        LancamentoEnt(tipo = tipo, titulo = titulo, total = total, dataHora = dataHora, eventoId = evento, modo = modo, observacao = observacao, foto = foto),
        pagadores.map { PagadorEnt(0, ids.getValue(it.pessoa), it.valor) },
        partes.map { ParticipacaoEnt(0, ids.getValue(it.pessoa), it.valor, it.sobra) },
    )
}

/** O que a importação criou, para poder desfazer. */
data class RoleImportado(val eventoId: Long, val pessoas: List<Long>)

/** Monta o arquivo do evento [id]. [meuNome]: como eu apareço para quem recebe (no celular da outra pessoa, "Eu" é ela). */
fun Dados.paraArquivo(id: Long, codigo: String, meuNome: String): RoleArquivo {
    val e = eventoPorId.getValue(id)
    val ls = completos.values.filter { it.l.eventoId == id }.sortedWith(compareBy({ it.l.dataHora }, { it.l.id }))
    val ids = ordenar((participantes[id].orEmpty() + ls.flatMap { c -> c.pagadores.map { it.pessoaId } + c.participacoes.map { it.pessoaId } }).toSet())
    val posicao = ids.withIndex().associate { it.value to it.index }
    return RoleArquivo(
        codigo = codigo, nome = e.nome, data = e.data, pessoas = ids.map { if (it == euId) meuNome else nome(it) },
        participantes = participantes[id].orEmpty().map { posicao.getValue(it) }.sorted(),
        lancamentos = ls.map { c ->
            RoleLancamento(
                c.l.tipo, c.l.titulo, c.l.total, c.l.dataHora, c.l.modo, c.l.observacao, c.l.foto,
                c.pagadores.map { RolePessoa(posicao.getValue(it.pessoaId), it.centavos) }, c.participacoes.map { RolePessoa(posicao.getValue(it.pessoaId), it.valor, it.sobra) },
            )
        },
    )
}

private const val MAX_PESSOAS = 200
private const val MAX_LANCAMENTOS = 5_000
private const val MAX_NOME = 100
private const val MAX_TITULO = 300
const val MAX_OBSERVACAO = 1_000
private const val MAX_PESO = 1_000_000L
private const val MAX_VALOR = 99_999_999_999L // o maior valor que o campo de dinheiro aceita (Valor.MAX_DIGITOS)

/** Texto de fora: sem caracteres de controle (que bagunçam a tela), sem espaços sobrando e no máximo com [n] letras. */
private fun String.limpo(n: Int, linhas: Boolean = false): String =
    filter { c -> !(c.isISOControl() && !(linhas && c == '\n')) && c !in INVERTEM }.trim().take(n).trim()

/** Caracteres invisíveis que mudam o sentido da escrita: num nome, fariam o texto da tela aparecer trocado. */
private const val INVERTEM = "\u200E\u200F\u202A\u202B\u202C\u202D\u202E\u2066\u2067\u2068\u2069"

/**
 * Lê e confere um rolê recebido. O arquivo pode ter sido feito por qualquer um: tudo o que o app usaria nas contas é
 * conferido, e o que não fecha é recusado com uma mensagem em português.
 */
fun lerRole(texto: String): RoleArquivo {
    val r = try { json.decodeFromString(RoleArquivo.serializer(), texto) } catch (e: Exception) {
        throw IllegalArgumentException("Este arquivo não é um rolê do Racha Conta.")
    } catch (e: StackOverflowError) { throw IllegalArgumentException("Este arquivo não é um rolê do Racha Conta.") }
    require(r.app == "RachaConta" && r.tipo == "role") { "Este arquivo não é um rolê do Racha Conta." }
    require(r.versao <= RoleArquivo.VERSAO) { "Este rolê é de uma versão mais nova do app. Atualize o Racha Conta e tente de novo." }
    require(r.pessoas.size <= MAX_PESSOAS && r.lancamentos.size <= MAX_LANCAMENTOS) { "Este rolê é grande demais para importar." }
    val datas = -2_208_988_800_000L..32_503_680_000_000L // de 1900 a 3000
    val quem = r.pessoas.indices
    fun pessoasCertas(ps: List<RolePessoa>) = ps.all { it.pessoa in quem } && ps.distinctBy { it.pessoa }.size == ps.size
    fun lancamentoCerto(l: RoleLancamento): Boolean {
        val tipo = Tipo.entries.firstOrNull { it.name == l.tipo } ?: return false
        val modo = ModoDivisao.entries.firstOrNull { it.name == l.modo } ?: return false
        if (l.total !in 1..MAX_VALOR || l.dataHora !in datas || !pessoasCertas(l.pagadores) || !pessoasCertas(l.partes)) return false
        if (l.pagadores.any { it.valor !in 1..MAX_VALOR } || l.partes.any { it.valor !in 0..MAX_VALOR || it.sobra !in 0..MAX_PESSOAS.toLong() }) return false
        if (l.pagadores.isNotEmpty() && l.pagadores.sumOf { it.valor } != l.total) return false
        if (tipo != Tipo.GASTO) return modo == ModoDivisao.IGUAL && l.pagadores.size == 1 && l.partes.size == 1 && l.pagadores[0].pessoa != l.partes[0].pessoa
        return l.partes.isEmpty() || when (modo) {
            ModoDivisao.IGUAL -> true
            ModoDivisao.VALORES -> l.partes.sumOf { it.valor } == l.total
            ModoDivisao.PARTES -> l.partes.all { it.valor <= MAX_PESO } && l.partes.sumOf { it.valor } > 0
        }
    }
    require(r.data in datas && r.participantes.all { it in quem } && r.lancamentos.all { lancamentoCerto(it) }) { "O arquivo do rolê está danificado e não dá para importar." }

    val nomes = r.pessoas.map { it.limpo(MAX_NOME) }
    require(nomes.none { it.isEmpty() } && nomes.distinct().size == nomes.size) { "O arquivo do rolê está danificado e não dá para importar." }
    val ordem = Ordem(nomes.indices.associate { it.toLong() to nomes[it] })
    return r.copy(
        codigo = r.codigo.limpo(MAX_NOME), nome = r.nome.limpo(MAX_NOME).ifEmpty { "Rolê" }, pessoas = nomes, participantes = r.participantes.distinct(),
        lancamentos = r.lancamentos.map { l ->
            val sobras = Divisao.sobras(l.total, ModoDivisao.valueOf(l.modo), l.partes.associate { it.pessoa.toLong() to it.valor }, ordem, l.partes.associate { it.pessoa.toLong() to it.sobra })
            l.copy(
                titulo = l.titulo.limpo(MAX_TITULO).ifEmpty { "Gasto" }, observacao = l.observacao?.limpo(MAX_OBSERVACAO, linhas = true)?.ifEmpty { null },
                foto = l.foto?.takeIf { Fotos.nomeValido(it) },
                partes = l.partes.map { p -> p.copy(sobra = if (l.modo == ModoDivisao.VALORES.name) p.sobra else sobras[p.pessoa.toLong()] ?: 0L) },
            )
        },
    )
}

/** Para cada pessoa do arquivo, quem já existe com o mesmo nome (sem diferença de acento e maiúscula). Ninguém é ligado a duas. */
fun Dados.sugerirLigacoes(r: RoleArquivo): Map<Int, Long> {
    val livres = pessoas.toMutableList(); val saida = HashMap<Int, Long>()
    for (igual in listOf<(String, String) -> Boolean>({ a, b -> a == b }, { a, b -> Selecao.normalizar(a) == Selecao.normalizar(b) }))
        for ((i, n) in r.pessoas.withIndex()) if (i !in saida) livres.firstOrNull { igual(it.nome, n) }?.let { saida[i] = it.id; livres -= it }
    return saida
}

/** Nomes das pessoas que serão criadas: se já houver alguém com o mesmo nome (e que não foi ligado), vira "Ana (2)". */
fun Dados.nomesNovos(r: RoleArquivo, ligadas: Map<Int, Long>): Map<Int, String> {
    val usados = pessoas.map { Selecao.normalizar(it.nome) }.toMutableSet()
    return r.envolvidos().filter { it !in ligadas }.sorted().associateWith { i ->
        val base = r.pessoas[i]
        generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base ($it)" }.first { usados.add(Selecao.normalizar(it)) }
    }
}
