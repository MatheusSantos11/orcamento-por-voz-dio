package dio.budgeting.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Um servidor local que responde no formato das APIs da OpenAI e do Gemini. Com ele, os testes passam pelo Spring AI de
 * verdade, mas sem custo e sem internet.
 */
public class FakeAi {
    public static final String KEY = "chave-de-teste";

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpServer server;

    private volatile String transcription = "";
    private volatile boolean speechAvailable = true;
    private volatile boolean repeating = false;
    private final Queue<Reply> chatReplies = new ConcurrentLinkedQueue<>();
    private final List<JsonNode> chatRequests = new CopyOnWriteArrayList<>();
    private final Map<String, JsonNode> geminiRequests = new ConcurrentHashMap<>();

    public FakeAi() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/v1/audio/transcriptions", requiringOpenAiKey(this::transcribe));
        server.createContext("/v1/chat/completions", requiringOpenAiKey(this::chat));
        server.createContext("/v1/audio/speech", requiringOpenAiKey(this::speak));
        server.createContext("/v1beta/openai/chat/completions", requiringOpenAiKey(this::chat));
        server.createContext("/v1beta/models/", requiringKey("x-goog-api-key", KEY, this::generateContent));
        server.start();
    }

    /** O endereço da API da OpenAI. */
    public String openAiUrl() {
        return url() + "/v1";
    }

    /** O endereço em que o Gemini aceita o formato da OpenAI. */
    public String geminiOpenAiUrl() {
        return url() + "/v1beta/openai/";
    }

    /** O endereço da API própria do Gemini. */
    public String geminiUrl() {
        return url();
    }

    private String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void reset() {
        transcription = "";
        speechAvailable = true;
        repeating = false;
        chatReplies.clear();
        chatRequests.clear();
        geminiRequests.clear();
    }

    /** O texto que a transcrição vai devolver, qualquer que seja o áudio. */
    public FakeAi hears(String text) {
        transcription = text;
        return this;
    }

    /** Próxima resposta do modelo: pedir que a aplicação execute uma ferramenta. */
    public FakeAi callsTool(String name, String arguments) {
        return callsTool(Map.of(
                "id", "call_1",
                "type", "function",
                "function", Map.of("name", name, "arguments", arguments)));
    }

    /** Como {@link #callsTool(String, String)}, com a assinatura que o Gemini exige de volta no pedido seguinte. */
    public FakeAi callsTool(String name, String arguments, String thoughtSignature) {
        return callsTool(Map.of(
                "id", "call_1",
                "type", "function",
                "function", Map.of("name", name, "arguments", arguments),
                "extra_content", Map.of("google", Map.of("thought_signature", thoughtSignature))));
    }

    private FakeAi callsTool(Map<String, ?> toolCall) {
        return replies(Map.of("role", "assistant", "tool_calls", List.of(toolCall)), "tool_calls");
    }

    /** Próxima resposta do modelo: um texto para a pessoa. */
    public FakeAi answers(String text) {
        return replies(Map.of("role", "assistant", "content", text), "stop");
    }

    /** Próxima resposta do modelo: um erro HTTP. */
    public FakeAi failsWith(int status, String message) {
        chatReplies.add(new Reply(status, json.writeValueAsString(Map.of("error", Map.of("message", message)))));
        return this;
    }

    /** A geração de voz passa a dar erro, como quando o modelo é desligado. */
    public FakeAi failsToSpeak() {
        speechAvailable = false;
        return this;
    }

    /** As respostas do modelo recomeçam do início quando acabam. */
    public FakeAi repeating() {
        repeating = true;
        return this;
    }

    /** O que a aplicação mandou para o modelo, na ordem. */
    public List<JsonNode> chatRequests() {
        return chatRequests;
    }

    /** O que a aplicação mandou para a API própria do Gemini, por modelo. */
    public JsonNode geminiRequest(String model) {
        return geminiRequests.get(model);
    }

    private FakeAi replies(Map<String, ?> message, String finishReason) {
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

    /** No Gemini, a transcrição e a voz usam a mesma operação. O modelo vem no endereço. */
    private void generateContent(HttpExchange exchange) throws IOException {
        var model = exchange.getRequestURI().getPath().replaceFirst("/v1beta/models/(.+):generateContent", "$1");
        var request = json.readTree(exchange.getRequestBody().readAllBytes());
        geminiRequests.put(model, request);

        var wantsVoice = request.at("/generationConfig/responseModalities/0").asString("").equals("AUDIO");
        if (wantsVoice && !speechAvailable) {
            respond(exchange, 404, "application/json", "{\"error\":{\"message\":\"model is not found\"}}");
            return;
        }
        var spokenText = "voz: " + request.at("/contents/0/parts/0/text").asString("");
        Map<String, ?> part = wantsVoice
                ? Map.of("inlineData", Map.of("mimeType", "audio/L16;codec=pcm;rate=24000",
                        "data", Base64.getEncoder().encodeToString(spokenText.getBytes(UTF_8))))
                : Map.of("text", transcription);
        respond(exchange, 200, "application/json", json.writeValueAsString(Map.of("candidates", List.of(
                Map.of("content", Map.of("role", "model", "parts", List.of(part)), "finishReason", "STOP")))));
    }

    private static HttpHandler requiringOpenAiKey(HttpHandler handler) {
        return requiringKey("Authorization", "Bearer " + KEY, handler);
    }

    /** Recusa um pedido sem a chave certa, como as APIs de verdade. */
    private static HttpHandler requiringKey(String header, String value, HttpHandler handler) {
        return exchange -> {
            if (value.equals(exchange.getRequestHeaders().getFirst(header))) {
                handler.handle(exchange);
            } else {
                exchange.getRequestBody().readAllBytes();
                respond(exchange, 401, "application/json", "{\"error\":{\"message\":\"API key not valid\"}}");
            }
        };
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
