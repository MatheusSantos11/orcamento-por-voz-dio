package dio.budgeting;

import dio.budgeting.domain.Category;
import dio.budgeting.domain.audit.AuditStep;
import dio.budgeting.domain.audit.AuditTrail;
import dio.budgeting.infrastructure.persistence.repository.TransactionEntityRepository;
import dio.budgeting.support.FakeOpenAi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;

/** O fluxo de voz inteiro, do upload do áudio até a resposta falada, com uma OpenAI simulada. */
@SpringBootTest
@ActiveProfiles("test")
class VoiceCommandTest {
    private static final byte[] AUDIO = {1, 2, 3};
    private static final FakeOpenAi openAi = new FakeOpenAi();

    @Autowired
    TransactionEntityRepository transactions;

    @Autowired
    JsonMapper json;

    @MockitoSpyBean
    AuditTrail auditTrail;

    MockMvcTester mvc;

    @DynamicPropertySource
    static void useFakeOpenAi(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.openai.base-url", openAi::url);
    }

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcTester.from(context);
        transactions.deleteAll();
        openAi.reset();
    }

    @Test
    void should_saveTransactionAndAuditEveryStep_when_commandIsValid() {
        openAi.hears("Gastei 80 reais no mercado\n")
                .callsTool("persist-transaction", """
                        {"input":{"description":"Mercado","amount":8000,"category":"GROCERIES"}}""")
                .answers("Pronto, registrei 80 reais no mercado.");

        var response = send(AUDIO);

        assertThat(response).hasStatusOk().hasContentTypeCompatibleWith("audio/mp3");
        assertThat(response).bodyText().isEqualTo("voz: Pronto, registrei 80 reais no mercado.");
        assertThat(transactions.findAll()).singleElement().satisfies(transaction -> {
            assertThat(transaction.getDescription()).isEqualTo("Mercado");
            assertThat(transaction.getAmount()).isEqualTo(8000);
            assertThat(transaction.getCategory()).isEqualTo(Category.GROCERIES);
        });

        var audit = readAudit(response.getResponse().getHeader("X-Command-Id"));
        assertThat(audit).bodyJson().extractingPath("$[*].step").asArray()
                .containsExactly("TRANSCRIPTION", "TOOL_EXECUTED", "ANSWER");
        assertThat(audit).bodyJson().extractingPath("$[0].output").isEqualTo("Gastei 80 reais no mercado");
        assertThat(audit).bodyJson().extractingPath("$[1].tool").isEqualTo("persist-transaction");
        assertThat(audit).bodyJson().extractingPath("$[1].input").asString().contains("8000", "GROCERIES");
        assertThat(audit).bodyJson().extractingPath("$[2].output").isEqualTo("Pronto, registrei 80 reais no mercado.");
    }

    @Test
    void should_tellTheModelTheValueInReais_when_transactionIsSaved() {
        openAi.hears("Gastei 80 reais no mercado")
                .callsTool("persist-transaction", """
                        {"input":{"description":"Mercado","amount":8000,"category":"GROCERIES"}}""")
                .answers("Pronto.");

        send(AUDIO);

        assertThat(toolResultSentToTheModel()).contains("\"value\":80.0");
    }

    @Test
    void should_saveNothingAndExplainToTheModel_when_amountIsMissing() {
        openAi.hears("Gastei no mercado")
                .callsTool("persist-transaction", """
                        {"input":{"description":"Mercado","amount":0,"category":"GROCERIES"}}""")
                .answers("Quanto foi?");

        var response = send(AUDIO);

        assertThat(response).hasStatusOk().bodyText().isEqualTo("voz: Quanto foi?");
        assertThat(transactions.findAll()).isEmpty();
        assertThat(toolResultSentToTheModel()).isEqualTo("O valor do gasto precisa ser maior que zero.");

        var audit = readAudit(response.getResponse().getHeader("X-Command-Id"));
        assertThat(audit).bodyJson().extractingPath("$[*].step").asArray()
                .containsExactly("TRANSCRIPTION", "TOOL_REJECTED", "ANSWER");
        assertThat(audit).bodyJson().extractingPath("$[1].output")
                .isEqualTo("O valor do gasto precisa ser maior que zero.");
    }

    @Test
    void should_saveNothing_when_modelInventsACategory() {
        openAi.hears("Gastei 50 reais no cinema")
                .callsTool("persist-transaction", """
                        {"input":{"description":"Cinema","amount":5000,"category":"CINEMA"}}""")
                .answers("Não tenho uma categoria para isso.");

        var response = send(AUDIO);

        assertThat(response).hasStatusOk();
        assertThat(transactions.findAll()).isEmpty();
        assertThat(readAudit(response.getResponse().getHeader("X-Command-Id")))
                .bodyJson().extractingPath("$[1].step").isEqualTo("TOOL_REJECTED");
    }

    @Test
    void should_undoTheTransaction_when_auditCannotBeSaved() {
        openAi.hears("Gastei 80 reais no mercado")
                .callsTool("persist-transaction", """
                        {"input":{"description":"Mercado","amount":8000,"category":"GROCERIES"}}""");
        doThrow(new IllegalStateException("auditoria fora do ar"))
                .when(auditTrail).record(argThat(entry -> entry.step() == AuditStep.TOOL_EXECUTED));

        assertThat(send(AUDIO)).hasStatus(500);
        assertThat(transactions.findAll()).isEmpty();
    }

    @Test
    void should_returnCommandIdAndHideProviderError_when_openAiFails() {
        openAi.hears("Gastei 80 reais no mercado")
                .failsWith(401, "Incorrect API key provided: sk-proj-****abcd.");

        var response = send(AUDIO);

        assertThat(response).hasStatus(500);
        assertThat(response).bodyText().doesNotContain("sk-proj");
        var audit = readAudit(commandIdFromError(response));
        assertThat(audit).bodyJson().extractingPath("$[*].step").asArray().containsExactly("TRANSCRIPTION", "FAILURE");
        assertThat(audit).bodyJson().extractingPath("$[1].output").isEqualTo("Erro ao executar o comando.");
        assertThat(audit).bodyText().doesNotContain("sk-proj");
    }

    @Test
    void should_answerInText_when_voiceIsUnavailable() {
        openAi.hears("Gastei 80 reais no mercado")
                .callsTool("persist-transaction", """
                        {"input":{"description":"Mercado","amount":8000,"category":"GROCERIES"}}""")
                .answers("Pronto, já registrei.")
                .failsToSpeak();

        var response = send(AUDIO);

        assertThat(response).hasStatusOk().hasContentTypeCompatibleWith("text/plain");
        assertThat(response).bodyText().isEqualTo("Pronto, já registrei.");
        assertThat(transactions.findAll()).hasSize(1);

        var audit = readAudit(response.getResponse().getHeader("X-Command-Id"));
        assertThat(audit).bodyJson().extractingPath("$[*].step").asArray()
                .containsExactly("TRANSCRIPTION", "TOOL_EXECUTED", "ANSWER", "FAILURE");
        assertThat(audit).bodyJson().extractingPath("$[3].output")
                .isEqualTo("Erro ao gerar a voz. A resposta foi em texto.");
    }

    @Test
    void should_turnReasoningOff_when_callingTheModelWithTools() {
        openAi.hears("Oi").answers("Oi!");

        send(AUDIO);

        var request = openAi.chatRequests().get(0);
        assertThat(request.get("model").asString()).isEqualTo("gpt-6-luna");
        assertThat(request.get("reasoning_effort").asString()).isEqualTo("none");
        assertThat(request.get("tools").size()).isEqualTo(2);
    }

    @Test
    void should_notCallTheModel_when_audioIsUnintelligible() {
        openAi.hears("  \n");

        var response = send(AUDIO);

        assertThat(response).hasStatus(400).bodyJson().extractingPath("$.detail")
                .isEqualTo("Não entendi o áudio. Tente gravar de novo.");
        assertThat(openAi.chatRequests()).isEmpty();
    }

    @Test
    void should_returnBadRequest_when_audioIsEmpty() {
        assertThat(send(new byte[0])).hasStatus(400).bodyJson().extractingPath("$.detail")
                .isEqualTo("O arquivo de áudio está vazio.");
    }

    private MvcTestResult send(byte[] audio) {
        return mvc.post().uri("/transactions/ai").multipart()
                .file(new MockMultipartFile("file", "gasto.m4a", "audio/mp4", audio))
                .exchange();
    }

    private MvcTestResult readAudit(String commandId) {
        return mvc.get().uri("/transactions/ai/{commandId}/audit", commandId).exchange();
    }

    private String commandIdFromError(MvcTestResult response) {
        return json.readTree(response.getResponse().getContentAsByteArray()).get("commandId").asString();
    }

    /** Na segunda chamada ao modelo, a última mensagem é o resultado da ferramenta. */
    private static String toolResultSentToTheModel() {
        var messages = openAi.chatRequests().get(1).get("messages");
        var last = messages.get(messages.size() - 1);
        assertThat(last.get("role").asString()).isEqualTo("tool");
        return last.get("content").asString();
    }
}
