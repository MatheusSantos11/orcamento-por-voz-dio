# Orçamento por voz

API que registra gastos a partir de um áudio. A pessoa grava "Gastei 80 reais no mercado", a IA entende o pedido, a aplicação salva o gasto e responde em voz ou em texto.

Esta é a minha versão do projeto final da [trilha de Spring Boot da DIO](https://github.com/digitalinnovationone/dio-spring-boot-learning-track). O projeto base é do expert Thiago Poiani e está no primeiro commit, sem alterações. A minha evolução foi a **validação e a auditoria do que a IA faz**.

## O que o projeto faz

```mermaid
flowchart TB
    audio["Áudio enviado"] --> texto["Transcrição em texto"]
    texto --> ia["IA escolhe uma ferramenta"]
    ia --> valido{"Gasto válido?"}
    valido -- sim --> salvo["Gasto e auditoria<br/>salvos juntos"]
    valido -- não --> recusado["Recusa registrada<br/>na auditoria"]
    salvo --> resposta["Resposta em voz,<br/>ou em texto se a voz falhar"]
    recusado --> resposta
```

| Endpoint | O que faz |
|---|---|
| `POST /transactions/ai` | Recebe um áudio e responde em MP3, ou em texto se a geração de voz falhar |
| `GET /transactions/ai/{id}/audit` | Mostra cada passo da IA em um comando de voz |
| `POST /transactions` | Registra um gasto sem IA, com `amount` em centavos |
| `GET /transactions/{categoria}` | Lista os gastos, com `amount` em reais. As categorias são `GROCERIES`, `PHARMA` e `AUTO` |

## A melhoria: validação e auditoria da IA

No projeto base, a aplicação salvava tudo o que a IA mandasse, e ninguém conseguia saber depois o que ela tinha feito. Agora:

- **Gasto inválido não é salvo.** Descrição vazia, valor zero ou negativo e categoria ausente são recusados no domínio, por onde passam tanto a voz quanto a API REST. A IA recebe o motivo da recusa e pode explicar à pessoa.
- **Cada passo fica registrado.** A auditoria guarda o texto ouvido, a ferramenta que a IA chamou, o que ela enviou, o resultado e a resposta final.
- **Não existe gasto criado pela IA sem registro.** Os dois são salvos na mesma transação do banco. Se o registro falhar, o gasto é desfeito.
- **A auditoria só cresce.** Não há código para alterar nem apagar um registro, e a IA não tem ferramenta para consultá-la.
- **Ficar sem voz não derruba o comando.** O gasto já pode ter sido salvo, então a resposta vem em texto, e a falha fica registrada.
- **Erro da OpenAI não vaza.** Quem chamou a API recebe só o id do comando, e a auditoria diz em que etapa ele parou. O erro completo fica no log do servidor, porque pode trazer um pedaço da chave.

Também corrigi um erro do projeto base. Os valores são guardados em centavos, mas voltavam sem conversão, e R$ 80,00 aparecia como `8000.0`.

### Exemplo de auditoria

Este é o registro de um comando no modo de demonstração, que não tem voz:

```json
[
  {
    "moment": "2027-01-01T00:30:04.604285Z",
    "step": "TRANSCRIPTION",
    "tool": null,
    "input": null,
    "output": "Gastei 80 reais no mercado"
  },
  {
    "moment": "2027-01-01T00:30:04.821272Z",
    "step": "TOOL_EXECUTED",
    "tool": "persist-transaction",
    "input": "{\"input\":{\"description\":\"Mercado\",\"amount\":8000,\"category\":\"GROCERIES\"}}",
    "output": "{\"id\":\"3e680351-aa1a-4fd7-b5ab-eb30900d5451\",\"description\":\"Mercado\",\"category\":\"GROCERIES\",\"value\":80.0}"
  },
  {
    "moment": "2027-01-01T00:30:04.838277Z",
    "step": "ANSWER",
    "tool": null,
    "input": null,
    "output": "Pronto! Registrei 80 reais em mercado."
  },
  {
    "moment": "2027-01-01T00:30:04.852270Z",
    "step": "FAILURE",
    "tool": null,
    "input": null,
    "output": "Erro ao gerar a voz. A resposta foi em texto."
  }
]
```

### Modelos da OpenAI

A OpenAI [vai desligar](https://developers.openai.com/api/docs/deprecations) os três modelos usados no projeto base no começo de 2027:

| Modelo | Sai do ar em | Como ficou aqui |
|---|---|---|
| `gpt-4o-mini-tts`, da voz | 06/01/2027 | Não há substituto na mesma API. Depois dessa data, a resposta vem em texto |
| `gpt-4o-mini`, da conversa | 14/01/2027 | Trocado por `gpt-6-luna`, o substituto indicado. Para usar ferramentas nesta API, ele exige `reasoning_effort=none` |
| `whisper-1`, da transcrição | 26/02/2027 | Mantido por enquanto. O substituto para arquivos, `gpt-transcribe`, não aceita o parâmetro `language` usado aqui |

### Onde está no código

| Arquivo | Papel |
|---|---|
| [`Transaction`](src/main/java/dio/budgeting/domain/Transaction.java) | Regras para um gasto ser aceito |
| [`AuditedToolCallback`](src/main/java/dio/budgeting/infrastructure/ai/AuditedToolCallback.java) | Envolve cada ferramenta da IA e registra o que aconteceu (padrão Decorator) |
| [`VoiceAssistant`](src/main/java/dio/budgeting/infrastructure/ai/VoiceAssistant.java) | Conduz o comando de voz do começo ao fim. Antes, isso ficava no controller |
| [`AuditTrail`](src/main/java/dio/budgeting/domain/audit/AuditTrail.java) | Contrato da auditoria no domínio, implementado com JPA na infraestrutura |
| [`FakeOpenAi`](src/test/java/dio/budgeting/support/FakeOpenAi.java) | OpenAI simulada, usada nos testes e no modo de demonstração |

## Como executar

Você precisa do Java 25. Os comandos são para Bash; no Windows, use o Git Bash.

### Demonstração, sem chave e sem Docker

```bash
./gradlew bootTestRun
```

Sobe com um banco em memória e uma OpenAI simulada, que entende qualquer áudio como "Gastei 80 reais no mercado" e não tem voz, então a resposta vem em texto.

### Com a OpenAI

Precisa também do Docker aberto e de uma [chave da API](https://platform.openai.com/api-keys) com crédito. O MySQL sobe sozinho pelo Docker Compose.

```bash
export OPENAI_API_KEY="sua-chave"
./gradlew bootRun
```

## Como testar o fluxo principal

Com a aplicação no ar:

```bash
# 1. Envia um áudio e mostra os cabeçalhos e a resposta
curl -i -F "file=@src/test/resources/audio/recording-1.m4a" http://localhost:8080/transactions/ai

# 2. Mostra o que a IA fez. Troque ID pelo valor do cabeçalho X-Command-Id
curl http://localhost:8080/transactions/ai/ID/audit

# 3. Lista os gastos de mercado
curl http://localhost:8080/transactions/GROCERIES

# 4. Tenta registrar um gasto sem valor e recebe o motivo da recusa
curl -H "Content-Type: application/json" -d '{"description":"Mercado","category":"GROCERIES","amount":0}' http://localhost:8080/transactions
```

Se a voz ainda estiver disponível na OpenAI, troque o `-i` do primeiro comando por `-o resposta.mp3 -D -`, para salvar o MP3 e ver os cabeçalhos.

Os testes automáticos rodam sem chave e sem Docker, e o GitHub Actions os executa a cada push:

```bash
./gradlew test
```

Os testes terminados em `IT` usam a OpenAI de verdade e só rodam quando `OPENAI_API_KEY` está definida.

## Tecnologias

- Java 25 e Spring Boot 4
- Spring AI 2, com os modelos da OpenAI para transcrição, conversa com Tool Calling e voz
- Spring Data JPA com MySQL, e H2 nos testes
- Docker Compose, JUnit, Mockito e GitHub Actions

## Limites

- Não há login. Em produção, os endpoints precisariam de autenticação, principalmente o da auditoria.
- A auditoria guarda o que a pessoa falou, que é dado pessoal, e ainda não tem um prazo para apagar os registros.
- A validação garante que o gasto faz sentido, não que a IA ouviu certo. Se ela entender 18 em vez de 80, o gasto é salvo, e é a auditoria que permite descobrir o erro.
