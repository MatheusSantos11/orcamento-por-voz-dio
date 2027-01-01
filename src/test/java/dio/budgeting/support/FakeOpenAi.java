package dio.budgeting.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Um servidor local que responde no formato da API da OpenAI. Com ele, os testes passam pelo Spring AI de verdade, mas
 * sem chave, sem custo e sem internet.
 */
public class FakeOpenAi {
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpServer server;

    private volatile String transcription = "";
    private volatile boolean speechAvailable = true;
    private volatile boolean repeating = false;
    private final Queue<Reply> chatReplies = new ConcurrentLinkedQueue<>();
    private final List<JsonNode> chatRequests = new CopyOnWriteArrayList<>();

    public FakeOpenAi() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/v1/audio/transcriptions", this::transcribe);
        server.createContext("/v1/chat/completions", this::chat);
        server.createContext("/v1/audio/speech", this::speak);
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort() + "/v1";
    }

    public void reset() {
        transcription = "";
        speechAvailable = true;
        repeating = false;
        chatReplies.clear();
        chatRequests.clear();
    }

    /** O texto que a transcrição vai devolver, qualquer que seja o áudio. */
    public FakeOpenAi hears(String text) {
        transcription = text;
        return this;
    }

    /** Próxima resposta do modelo: pedir que a aplicação execute uma ferramenta. */
    public FakeOpenAi callsTool(String name, String arguments) {
        return replies(Map.of(
                "role", "assistant",
                "tool_calls", List.of(Map.of(
                        "id", "call_1",
                        "type", "function",
                        "function", Map.of("name", name, "arguments", arguments)))), "tool_calls");
    }

    /** Próxima resposta do modelo: um texto para a pessoa. */
    public FakeOpenAi answers(String text) {
        return replies(Map.of("role", "assistant", "content", text), "stop");
    }

    /** Próxima resposta do modelo: um erro HTTP. */
    public FakeOpenAi failsWith(int status, String message) {
        chatReplies.add(new Reply(status, json.writeValueAsString(Map.of("error", Map.of("message", message)))));
        return this;
    }

    /** A geração de voz passa a dar erro, como quando a OpenAI desliga o modelo. */
    public FakeOpenAi failsToSpeak() {
        speechAvailable = false;
        return this;
    }

    /** As respostas do modelo recomeçam do início quando acabam. */
    public FakeOpenAi repeating() {
        repeating = true;
        return this;
    }

    /** O que a aplicação mandou para o modelo, na ordem. */
    public List<JsonNode> chatRequests() {
        return chatRequests;
    }

    private FakeOpenAi replies(Map<String, ?> message, String finishReason) {
        chatReplies.add(new Reply(200, json.writeValueAsString(Map.of(
                "id", "chatcmpl-1",
                "object", "chat.completion",
                "created", 1,
                "model", "gpt-6-luna",
                "choices", List.of(Map.of("index", 0, "message", message, "finish_reason", finishReason)),
                "usage", Map.of("prompt_tokens", 1, "completion_tokens", 1, "total_tokens", 2)))));
        return this;
    }

    private void transcribe(HttpExchange exchange) throws IOException {
        exchange.getRequestBody().readAllBytes();
        respond(exchange, 200, "text/plain; charset=utf-8", transcription);
    }

    private void chat(HttpExchange exchange) throws IOException {
        chatRequests.add(json.readTree(exchange.getRequestBody().readAllBytes()));
        var reply = chatReplies.poll();
        if (reply == null) {
            reply = new Reply(400, "{\"error\":{\"message\":\"O teste não preparou esta resposta.\"}}");
        } else if (repeating) {
            chatReplies.add(reply);
        }
        respond(exchange, reply.status(), "application/json", reply.body());
    }

    /** A "voz" é o próprio texto, para o teste conferir o que seria falado. */
    private void speak(HttpExchange exchange) throws IOException {
        var request = json.readTree(exchange.getRequestBody().readAllBytes());
        if (speechAvailable) {
            respond(exchange, 200, "audio/mpeg", "voz: " + request.get("input").asString());
        } else {
            respond(exchange, 404, "application/json", "{\"error\":{\"message\":\"The model does not exist\"}}");
        }
    }

    private static void respond(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        var bytes = body.getBytes(UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }

    private record Reply(int status, String body) {
    }
}
