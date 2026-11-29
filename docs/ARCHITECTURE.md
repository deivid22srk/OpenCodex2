# OpenCodex — Arquitetura

## 1. Visão geral

```
┌──────────────────────── App Android (Kotlin + Compose) ────────────────────────┐
│  UI (Compose)  ←→  AppViewModel  ←→  CodexClient (JSON-RPC)  ←→  RuntimeManager │
└────────────────────────────────────────────────────┬───────────────────────────┘
                                                     │ stdin/stdout (NDJSON)
                                         ┌───────────▼───────────┐
                                         │ libproot.so (jniLibs) │
                                         └───────────┬───────────┘
                                         ┌───────────▼───────────────────────────┐
                                         │ Rootfs Debian arm64 (filesDir)        │
                                         │  └─ /usr/local/bin/codex app-server   │
                                         │  └─ git, bash, ripgrep, curl, ssh…    │
                                         └───────────────────────────────────────┘
```

A UI **nunca fala com o shell**. Todo o fluxo passa pelo `codex app-server`
(JSON-RPC sobre stdio). Nenhum terminal interativo é exposto ao usuário;
existe apenas um visualizador de logs em Configurações > Avançado.

## 2. Módulos

| Pacote | Responsabilidade |
|---|---|
| `ui/` | Compose (theme, components, screens), AppViewModel, navegação manual |
| `codex/` | CodexClient (JSON-RPC), AuthManager (login real), modelos tolerantes |
| `runtime/` | RuntimeManager (proot/processos), EnvInstaller (rootfs+codex), AgentService (FGS) |
| `data/` | Prefs, SecretsStore (EncryptedSharedPreferences), ProjectStore (JSON) |

DI manual (sem Hilt/Dagger) via `AppContainer` — menos bytecode e build mais rápido.

## 3. Protocolo do `codex app-server` (validado na prática)

Validado contra **codex 0.172.0** (`rust-v0.172.0`, 2026-11-24). Foi gerado o
schema oficial (`codex app-server generate-json-schema`) e feito um **probe ao vivo**
do binário `codex-x86_64-unknown-linux-musl` durante o desenvolvimento.

- Framing: **NDJSON, sem campo `"jsonrpc"`**. Request `{id, method, params}`;
  resposta `{id, result|error}`; notificação `{method, params}`.
- Handshake: `initialize {clientInfo}` → depois notificação `initialized`.
- Sessão: `thread/start {cwd, approvalPolicy, sandbox, model?}` → `result.thread.id`.
- Turno: `turn/start {threadId, input:[{type:"text", text}]}` (+ `{type:"localImage", path}`).
- Streaming (notificações): `item/started`, `item/completed`,
  `item/agentMessage/delta {delta,itemId,threadId,turnId}`,
  `item/reasoning/summaryTextDelta`, `item/commandExecution/outputDelta`,
  `item/fileChange/patchUpdated {changes:[{path,kind,diff}]}`,
  `turn/started`, `turn/completed {threadId, turn{status,error?,durationMs}}`,
  `account/login/completed {success, error?}`.
- Aprovações (requests servidor→cliente): `item/commandExecution/requestApproval`
  e `item/fileChange/requestApproval`; resposta `{decision:"accept"|"acceptForSession"|"decline"|"cancel"}`.
- Auth: `getAuthStatus`, `account/login/start {type:"chatgpt"}` → `{loginId, authUrl}`
  (callback local em `127.0.0.1:1455`), `account/login/cancel`, `account/logout`.
- Modelos: `model/list` → usados no seletor (sem nomes fixados no código).
- Tipos de item suportados no parser: `agentMessage`, `reasoning`, `plan`,
  `commandExecution`, `fileChange`, `mcpToolCall`, `webSearch`, genéricos;
  `userMessage` é ignorado (eco local). Campos desconhecidos são tolerados.

## 4. Runtime Linux

- **proot 5.1.107.102** (build Termux, bionic aarch64, NDK r30, Android 24+) +
  **libtalloc 2.5.0** + **libandroid-shmem 0.7** + **loader estático**,
  empacotados como `libproot.so`/`libtalloc.so`/`libandroid-shmem.so`/
  `libproot-loader.so` em `jniLibs`
  (execução a partir de `nativeLibraryDir`, `extractNativeLibs=true` +
  `useLegacyPackaging=true`). Baixados no CI por `scripts/fetch-proot.sh` com
  **sha256 fixado** (nunca commitados). O `DT_NEEDED` do proot é
  `[libtalloc.so.2, libandroid-shmem.so, libc.so]` — sem o `libandroid-shmem.so`
  no APK o linker bionic falha com `CANNOT LINK EXECUTABLE`.
  O CI usa `patchelf` para remover o `DT_RUNPATH` do Termux e reescrever
  `DT_NEEDED libtalloc.so.2` → `libtalloc.so` (resolução direta no
  `nativeLibraryDir` via `LD_LIBRARY_PATH`).
  Este build do proot não embute o loader: o app aponta `PROOT_LOADER` para
  `libproot-loader.so` (binário estático, sem dependências).
  - Fallback defensivo no app: `libtalloc.so` também é copiado no 1º uso para
    `cacheDir/nativelib/libtalloc.so.2`.
