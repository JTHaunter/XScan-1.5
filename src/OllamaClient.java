import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class OllamaClient {
    static final int MAX_IMAGES = 5;
    private static final int MAX_IMAGE_BYTES = 3_000_000;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    String assessCondition(Listing listing, String baseUrl, String model)
            throws IOException, InterruptedException {
        if (listing.imageUrls.isEmpty()) {
            throw new IOException("No eBay product images could be found on this page.");
        }
        List<String> images = new ArrayList<>();
        for (URI imageUrl : listing.imageUrls) {
            HttpRequest imageRequest = HttpRequest.newBuilder(imageUrl)
                    .timeout(Duration.ofSeconds(20))
                    .header("User-Agent", "Mozilla/5.0 XScan/1.0")
                    .GET()
                    .build();
            HttpResponse<byte[]> imageResponse = httpClient.send(
                    imageRequest,
                    HttpResponse.BodyHandlers.ofByteArray());
            if (imageResponse.statusCode() < 200 || imageResponse.statusCode() >= 300) {
                continue;
            }
            String contentType = imageResponse.headers().firstValue("Content-Type").orElse("");
            byte[] bytes = imageResponse.body();
            if (!contentType.toLowerCase().startsWith("image/")
                    || bytes.length == 0
                    || bytes.length > MAX_IMAGE_BYTES) {
                continue;
            }
            images.add(Base64.getEncoder().encodeToString(bytes));
        }
        if (images.isEmpty()) {
            throw new IOException("The listing images could not be downloaded as supported image files.");
        }

        return generateAssessment(
                images,
                baseUrl,
                model,
                listing.valueOrUnknown(listing.title),
                listing.valueOrUnknown(listing.condition),
                "eBay listing photos");
    }

    String assessLocalImages(List<Path> imagePaths, String baseUrl, String model)
            throws IOException, InterruptedException {
        if (imagePaths.isEmpty()) {
            throw new IOException("Choose at least one image to analyze.");
        }
        if (imagePaths.size() > MAX_IMAGES) {
            throw new IOException("Choose no more than " + MAX_IMAGES + " images at a time.");
        }

        List<String> images = new ArrayList<>();
        for (Path imagePath : imagePaths) {
            String fileName = imagePath.getFileName().toString().toLowerCase();
            if (!(fileName.endsWith(".jpg")
                    || fileName.endsWith(".jpeg")
                    || fileName.endsWith(".png")
                    || fileName.endsWith(".webp"))) {
                throw new IOException("Unsupported image type: " + imagePath.getFileName()
                        + ". Choose a JPG, PNG, or WEBP image.");
            }
            long size = Files.size(imagePath);
            if (size == 0) {
                throw new IOException("Image file is empty: " + imagePath.getFileName());
            }
            if (size > MAX_IMAGE_BYTES) {
                throw new IOException("Image is larger than 3 MB: " + imagePath.getFileName());
            }
            byte[] bytes = Files.readAllBytes(imagePath);
            if (bytes.length > MAX_IMAGE_BYTES) {
                throw new IOException("Image is larger than 3 MB: " + imagePath.getFileName());
            }
            images.add(Base64.getEncoder().encodeToString(bytes));
        }
        return generateAssessment(images, baseUrl, model, "User-selected product photos",
                "Not provided", "local photos");
    }

    private String generateAssessment(
            List<String> images,
            String baseUrl,
            String model,
            String title,
            String condition,
            String photoSource) throws IOException, InterruptedException {
        URI endpoint = endpoint(baseUrl);
        String prompt = "Inspect the provided " + photoSource + " and estimate the item's visible physical "
                + "condition. Item description: " + title
                + ". Seller-listed condition: " + condition
                + ". Report (1) likely visible condition, (2) specific visible wear or defects, "
                + "(3) what cannot be verified from these photos. Do not claim certainty or infer "
                + "functionality, authenticity, or hidden damage.";
        StringBuilder requestBody = new StringBuilder("{\"model\":\"")
                .append(jsonEscape(model))
                .append("\",\"prompt\":\"")
                .append(jsonEscape(prompt))
                .append("\",\"images\":[");
        for (int index = 0; index < images.size(); index++) {
            if (index > 0) {
                requestBody.append(",");
            }
            requestBody.append("\"").append(images.get(index)).append("\"");
        }
        requestBody.append("],\"stream\":false}");

        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofMinutes(3))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody.toString()))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("Ollama returned HTTP " + response.statusCode() + ": "
                    + trim(response.body(), 500));
        }
        String generated = jsonStringField(response.body(), "response");
        if (generated == null || generated.trim().isEmpty()) {
            throw new IOException("Ollama returned an empty response.");
        }
        return generated;
    }

    private static URI endpoint(String baseUrl) throws IOException {
        try {
            URI base = URI.create(baseUrl.trim());
            if (!("http".equalsIgnoreCase(base.getScheme()) || "https".equalsIgnoreCase(base.getScheme()))
                    || base.getHost() == null) {
                throw new IllegalArgumentException("Expected an HTTP(S) Ollama address.");
            }
            String value = base.toString();
            while (value.endsWith("/")) {
                value = value.substring(0, value.length() - 1);
            }
            return URI.create(value + "/api/generate");
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid Ollama address: " + exception.getMessage(), exception);
        }
    }

    private static String jsonStringField(String json, String field) {
        Matcher fieldMatcher = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"")
                .matcher(json);
        if (!fieldMatcher.find()) {
            return null;
        }
        StringBuilder value = new StringBuilder();
        int index = fieldMatcher.end();
        while (index < json.length()) {
            char character = json.charAt(index++);
            if (character == '"') {
                return value.toString();
            }
            if (character != '\\') {
                value.append(character);
                continue;
            }
            if (index >= json.length()) {
                return null;
            }
            char escaped = json.charAt(index++);
            switch (escaped) {
                case '"':
                case '\\':
                case '/':
                    value.append(escaped);
                    break;
                case 'b':
                    value.append('\b');
                    break;
                case 'f':
                    value.append('\f');
                    break;
                case 'n':
                    value.append('\n');
                    break;
                case 'r':
                    value.append('\r');
                    break;
                case 't':
                    value.append('\t');
                    break;
                case 'u':
                    if (index + 4 > json.length()) {
                        return null;
                    }
                    try {
                        value.append((char) Integer.parseInt(json.substring(index, index + 4), 16));
                    } catch (NumberFormatException exception) {
                        return null;
                    }
                    index += 4;
                    break;
                default:
                    return null;
            }
        }
        return null;
    }

    private static String jsonEscape(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\b", "\\b")
                .replace("\f", "\\f")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static String trim(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength) + "...";
    }
}
