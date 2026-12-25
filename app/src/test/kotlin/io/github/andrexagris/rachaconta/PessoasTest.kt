package io.github.andrexagris.rachaconta

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PessoasTest : BaseTelas() {
    private fun pessoas() = runBlocking { dao.todasPessoas() }

    @Test fun cadastrarVariasEmSequencia() {
        abrir(); tocar("Pessoas"); tocar("Adicionar pessoa")
        for (n in listOf("Ana", "Bruno")) { digitar("Nome", n); tocar("Salvar e pôr outra"); esperar { pessoas().any { it.nome == n } } }
        digitar("Nome", "Carla"); tocar("Salvar"); esperar { pessoas().size == 4 }
        esperar { existe("Carla") && existe("Bruno") && existe("Eu (você)") }
    }

    @Test fun arquivarEApagarTemDesfazer() {
        abrir(Exemplo.cheio); val antes = pessoas().toSet()
        tocar("Pessoas"); digitar("Buscar pessoa", "hel"); tocar("Helena"); tocar("Apagar"); tocar("Apagar", indice = contarTocaveis("Apagar") - 1)
        esperar { pessoas().none { it.nome == "Helena" } }; tocar("Desfazer"); esperar { pessoas().toSet() == antes }
        tocar("Helena"); tocar("Arquivar"); tocar("Arquivar", indice = contarTocaveis("Arquivar") - 1)
        esperar { pessoas().first { it.nome == "Helena" }.arquivada }; tocar("Desfazer"); esperar { pessoas().toSet() == antes }
    }

    @Test fun nomeRepetidoNaoSalva() {
        abrir(Exemplo.cheio); tocar("Pessoas"); tocar("Adicionar pessoa"); digitar("Nome", "ana")
        esperar { existe("Já existe alguém com esse nome") }; assertEquals(9, pessoas().size)
    }
}