- **Rootfs Debian trixie (minbase, arm64)** construído por `rootfs.yml` com
  debootstrap nativo em runner arm64 (`ubuntu-24.04-arm`), publicado no release
  `rootfs-v1` como `rootfs-debian-arm64.tar.xz` (+ `.sha256`). O app baixa com
  retomada (HTTP Range), valida sha256 e extrai preservando permissões, symlinks
  e hardlinks (commons-compress + `Os.symlink`/`Os.link`/`Os.chmod`); nós de
  dispositivo são ignorados (o proot faz bind de `/dev`, `/proc`, `/sys`).
- **DNS**: o Android não tem `/etc/resolv.conf` — o app grava um (`1.1.1.1`, `8.8.8.8`)
  a cada (re)instalação e o proot compartilha a rede do host.
- **config.toml** gerado pelo app: `sandbox_mode="danger-full-access"` +
  `approval_policy` escolhida pelo usuário (+ `model`, + TOML de MCP servers).
  O sandbox nativo do Codex (Landlock/seccomp/bubblewrap) não funciona dentro do
  proot/Android; o isolamento real é o sandbox de apps do Android + o rootfs, e o
  controle fino é pelas **aprovações na UI**.
- **Codex**: binário oficial `codex-aarch64-unknown-linux-musl` da release
  `rust-v0.172.0` do openai/codex, instalado em `/usr/local/bin/codex` (0755),
  com smoke test `codex --version`. Verificação de integridade: TLS do GitHub +
  CRC do gzip + smoke test (não há hash por asset publicado para este artefato —
  registrado como limitação). Verificação de atualização: API de releases.

## 5. Decisões registradas

1. **targetSdk 28** (minSdk 26): Android ≥10 bloqueia `execve` de binários em
   diretórios graváveis para apps com targetSdk ≥ 29. Com 28, o proot (a partir de
   `nativeLibraryDir`) e os binários do rootfs (via proot) executam normalmente —
   mesma abordagem do Termux. O app é distribuído por APK, fora da Play Store.
   Lint `ExpiredTargetSdkVersion` desativado explicitamente.
2. **Somente `arm64-v8a`** — meta de APK ≤ 15 MB.
3. **xz (tar.xz) para o rootfs** — menor download em dados móveis; extração via
   `org.tukaani:xz` (Java puro, ~280 KB). gzip seria mais rápido de extrair, mas
   ~2× maior no download.
4. **R8 minify + shrinkResources**; regras de keep do kotlinx.serialization.
5. **Sem baseline profile gerado** — exige execução em aparelho/emulador; anotado
   como trabalho futuro (a dependência `androidx.profileinstaller` não foi incluída).
6. **Foreground Service keep-alive** sempre que há um processo proot vivo
   (`RuntimeManager.startWithFallback` → `AgentService.keepAlive`) e
   **PARTIAL_WAKE_LOCK apenas durante turnos ativos**; ao fim do turno o FGS
   volta a keep-alive e só encerra quando app-server/comandos one-shot cessam
   (ociosidade). Documentação do phantom process killer na UI (Avançado) e no
   checklist.
7. **Encerramento por ociosidade**: o app-server é desligado após 10 min sem
   atividade e religado sob demanda (`RuntimeManager.ensureAlive`).
8. **Credenciais**: chave de API e token git em EncryptedSharedPreferences
   (Android Keystore); fallback não-cifrado registrado em log se o Keystore falhar.
9. **Fallback de execução**: se o app-server falhar ao iniciar, o usuário pode
   reinstalar o ambiente; `codex exec --json` permanece como caminho de contingência
   documentado (não implementado na v1 para reduzir superfície — o app-server é o
   protocolo oficial dos clientes ricos).

## 6. Compatibilidade

| Componente | Versão fixada |
|---|---|
| Codex | `rust-v0.172.0` |
| proot | `5.1.107.102` (Termux) |
| libtalloc | `2.5.0` (Termux) |
| libandroid-shmem | `0.7` (Termux) |
| Rootfs | `rootfs-v1` (Debian trixie minbase) |
| AGP / Kotlin / Gradle | 8.7.3 / 2.0.21 / 8.11.1 |
| Compose BOM | 2024.10.01 |

O protocolo do app-server evolui rápido: o cliente é tolerante (campos
desconhecidos ignorados, itens novos viram "Generic", notificações novas são
descartadas). Ao atualizar o Codex, revalidar com `generate-json-schema` +
probe (scripts no histórico de desenvolvimento).
