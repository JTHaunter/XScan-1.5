import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class EbayPriceComparer {
    private static final int MAX_PAGE_CHARS = 5_000_000;
    private static final Pattern RESULT_ITEM = Pattern.compile(
            "<li\\b(?=[^>]*class\\s*=\\s*['\"][^'\"]*\\bs-item\\b)[^>]*>(.*?)</li>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TITLE = Pattern.compile(
            "<(?:h3|span)\\b(?=[^>]*class\\s*=\\s*['\"][^'\"]*\\bs-item__title\\b)[^>]*>(.*?)</(?:h3|span)>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern PRICE = Pattern.compile(
            "<span\\b(?=[^>]*class\\s*=\\s*['\"][^'\"]*\\bs-item__price\\b)[^>]*>(.*?)</span>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    List<String> findComparablePrices(Listing listing) throws IOException, InterruptedException {
        if (!EbayListingProvider.isEbayUrl(listing.url)) {
            throw new IOException("Could not determine the eBay marketplace for this listing.");
        }
        String host = listing.url.getHost();
        String query = URLEncoder.encode(listing.title, StandardCharsets.UTF_8);
        URI searchUrl = URI.create("https://" + host + "/sch/i.html?_nkw=" + query);
        HttpRequest request = HttpRequest.newBuilder(searchUrl)
                .timeout(Duration.ofSeconds(25))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) XScan/1.0")
                .header("Accept", "text/html,application/xhtml+xml")
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("eBay search returned HTTP " + response.statusCode() + ".");
        }
        if (response.body().length() > MAX_PAGE_CHARS) {
            throw new IOException("The eBay search page is too large to process.");
        }
        return parseSearchResults(response.body());
    }

    static List<String> parseSearchResults(String html) {
        List<String> prices = new ArrayList<>();
        Matcher itemMatcher = RESULT_ITEM.matcher(html);
        while (itemMatcher.find()) {
            String item = itemMatcher.group(1);
            Matcher titleMatcher = TITLE.matcher(item);
            if (!titleMatcher.find()) {
                continue;
            }
            String title = cleanText(titleMatcher.group(1));
            if (title.isEmpty() || title.equalsIgnoreCase("Shop on eBay")) {
                continue;
            }
            Matcher priceMatcher = PRICE.matcher(item);
            if (!priceMatcher.find()) {
                continue;
            }
            String price = cleanText(priceMatcher.group(1));
            if (!price.isEmpty()) {
                prices.add(price);
            }
        }
        return prices;
    }

    private static String cleanText(String value) {
        return Listing.htmlUnescape(value.replaceAll("<[^>]+>", " "))
                .replaceAll("\\s+", " ")
                .trim();
    }
}
