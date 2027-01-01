package dio.budgeting;

import com.google.genai.Client;
import dio.budgeting.infrastructure.persistence.repository.TransactionEntityRepository;
import dio.budgeting.support.FakeAi;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import java.util.Base64;
import java.util.Optional;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

/** O que muda no fluxo de voz com o perfil "gemini". As regras são as mesmas de {@link VoiceCommandTest}. */
@SpringBootTest
@ActiveProfiles({"test", "gemini"})
class GeminiVoiceCommandTest {
    private static final byte[] AUDIO = {1, 2, 3};
    private static final int WAV_HEADER_SIZE = 44;
    private static final FakeAi gemini = new FakeAi();

    @Autowired
    TransactionEntityRepository transactions;

    MockMvcTester mvc;

    @DynamicPropertySource
    static void useFakeGemini(DynamicPropertyRegistry registry) {
        registry.add("GEMINI_API_KEY", () -> FakeAi.KEY);
        registry.add("spring.ai.openai.base-url", gemini::geminiOpenAiUrl);
        Client.setDefaultBaseUrls(Optional.of(gemini.geminiUrl()), Optional.empty());
    }

    @AfterAll
    static void useRealGemini() {
        Client.setDefaultBaseUrls(Optional.empty(), Optional.empty());
    }

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcTester.from(context);
        transactions.deleteAll();
        gemini.reset();
    }

    @Test
    void should_saveTransactionAndAnswerInWav_when_commandIsValid() {
        gemini.hears("Gastei 80 reais no mercado")
                .callsTool("persist-transaction", """
                        {"input":{"description":"Mercado","amount":8000,"category":"GROCERIES"}}""", "assinatura")
                .answers("Pronto, registrei 80 reais no mercado.");

        var response = send();

        assertThat(response).hasStatusOk().hasContentTypeCompatibleWith("audio/wav");
        assertThat(response).headers().hasHeaderSatisfying("Content-Disposition",
                values -> assertThat(values).singleElement().asString().contains("audio.wav"));
        var wav = response.getResponse().getContentAsByteArray();
        assertThat(new String(wav, 0, 4, UTF_8)).isEqualTo("RIFF");
        assertThat(new String(wav, WAV_HEADER_SIZE, wav.length - WAV_HEADER_SIZE, UTF_8))
                .isEqualTo("voz: Pronto, registrei 80 reais no mercado.");
        assertThat(transactions.findAll()).singleElement()
                .satisfies(transaction -> assertThat(transaction.getAmount()).isEqualTo(8000));
        assertThat(mvc.get().uri("/transactions/ai/{id}/audit", response.getResponse().getHeader("X-Command-Id")).exchange())
                .bodyJson().extractingPath("$[*].step").asArray()
                .containsExactly("TRANSCRIPTION", "TOOL_EXECUTED", "ANSWER");
    }

    @Test
    void should_sendTheRecordingInPortuguese_when_transcribing() {
        gemini.hears("Oi").answers("Oi!");

        send();

        var parts = gemini.geminiRequest("gemini-3.5-transcribe").at("/contents/0/parts");
        assertThat(parts.at("/0/inlineData/mimeType").asString()).isEqualTo("audio/m4a");
        assertThat(Base64.getDecoder().decode(parts.at("/0/inlineData/data").asString())).isEqualTo(AUDIO);
        assertThat(parts.at("/1/text").asString()).contains("pt-BR");
    }

    /** Sem a assinatura e o id de volta, os modelos Gemini 3 recusam o pedido ou respondem vazio. */
    @Test
    void should_returnSignatureAndCallId_when_sendingTheToolResult() {
        gemini.hears("Gastei 80 reais no mercado")
                .callsTool("persist-transaction", """
                        {"input":{"description":"Mercado","amount":8000,"category":"GROCERIES"}}""", "assinatura")
                .answers("Pronto.");

        send();

        var request = gemini.chatRequests().get(1);
        assertThat(request.get("model").asString()).isEqualTo("gemini-3.5-flash-lite");
        assertThat(request.get("reasoning_effort").asString()).isEqualTo("low");
        var messages = request.get("messages");
        var toolCall = messages.get(messages.size() - 2).at("/tool_calls/0");
        assertThat(toolCall.at("/extra_content/google/thought_signature").asString()).isEqualTo("assinatura");
        assertThat(messages.get(messages.size() - 1).get("tool_call_id").asString())
                .isEqualTo(toolCall.get("id").asString());
    }

    @Test
    void should_answerInText_when_voiceIsUnavailable() {
        gemini.hears("Oi").answers("Oi!").failsToSpeak();

        assertThat(send()).hasStatusOk().hasContentTypeCompatibleWith("text/plain").bodyText().isEqualTo("Oi!");
    }

    private MvcTestResult send() {
        return mvc.post().uri("/transactions/ai").multipart()
                .file(new MockMultipartFile("file", "gasto.m4a", "audio/mp4", AUDIO))
                .exchange();
    }
}
