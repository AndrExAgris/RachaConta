# Racha Conta

App Android (Kotlin, Jetpack Compose, Room). O plano está em `PLANO.md`; itens adiados em `PENDENCIAS.md`.

## Antes de qualquer tarefa: versão do Open Design

O visual vem do Open Design ([AndrExAgris/OpenDesign](https://github.com/AndrExAgris/OpenDesign), clone em `~/Projetos/OpenDesign`). A cópia deste projeto fica em `opendesign/` (módulo Gradle `:opendesign`) e **nunca é editada aqui**. A versão em uso está em `OPEN-DESIGN-VERSAO`.

No início de qualquer tarefa, antes do que foi pedido:

1. Atualize o clone (`git -C ~/Projetos/OpenDesign pull --ff-only`, se houver rede) e compare `OPEN-DESIGN-VERSAO` com `~/Projetos/OpenDesign/VERSION`.
2. Se a deste projeto for mais antiga, leia o `CHANGELOG.md` do OpenDesign de todas as versões depois dela, reinstale a cópia (na raiz do OpenDesign: `python3 ferramentas/instalar.py android ../RachaConta/opendesign`), faça o que a seção "Nos projetos" de cada versão pede (da mais antiga para a mais nova), rode `./gradlew assembleDebug testDebugUnitTest` e grave a versão nova em `OPEN-DESIGN-VERSAO`.
3. Só depois siga com a tarefa pedida e conte na resposta que o Open Design foi atualizado.

Componente que faltar no Open Design: crie no app seguindo as regras dele e anote em `PENDENCIAS.md` como candidato.

## Estrutura

- `app/src/main/kotlin/.../logica/`: cálculo puro (divisão, saldos, acerto), com testes em `app/src/test`.
- `app/src/main/kotlin/.../dados/`: Room e backup JSON.
- `app/src/main/kotlin/.../ui/`: telas Compose.

## Release

Tag `v*` → GitHub Actions (`.github/workflows/release.yml`) gera o APK assinado e publica o Release. Suba `versionCode` e `versionName` em `app/build.gradle.kts` antes de cada tag. O keystore (temporário, fase de testes) está em `~/Documents/Backup/ChavesApps/RachaConta/`, e os secrets do repositório são `KEYSTORE_BASE64`, `KEYSTORE_SENHA`, `CHAVE_ALIAS` e `CHAVE_SENHA`.
