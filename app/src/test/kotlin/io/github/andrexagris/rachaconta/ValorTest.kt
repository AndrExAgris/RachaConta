package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.logica.Valor
import org.junit.Assert.assertEquals
import org.junit.Test

class ValorTest {
    @Test fun formata() {
        assertEquals("R$ 1.234,56", Valor.mostrar("123456"))
        assertEquals("R$ 0,05", Valor.mostrar("5"))
        assertEquals("R$ 1.000.000,00", Valor.mostrar("100000000"))
        assertEquals("", Valor.mostrar(""))
    }

    @Test fun cursorIdaEVolta() {
        val d = "123456" // R$ 1.234,56
        val texto = Valor.mostrar(d)
        for (p in 0..d.length) assertEquals("pos $p", p, Valor.paraGuardado(d, Valor.paraMostrado(d, p)))
        assertEquals(texto.indexOf('1'), Valor.paraMostrado(d, 0))
        assertEquals(texto.indexOf('2'), Valor.paraMostrado(d, 1)) // pula o ponto do milhar
        assertEquals(texto.indexOf('5'), Valor.paraMostrado(d, 4)) // pula a vírgula
        assertEquals(texto.length, Valor.paraMostrado(d, 6))
        // Tocar no "R$ " ou entre o ponto e o dígito cai na posição de dígito mais próxima à esquerda.
        assertEquals(0, Valor.paraGuardado(d, 0))
        assertEquals(1, Valor.paraGuardado(d, texto.indexOf('.') + 1))
    }

    @Test fun cursorComZerosCompletados() {
        // "5" aparece como R$ 0,05: os dois zeros não são do texto guardado.
        val texto = Valor.mostrar("5")
        assertEquals(texto.indexOf('5'), Valor.paraMostrado("5", 0))
        assertEquals(texto.length, Valor.paraMostrado("5", 1))
        assertEquals(0, Valor.paraGuardado("5", 0))
        assertEquals(0, Valor.paraGuardado("5", texto.indexOf('5')))
        assertEquals(1, Valor.paraGuardado("5", texto.length))
    }

    @Test fun apagarDigitoNoMeio() {
        // R$ 1.234,56 com o cursor depois do 3 (posição 3 no guardado); backspace tira o 3.
        val (texto, cursor) = Valor.limpar("12456", 2)
        assertEquals("12456", texto)
        assertEquals(2, cursor)
        assertEquals("R$ 124,56", Valor.mostrar(texto))
    }

    @Test fun inserirDigitoNoMeio() {
        // R$ 12,56 → cursor depois do 2 → digita 3 → R$ 123,56
        val (texto, cursor) = Valor.limpar("12356", 3)
        assertEquals("R$ 123,56", Valor.mostrar(texto))
        assertEquals(3, cursor)
    }

    @Test fun apagarPrimeiroDigitoTiraZerosDaFrente() {
        // R$ 10,05 ("1005"); apagar o 1 deixa "005" → "5", cursor no começo.
        val (texto, cursor) = Valor.limpar("005", 0)
        assertEquals("5", texto)
        assertEquals(0, cursor)
        assertEquals("R$ 0,05", Valor.mostrar(texto))
    }

    @Test fun ignoraOQueNaoEDigito() {
        val (texto, cursor) = Valor.limpar("1,2.3a4", 5)
        assertEquals("1234", texto)
        assertEquals(3, cursor)
        assertEquals(11, Valor.limpar("1".repeat(15), 15).first.length)
    }
}
