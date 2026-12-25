package io.github.andrexagris.rachaconta

import org.junit.Test

/** Uma imagem de cada tela: ./gradlew testDebugUnitTest --tests '*FotosTest' -Pfotos=/pasta */
class FotosTest : BaseTelas() {
    @Test fun inicioVazio() { abrir(); esperar { existe("Adicione um amigo para começar") }; foto("inicio-vazio"); tocar("Pessoas"); foto("pessoas-vazio") }
    @Test fun inicio() { abrir(Exemplo.cheio); foto("inicio"); tocar("Novo lançamento"); foto("menu-novo") }

    @Test fun gasto() {
        abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Gasto"); foto("gasto-1")
        digitar("Título", "Uber"); digitarValor("3200"); foto("gasto-2")
        tocar("Eu"); tocar("Ana", indice = 1); tocar("Bruno", indice = 1); foto("gasto-3")
        tocar("Valores"); foto("gasto-valores"); tocar("Partes"); foto("gasto-partes")
    }

    @Test fun gastoNoEvento() {
        abrir(Exemplo.cheio); tocar("Churrasco", true); foto("evento"); tocar("Novo lançamento no evento"); tocar("Gasto")
        digitar("Título", "Gelo"); digitarValor("1500"); tocar("Todos do evento"); foto("gasto-evento")
    }

    @Test fun eventoAcerto() {
        abrir(Exemplo.cheio); tocar("Churrasco", true); tocar("Acerto"); foto("evento-acerto")
        tocar("Participantes"); foto("evento-participantes"); tocar("Adicionar participante"); foto("evento-adicionar")
    }

    @Test fun novoEvento() { abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Novo evento"); foto("evento-novo") }

    @Test fun pagamento() {
        abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Pagamento"); foto("pagamento-1")
        digitarValor("2000"); tocar("Ana"); foto("pagamento-2")
    }

    @Test fun divida() { abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Dívida"); digitarValor("2000"); tocar("Ana"); foto("divida") }

    @Test fun acertoGeral() { abrir(Exemplo.cheio); tocar("Acertar contas"); foto("acerto-direto"); tocar("Otimizado"); foto("acerto-otimizado") }

    @Test fun pessoas() {
        abrir(Exemplo.cheio); tocar("Pessoas"); foto("pessoas"); tocar("Ana", true); foto("pessoa")
        tocar("Cobrar", true); foto("cobrar"); tocar("Detalhada"); foto("cobrar-detalhada")
    }

    @Test fun pessoaNova() { abrir(Exemplo.cheio); tocar("Pessoas"); tocar("Adicionar pessoa"); foto("pessoa-nova") }
    @Test fun historico() { abrir(Exemplo.cheio); tocar("Histórico"); foto("historico") }
    @Test fun mais() { abrir(Exemplo.cheio); tocar("Mais"); foto("mais") }
}
