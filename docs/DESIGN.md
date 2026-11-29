# OpenCodex — Design System

Extraído das **5 imagens de referência** enviadas pelo usuário (poster marketing do
estilo "OpenBot": fundo preto, acentos roxo/laranja/rosa, cartões escuros arredondados,
cartão de aprovação branco). As imagens divergem entre si (cada uma mostra uma tela
diferente); adotamos o **estilo comum** a todas e mapeamos para as telas do OpenCodex.
Decisão registrada conforme instrução do prompt (seção 7.4).

## 1. Paleta (hex extraído das imagens)

| Uso | Hex | Origem |
|---|---|---|
| Fundo geral | `#0A0A0E` | fundo preto das imagens |
| Superfície (cartões/bolhas) | `#121218` | bolhas de chat escuras |
| Superfície alta (cartões de comando/entrada) | `#1A1A23` | barra de busca / cards |
| Contorno | `#2A2A36` | divisores sutis |
| Texto primário | `#F2F2F7` | títulos "Agents in your pocket" |
| Texto secundário | `#9A9AA5` | subtítulos "Agents ask before they act." |
| Texto terciário | `#6C6C78` | timestamps |
| **Roxo** (acento primário) | `#A98BFF` | "in your pocket", ícones |
| **Rosa/magenta** (usuário, aprovação) | `#E85DCE` | bolha do usuário, "one tap" |
| **Laranja** (destaque secundário) | `#FF8A3D` | "anywhere", ícone do menu |
| Verde (sucesso) | `#3DDC84` | estados ok |
| Vermelho (erro/parar) | `#FF5A5F` | estados de falha |
| Cartão de aprovação (claro) | `#FFFFFF` | "Campaign Analyst asks for approval" |
| Botões pill do cartão claro | `#E9E9EC` (texto `#111111`) | "Allow" / "Deny" |

## 2. Tipografia

- Fonte do sistema (Roboto) — as imagens usam sans geométrica; mantenho a do sistema
  para **leveza** (zero MB de fontes no APK).
- Títulos: Bold, tracking negativo (−0.3 a −0.5sp), 28–34sp.
- Corpo: 14–15sp, line-height 1.45.
- Código/comandos/diffs: **monoespaçada** 11–13sp.

## 3. Forma e espaçamento

| Elemento | Valor |
|---|---|
| Cartões | raio 16–18dp |
| Bolhas de chat | raio 18dp (canto interno 4dp) |
| Bottom sheet (aprovação) | raio topo 28dp |
| Botões pill | raio 24dp, altura ~44dp |
| Padding de tela | 20–24dp |
| Espaço entre cards | 4–10dp |
| Elevação | 0 (profundidade por cor de superfície, como nas imagens) |

## 4. Componentes por tela

### Setup (etapa de instalação)
- Título grande "OpenCodex" + subtítulo acinzentado.
- Lista de etapas com **dot colorido** por estado (cinza pendente, laranja ativo,
  verde ok, vermelho falhou).
- Barra de progresso linear roxa com % e bytes; botões "Tentar novamente"/"Cancelar".
- Link discreto "ver log técnico" (expande bloco monoespaçado).
- Estados: vazio (pré-início), progresso, erro (card vermelho com mensagem), pronto (botão "Continuar").

### Login
- Dois cartões escuros: "Conta ChatGPT" (botão roxo primário) e "Chave de API OpenAI"
  (campo `sk-…` + botão salvar). Mensagem de status em verde/vermelho.

### Início (lista de projetos)
- Header "OpenCodex" + status de conta.
- Pills de ação: "Novo projeto" (+) e "Clonar repositório" — fundo `#1A1A23`, ícone roxo.
- Seção "Projetos": cartões com **dot roxo**, nome bold, "aberto em …" cinza, "abrir ›" roxo à direita.
- FAB roxo "+"; barra de filtro por texto.
- Estado vazio: título + explicação (como nas imagens, sem ilustrações fabricadas).

### Agente (tela principal — imagem "aprovar_acao_do_agente")
- Topo: seta voltar, nome do projeto bold, status "Respondendo…" em roxo, ícones de
  mudanças/arquivos/configurações.
- **Mensagem do usuário**: bolha rosa-magenta alinhada à direita, texto preto.
- **Mensagem do agente**: cartão escuro à esquerda com markdown leve.
- **Raciocínio**: linha "● Raciocínio" recolhível (cinza).
- **Cartão de comando**: ícone de status (spinner laranja / check verde / X vermelho),
  comando monoespaçado, duração, saída recolhível (+/−).
- **Cartão de edição de arquivos**: "Alterações em N arquivo(s)" + diff unificado colorido.
- **Aprovação**: bottom sheet **branco** — "OpenCodex asks for approval", ícone de escudo,
  "Run a command", comando em caixa cinza clara monoespaçada, botões pill
  [Negar] [Sempre (sessão)] [Aprovar] e rodapé "Aguardando sua aprovação" em rosa.
- Entrada: pill `#1A1A23` "Descreva a tarefa…" + botões anexo (imagem) e enviar/parar
  (círculo roxo / vermelho).
- Rodapé: "modelo: … · aprovação: …" em 10sp cinza.

### Revisão de mudanças
- Lista lateral de arquivos (laranja) + diff unificado com +verde/−vermelho/@@roxo.

### Arquivos
- Árvore com ícones pasta (laranja) / arquivo, viewer somente-leitura monoespaçado.

### Configurações
- Cartões por seção (Conta, Modelo, Aprovações, Ambiente, MCP, Avançado).

## 5. Animações (sutis e baratas)
- Transição entre telas: fade 150ms (sem slides pesados).
- Expansão de cartões: `animateContentSize`.
- Deltas de streaming: buffer de ~60ms (≤16 atualizações/s) para manter 60fps.
- Botões: ripple padrão do Material.

## 6. Estados
- Vazio (nenhum projeto/sem diff), carregando (spinners/progresso), erro (mensagens
  vermelhas nos cards), conectando ("conectando…"/"Codex conectado"), ocupado
  ("Respondendo…" + spinner + botão parar).

## 7. O que NÃO veio das imagens
- Ilustrações 3D/feltro (personagens) não são reutilizáveis — o app não as usa.
- As imagens mostram um app multi-agente diferente ("OpenBot"); o estilo visual foi
  transferido, mas os componentes seguem o fluxo real do Codex (thread/turn/approvals).
