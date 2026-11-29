# OpenCodex

[![build](https://github.com/deivid22srk/OpenCodex2/actions/workflows/build.yml/badge.svg)](https://github.com/deivid22srk/OpenCodex2/actions/workflows/build.yml)
[![rootfs](https://github.com/deivid22srk/OpenCodex2/actions/workflows/rootfs.yml/badge.svg)](https://github.com/deivid22srk/OpenCodex2/actions/workflows/rootfs.yml)

App Android **nativo** para programar pelo celular conversando com o agente de código
[Codex](https://github.com/openai/codex) da OpenAI — **sem terminal**.

- **Download do APK (nightly):**
  <https://github.com/deivid22srk/OpenCodex2/releases/download/nightly/OpenCodex-arm64.apk>
  (sha256 ao lado do APK no mesmo release)
- Repositório: <https://github.com/deivid22srk/OpenCodex2>

## Como funciona

```
UI Compose  ⇄  JSON-RPC (stdio)  ⇄  codex app-server  ⇄  OpenAI
                    ↑
              proot + Debian arm64 (instalado no 1º uso, dentro do app)
```

- O **Codex CLI oficial** (binário Rust musl arm64) roda em um ambiente Debian
  embutido via **proot**, sem root. O usuário vê apenas uma UI de chat: mensagens em
  streaming, cartões de comandos com saída e duração, cartões de edição de arquivos
  com diff, raciocínio recolhível, e **aprovações em um toque** (bottom sheet).
- Login **real** pelo fluxo oficial: conta **ChatGPT** (OAuth com callback local) ou
  **chave de API** (registrada pelo próprio `codex login --with-api-key`).
- **Foreground Service keep-alive**: enquanto o ambiente Linux está ativo, uma
  notificação discreta mantém o app priorizado (protege o proot do "phantom
  process killer" do Android 12+); durante turnos do agente, um wake lock parcial
  evita que o aparelho suspenda a execução.
- `git clone`, diffs e arquivos do projeto ficam em `/root/workspace` dentro do rootfs.
- Modelo, esforço de raciocínio, política de aprovações, AGENTS.md e MCP servers
  configuráveis na UI. Nenhum segredo vai para logs ou para o git.

## Instalação

1. Baixe `OpenCodex-arm64.apk` (arm64-v8a) e instale (permitir apps de fontes desconhecidas).
2. Abra o app: o setup baixa o Debian (~40–90 MB) e o Codex (~130 MB) com progresso e retomada.
3. Entre com sua conta ChatGPT ou chave de API.
4. Crie um projeto e converse com o agente.

## Requisitos

- Android 8.0+ (arm64-v8a). Recomendado Android 10+.
- O Android 12+ pode encerrar processos em background ("phantom process killer");
  durante um turno o app mantém um serviço em primeiro plano. Se o ambiente for
  encerrado pelo sistema, reabra o projeto — ele reinicia automaticamente.

## Build do código-fonte

```bash
./gradlew assembleRelease        # requer os .so de proot em jniLibs (scripts/fetch-proot.sh)
./gradlew lintRelease testReleaseUnitTest
```

CI: `.github/workflows/build.yml` (APK nightly) e `.github/workflows/rootfs.yml`
(Debian via debootstrap em runner arm64).

## Segurança do desenvolvedor

- O keystore de release **não** está no git. Faça backup do arquivo + senha
  (fornecidos separadamente ao dono do projeto): sem ele, não há atualização
  por cima do APK instalado.
- Se você compartilhou um token do GitHub em chat, **revogue e gere outro** em
  <https://github.com/settings/tokens>.

## Licenças

MIT (código deste repositório). Veja `THIRD_PARTY_NOTICES.md` para proot (GPL),
talloc (LGPL), Codex (Apache-2.0) e o rootfs Debian.
