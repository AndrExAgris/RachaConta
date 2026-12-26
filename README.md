# Racha Conta

App Android para registrar quem pagou o quê entre amigos e mostrar quem deve para quem, com o acerto no menor número de transferências. Funciona 100% offline: sem conta, sem anúncios, sem coleta de dados e sem permissão de internet. As únicas permissões são as do lembrete de dívida antiga, que vem desligado: mostrar notificações e continuar valendo depois de reiniciar o celular.

## Recursos

- **Pessoas:** nome (único), apelido e telefone opcionais, ou importação de um contato pelo seletor do Android (sem permissão para ler a agenda).
- **Gastos:** valor, título, quem pagou (um ou vários pagadores), entre quem divide e data. Divisão Igual, por Valores ou por Partes (pesos), com prévia ao vivo da parte de cada um.
- **Observação e foto no gasto:** a foto é tirada na hora ou escolhida da galeria (sem permissão), comprimida e guardada sem os metadados.
- **Gastos recorrentes:** toda semana, todo mês, todo ano ou outro intervalo, com pausa e fim. Entram quando o app é aberto, e o mesmo período nunca entra duas vezes.
- **Gasto ainda não pago:** dá para lançar sem saber quem vai pagar (ou entre quem vai dividir). Ele fica em aberto e só gera dívida quando esses campos forem preenchidos.
- **Dívidas e pagamentos:** "A deve R$ X a B" e "A pagou R$ X para B", entre quaisquer duas pessoas.
- **Eventos (rolês):** participantes, lançamentos e acerto próprios. Ao fechar, o que sobrou vai para a conta geral numa linha com o nome do evento. Dá para reabrir.
- **Acerto de contas** em dois modos: Direto (cada par acerta entre si) e Otimizado (o menor número de transferências). Tocar numa sugestão mostra o motivo, e "Já pagou" registra o pagamento.
- **Exportar um rolê** em PDF ou imagem, com quem pagou, a parte de cada um e o acerto.
- **Mandar um rolê para outro celular** num arquivo `.rachaconta`: quem recebe vê uma prévia, liga as pessoas às que já tem e importa uma cópia (sem sincronizar). O app avisa se o rolê já tiver sido importado.
- **Cada saldo explicado:** a tela da pessoa mostra os lançamentos e eventos que formam cada saldo.
- **Cobrar** pelo WhatsApp, Telegram ou outro app, com um resumo pronto, e mandar o acerto de um evento no grupo.
- **Lembrete de dívida antiga**, opcional, com o prazo que você escolher.
- **Histórico** por mês, com busca e filtro por pessoa e período; editar e apagar com Desfazer.
- **Backup** de todos os dados num arquivo `.zip`, com as fotos (exportar e importar, com Desfazer). Os backups `.json` das versões antigas continuam abrindo.
- Tema escuro do [Open Design](https://github.com/AndrExAgris/OpenDesign), com fundo cinza neutro, cinza azulado ou OLED.
- Valores em centavos inteiros: nenhum centavo se perde. Quando a divisão não fecha, o centavo que sobra faz rodízio entre as pessoas: a prévia mostra quem fica com ele, e a escolha fica gravada no gasto.

## Como instalar (Obtainium)

1. Instale o [Obtainium](https://github.com/ImranR98/Obtainium).
2. Toque em **Adicionar app** e cole a URL do repositório:
   `https://github.com/AndrExAgris/RachaConta`
3. O Obtainium baixa o APK da última release e avisa quando sair uma versão nova.

Também dá para baixar o APK direto da página [Releases](https://github.com/AndrExAgris/RachaConta/releases).

## Créditos

- **André** idealiza e desenha o app, decide o conteúdo, tem as ideias e testa.
- A programação é feita pelo **Claude Code** (Anthropic).
- Visual: [Open Design](https://github.com/AndrExAgris/OpenDesign).

## Licença

[GPL-3.0](LICENSE).
