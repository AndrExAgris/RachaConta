# Pendências

Itens adiados e ideias para depois.

## Candidatos ao Open Design

Componentes criados no próprio app (em `app/.../ui/Comum.kt`) seguindo as regras do Open Design, porque o design system ainda não tem:

- **Campo de valor em dinheiro** (`CampoCentavos`): dígitos entram pela direita, como numa maquininha (1234 → R$ 12,34), com versão grande para o topo de formulário. Vazio fica apagado ("R$ 0,00"), sem parecer preenchido.
- **Chips de escolha** (`Chip`/`Chips`): seleção de pessoas em fileira que quebra linha. Hoje usa o `FilterChip` do Material 3 com as cores do tema.
- **Barra de proporção** (`BarraProporcao`): duas quantidades lado a lado (o que eu devo × o que me devem).
- **Menu flutuante** (`MenuFlutuante`, em `ui/Menu.kt`): as escolhas de uma folha inferior num cartão um pouco abaixo do meio da tela, para o dedo não tampar o que se lê. Substitui o `OdFolhaInferior` em todo o app. Proposta para o Open Design: uma opção de posição no `OdFolhaInferior` ou um componente novo.
- **Ícones que faltam:** compartilhar, câmera, imagem, salvar e abrir arquivo, desenhados no app em `ui/Icones.kt`; e um de repetir (os recorrentes usam o de refazer).
- **Linha de data e hora** (`CampoDataHora`): "Agora · toque para mudar" e, ao tocar, calendário e relógio.

## Limitações conhecidas

- **Telegram:** o Telegram não aceita abrir uma conversa por número já com o texto. O Cobrar abre o Telegram com a mensagem pronta e a pessoa escolhe a conversa.
- **WhatsApp:** números sem código do país recebem +55 (Brasil). Telefone de outro país precisa ser salvo com o "+".
- **Importar dos contatos:** o seletor mostra só contatos com telefone, porque é o que dá para ler sem pedir permissão de ler a agenda.
- **Pessoa sem saldo, mas com histórico:** só dá para arquivar, não apagar, para não mudar lançamentos antigos.
- **Gastos recorrentes** entram quando o app é aberto (ou volta para a frente), não com ele fechado. São só da conta geral, não de eventos. O que passou durante uma pausa não é lançado.
- **Lembrete de dívida antiga:** vale para as dívidas entre você e outra pessoa na conta geral, nos dois sentidos. O Android escolhe a hora do dia. O prazo não vai no backup, como as outras preferências.
- **PDF e imagem do rolê** não levam as fotos dos gastos. Um rolê com perto de 200 lançamentos não cabe mais numa imagem legível: o app pede para usar o PDF.
- **Rolê recebido:** abrir direto do WhatsApp depende de ele entregar o arquivo como tipo desconhecido (`application/octet-stream`). Se o app não aparecer para abrir, salve o arquivo e use Mais, Importar rolê recebido.
- **Uma foto por gasto.** Pagamento e dívida não têm foto nem observação.
- **Testes de interface:** as telas são testadas sem emulador (Robolectric), com o banco de verdade. Não há testes num aparelho real: teclado, WhatsApp, contatos e o seletor de arquivos precisam ser conferidos à mão.

## Ideias para depois

- Escolher a ordem da lista de saldos (por valor ou por nome).

## Cobrar (v0.4.0)

- SMS não tem botão próprio: vai pela folha de compartilhar do Android.
- O Open Design não tem ícone de compartilhar; o botão "Compartilhar…" vai sem ícone. Candidato a ícone novo.
