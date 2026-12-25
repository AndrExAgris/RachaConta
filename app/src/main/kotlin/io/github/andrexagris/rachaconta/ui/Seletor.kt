package io.github.andrexagris.rachaconta.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.PessoaEnt
import io.github.andrexagris.rachaconta.logica.Selecao

/**
 * Escolha de pessoas sem listar todo mundo: uma faixa curta de chips ("Eu" e as usadas mais recentemente, mais quem já
 * está marcado) e, embaixo, uma busca por nome ou apelido, sem acento. Se o nome não existe, a busca oferece criar a
 * pessoa ali mesmo; dentro de um evento ela já entra no evento, e quem existe mas está fora do evento pode ser trazido.
 *
 * [candidatos]: fora de evento, as pessoas ativas; no evento, só os participantes. [aoTocar] marca ou desmarca.
 * [antes] e [depois]: chips extras na faixa (ex.: "Todos", "+ outro pagador").
 */
@Composable
fun SeletorPessoas(
    d: Dados, nav: Nav, candidatos: Set<Long>, marcados: Set<Long>, eventoId: Long?, aoTocar: (Long) -> Unit,
    antes: @Composable () -> Unit = {}, depois: @Composable () -> Unit = {},
) {
    var termo by rememberSaveable { mutableStateOf("") }
    var buscando by rememberSaveable { mutableStateOf(false) }
    // Os resultados aparecem logo abaixo da busca: rola a tela para eles não ficarem atrás do teclado.
    val verResultados = remember { BringIntoViewRequester() }
    val faixa = Selecao.faixa(candidatos, marcados, d.euId, d.recencia, d.ordem)
    val busca = Selecao.buscar(termo, d.paraBusca, candidatos, d.ordem)

    fun escolher(id: Long) { if (id !in marcados) aoTocar(id); termo = ""; buscando = false }
    fun trazer(id: Long) { if (eventoId != null) nav.vm.adicionarParticipante(eventoId, id); escolher(id) }
    fun criar(nome: String) {
        termo = ""; buscando = false
        nav.vm.salvarPessoa(PessoaEnt(nome = nome)) { novo ->
            if (eventoId != null) nav.vm.adicionarParticipante(eventoId, novo)
            aoTocar(novo)
        }
        nav.toasts.mostrar(if (eventoId != null) "Pessoa nova no evento: $nome." else "Pessoa nova: $nome.")
    }

    LaunchedEffect(termo.isNotBlank(), busca.achados.size, busca.criar != null) {
        if (termo.isNotBlank()) { delay(80); verResultados.bringIntoView() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Chips {
            antes()
            for (pid in faixa) Chip(d.nome(pid), pid in marcados, { aoTocar(pid) })
            depois()
            // Quem não coube na faixa (ou ainda não existe) fica a um toque, sem ocupar a tela de quem não precisa.
            val resto = candidatos.count { it !in faixa }
            if (!buscando) Chip(if (resto > 0) "Buscar (+$resto)" else "Outra pessoa", false, { buscando = true }, icone = if (resto > 0) null else OdIcones.Somar)
        }
        if (buscando) CampoTexto(
            termo, { termo = it }, if (eventoId != null) "Buscar no evento" else "Buscar pessoa", dica = "Nome ou apelido", focar = true,
            aoEnter = {
                when {
                    busca.achados.size == 1 -> escolher(busca.achados.first())
                    busca.achados.isEmpty() && busca.trazer != null -> trazer(busca.trazer)
                    busca.achados.isEmpty() && busca.criar != null -> criar(busca.criar)
                }
            },
        )
        if (termo.isNotBlank()) Column(Modifier.bringIntoViewRequester(verResultados)) {
            Chips {
                for (pid in busca.achados) Chip(d.nome(pid), pid in marcados, { if (pid in marcados) { aoTocar(pid); termo = ""; buscando = false } else escolher(pid) })
                busca.trazer?.let { id -> Chip("Adicionar ${d.nome(id)} ao evento", false, { trazer(id) }, icone = OdIcones.Somar) }
                busca.criar?.let { nome -> Chip("Criar pessoa \"$nome\"", false, { criar(nome) }, icone = OdIcones.Somar) }
            }
            if (busca.achados.isEmpty() && busca.criar == null && busca.trazer == null)
                Nota("Já existe uma pessoa arquivada com esse nome. Reative em Pessoas para usar.", OdTema.cores.aviso.texto)
        }
    }
}
