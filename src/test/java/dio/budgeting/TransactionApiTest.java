package dio.budgeting;

import dio.budgeting.infrastructure.persistence.repository.TransactionEntityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** A API REST, sem IA. As regras são as mesmas do comando de voz, porque ficam no domínio. */
@SpringBootTest
@ActiveProfiles("test")
class TransactionApiTest {
    @Autowired
    TransactionEntityRepository transactions;

    MockMvcTester mvc;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcTester.from(context);
        transactions.deleteAll();
    }

    @Test
    void should_receiveCentsAndReturnReais_when_transactionIsCreated() {
        var response = create("""
                {"description":"Farmácia","category":"PHARMA","amount":1990}""");

        assertThat(response).hasStatus(201).bodyJson().extractingPath("$.amount").isEqualTo(19.9);
        assertThat(mvc.get().uri("/transactions/PHARMA").exchange())
                .hasStatusOk().bodyJson().extractingPath("$[*].description").asArray().containsExactly("Farmácia");
    }

    @Test
    void should_explainTheProblem_when_transactionIsInvalid() {
        var response = create("""
                {"description":" ","category":"PHARMA","amount":1990}""");

        assertThat(response).hasStatus(400).bodyJson().extractingPath("$.detail")
                .isEqualTo("A descrição do gasto é obrigatória.");
        assertThat(transactions.findAll()).isEmpty();
    }

    @Test
    void should_returnNotFound_when_commandDoesNotExist() {
        assertThat(mvc.get().uri("/transactions/ai/{commandId}/audit", UUID.randomUUID()).exchange()).hasStatus(404);
    }

    private MvcTestResult create(String body) {
        return mvc.post().uri("/transactions").contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }
}
