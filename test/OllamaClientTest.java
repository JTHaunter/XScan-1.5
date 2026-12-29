import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

public final class OllamaClientTest {
    public static void main(String[] args) throws Exception {
        Path image = Files.createTempFile("xscan-test-", ".jpg");
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<IOException> handlerError = new AtomicReference<>();
        server.createContext("/api/generate", exchange -> {
            try {
                requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] response = "{\"response\":\"Visible scuffs.\\nHidden damage cannot be checked.\"}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            } catch (IOException exception) {
                handlerError.set(exception);
                throw exception;
            } finally {
                exchange.close();
            }
        });

        try {
            Files.write(image, new byte[] { 1, 2, 3 });
            server.start();
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            String result = new OllamaClient().assessLocalImages(
                    java.util.Collections.singletonList(image),
                    baseUrl,
                    "qwen2.5vl:3b");

            expect("Visible scuffs.\\nHidden damage cannot be checked.", result.replace("\n", "\\n"));
            if (handlerError.get() != null) {
                throw new AssertionError("Mock Ollama server failed.", handlerError.get());
            }
            String body = requestBody.get();
            if (body == null
                    || !body.contains("\"model\":\"qwen2.5vl:3b\"")
                    || !body.contains("\"images\":[\"" + Base64.getEncoder().encodeToString(new byte[] { 1, 2, 3 }) + "\"]")
                    || !body.contains("\"stream\":false")) {
                throw new AssertionError("Expected the local photo and model name in the Ollama request.");
            }
        } finally {
            server.stop(0);
            Files.deleteIfExists(image);
        }
    }

    private static void expect(String expected, String actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected \"" + expected + "\" but got \"" + actual + "\".");
        }
    }
}
