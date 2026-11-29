# Análise: compilar o Codex como biblioteca do app?

## Veredito (conclusão primeiro, como solicitado)

**A opção A (binário oficial musl dentro do proot) é a correta para a v1 — e provavelmente
para a v2 também.** A opção B (build bionic em `jniLibs`) é uma otimização futura
plausível, com custo real de manutenção; a opção C (cdylib/JNI no processo do app)
**não compensa** e não deve ser tentada. A hipótese do usuário foi **confirmada com
evidências** — com um detalhe importante que reforça A: o binário oficial do Codex é
**estático (musl)**, o que elimina o problema clássico de bibliotecas dentro do proot.

## Evidências coletadas (repositório openai/codex, release rust-v0.172.0 de 2026-11-24)

1. **Assets oficiais por plataforma**: `codex-aarch64-unknown-linux-musl.tar.gz`
   (127 MB) existe e é estático — roda dentro do proot sem portar nada. Também há
   `codex-app-server-aarch64-unknown-linux-musl` e `codex-package-*`.
2. **O Codex é um workspace Rust interno** (`codex-rs`: `codex-core`, `codex-exec`,
   `codex-app-server`, `codex-protocol`…). Não existe crate de FFI/C ABI pública,
   nem alvo `cdylib` publicado: **não há contrato estável para embutir (opção C)**.
   A API interna muda a cada release (o protocolo do app-server também evoluiu
   bastante entre v1 e v2 — validado durante o desenvolvimento deste app).
3. **O app-server existe justamente para clientes externos**: a interface estável
   oficial do Codex para UIs é o protocolo JSON-RPC do `app-server` (usado pela
   extensão do VS Code). Ou seja: o design oficial já isola o Codex em **processo
   próprio com IPC** — a opção C contraria o design do próprio projeto.
4. **Sandbox**: o sandbox nativo do Codex no Linux (Landlock/seccomp/bubblewrap —
   há até assets `bwrap-*musl` no release) não funciona dentro do proot/Android;
   rodar fora do proot (opção B) **não** resolve isso sozinho, e o controle por
   aprovações na UI é necessário em ambos os casos.
5. **Precedente Android/Termux**: existem empacotamentos do Codex CLI para Termux,
   o que indica que builds para Android são viáveis (B) mas exigem patches/infra
   própria — custo por release, sem garantia oficial.
6. **Tamanho**: `tar.gz` arm64 musl = 127 MB (~320 MB extraído). A opção A não
   afeta o APK (fica no rootfs, baixado à parte); B/C colocariam ~100+ MB de Rust
   dentro do APK ou exigiriam downloads equivalentes com toolchain próprio.

## Comparativo

| Critério | A: binário musl no proot (adotado) | B: build bionic em jniLibs | C: cdylib/JNI no app |
|---|---|---|---|
| Portabilidade / porting | nenhum (binário oficial) | patches + CI com NDK a cada release | alto; sem ABI estável |
| Atualizações do Codex | troca de URL/tag; app já verifica releases | rebuild + validação por release | rebuild + risco de quebra de API |
| Overhead de execução | ptrace do proot (~5–15% em syscall-heavy) | nativo | nativo |
| RAM / bateria | processo separado, idle-shutdown implementado | menos um processo | menos um processo |
| Isolamento/crash | crash do Codex não derruba o app | isolado (processo) | **crash Rust = crash do app** |
| Sandbox/aprovações | igual (por aprovações na UI) | igual | igual, mas sem isolamento de processo |
| APK | inalterado (~≤15 MB) | +~100 MB ou download extra | +~100 MB |
| Manutenção | baixa | média/alta | muito alta |
| Licenças | Apache-2.0 (Codex), GPL/LGPL (proot/talloc) — notas incluídas | idem + redistribuição de build próprio | idem, linking dinâmico em processo do app |

## Decisão de implementação

- **A implementada** com a interface `CodexClient` isolando a UI do transporte
  (equivalente ao `CodexTransport` solicitado: trocar A→B/C exigiria mudar apenas
  a camada `codex/`, não as telas).
- Métricas para reavaliar B no futuro: latência percebida na partida do agente e
  overhead do ptrace em comandos longos (ex.: builds dentro do rootfs).
- C descartada: sem ABI estável, crash compartilhado, e contra o design oficial
  (app-server já é a fronteira suportada).
