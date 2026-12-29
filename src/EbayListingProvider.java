import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class EbayListingProvider implements ListingProvider {
    private static final int MAX_PAGE_CHARS = 8_000_000;
    private static final Pattern META_TAG = Pattern.compile("<meta\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern IMAGE_TAG = Pattern.compile("<img\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTRIBUTE = Pattern.compile(
            "([\\w:-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SCRIPT = Pattern.compile(
            "<script\\b[^>]*type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Override
    public Listing fetch(URI url) throws IOException, InterruptedException {
        if (!isEbayUrl(url)) {
            throw new IllegalArgumentException("Only eBay listing URLs are supported.");
        }
        HttpRequest request = HttpRequest.newBuilder(url)
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) XScan/1.0")
                .header("Accept", "text/html,application/xhtml+xml")
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("eBay returned HTTP " + response.statusCode() + ".");
        }
        String html = response.body();
        if (html.length() > MAX_PAGE_CHARS) {
            throw new IOException("The eBay page is too large to process.");
        }

        return parse(url, html);
    }

    static Listing parse(URI url, String html) {
        String structured = structuredData(html);
        String title = firstNonEmpty(
                meta(html, "og:title"),
                structuredValue(structured, "\"name\"\\s*:\\s*\"([^\"]{1,300})\""),
                cleanText(htmlValue(html, "<title[^>]*>(.*?)</title>")));
        String price = firstNonEmpty(
                meta(html, "product:price:amount"),
                meta(html, "og:price:amount"),
                attributeValue(html, "itemprop", "price", "content"),
                structuredValue(structured, "\"price\"\\s*:\\s*\"?([0-9]+(?:[.,][0-9]{1,2})?)"));
        String currency = firstNonEmpty(
                meta(html, "product:price:currency"),
                meta(html, "og:price:currency"),
                structuredValue(structured, "\"priceCurrency\"\\s*:\\s*\"([A-Z]{3})"));
        if (price != null && currency != null) {
            price = currency + " " + price;
        }
        String seller = firstNonEmpty(
                structuredValue(structured, "\"seller\"\\s*:\\s*\\{[^}]*\"name\"\\s*:\\s*\"([^\"]+)"),
                structuredValue(structured, "\"sellerUserName\"\\s*:\\s*\"([^\"]+)"),
                htmlCapture(html, "(?:Seller information|Seller:)[^<]{0,100}<[^>]*>([^<]{1,100})"));
        String sellerRating = firstNonEmpty(
                feedbackRating(html),
                structuredValue(structured, "\"feedbackScore\"\\s*:\\s*\"?([0-9,]+)"));
        if (sellerRating != null
                && !sellerRating.contains("%")
                && !sellerRating.toLowerCase(Locale.ROOT).contains("feedback")) {
            sellerRating += " feedback";
        }
        String condition = firstNonEmpty(
                attributeValue(html, "itemprop", "itemCondition", "content"),
                structuredValue(structured, "\"itemCondition\"\\s*:\\s*\"(?:https?://[^/]+/)?([A-Za-z]+)"),
                htmlCapture(html, "(?:Condition|condition)[^<]{0,80}<[^>]*>([^<]{2,80})"));
        String ratingValue = structuredValue(
                structured,
                "\"ratingValue\"\\s*:\\s*\"?([0-9]+(?:\\.[0-9]+)?)");
        String ratingCount = structuredValue(
                structured,
                "\"reviewCount\"\\s*:\\s*\"?([0-9,]+)");
        String productRating = ratingValue == null
                ? null
                : ratingValue + "/5" + (ratingCount == null ? "" : " (" + ratingCount + " reviews)");

        return new Listing(
                url,
                firstNonEmpty(cleanText(title), "Untitled eBay listing"),
                price,
                cleanText(seller),
                cleanText(sellerRating),
                cleanText(condition),
                cleanText(productRating),
                extractImages(html, url),
                html);
    }

    private static boolean isEbayUrl(URI url) {
        if (url == null || !"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null) {
            return false;
        }
        String host = url.getHost().toLowerCase(Locale.ROOT);
        return host.equals("ebay.com")
                || host.endsWith(".ebay.com")
                || host.matches("(?:[a-z0-9-]+\\.)*ebay\\.(?:co\\.uk|com\\.au|com\\.sg|com\\.my|com\\.hk|co\\.jp|co\\.kr|co\\.za|com\\.mx|com\\.br|com\\.tr|com\\.ar|com\\.cl|com\\.co|com\\.ve|com\\.pe|de|fr|ca|it|es|nl|be|at|ch|ie|pl|ph)");
    }

    private static List<URI> extractImages(String html, URI pageUrl) {
        Set<String> urls = new LinkedHashSet<>();
        String mainImage = meta(html, "og:image");
        addImageUrl(urls, mainImage, pageUrl);
        Matcher matcher = IMAGE_TAG.matcher(html);
        while (matcher.find() && urls.size() < 3) {
            String tag = matcher.group();
            String candidate = firstNonEmpty(
                    attribute(tag, "data-zoom-src"),
                    attribute(tag, "data-src"),
                    attribute(tag, "src"));
            addImageUrl(urls, candidate, pageUrl);
        }
        List<URI> images = new ArrayList<>();
        for (String value : urls) {
            images.add(URI.create(value));
        }
        return images;
    }

    private static void addImageUrl(Set<String> urls, String candidate, URI pageUrl) {
        if (candidate == null || candidate.startsWith("data:")) {
            return;
        }
        try {
            URI image = pageUrl.resolve(Listing.htmlUnescape(candidate).trim());
            String host = image.getHost();
            if (host != null
                    && "https".equalsIgnoreCase(image.getScheme())
                    && (host.equalsIgnoreCase("ebayimg.com") || host.toLowerCase(Locale.ROOT).endsWith(".ebayimg.com"))) {
                urls.add(image.toString());
            }
        } catch (IllegalArgumentException exception) {
            // Ignore malformed image URLs; other listing data remains usable.
        }
    }

    private static String meta(String html, String key) {
        Matcher matcher = META_TAG.matcher(html);
        while (matcher.find()) {
            String tag = matcher.group();
            String name = firstNonEmpty(attribute(tag, "property"), attribute(tag, "name"));
            if (name != null && name.equalsIgnoreCase(key)) {
                return attribute(tag, "content");
            }
        }
        return null;
    }

    private static String attributeValue(String html, String attributeName, String expected, String valueAttribute) {
        Matcher matcher = Pattern.compile("<[^>]*\\b" + Pattern.quote(attributeName)
                + "\\s*=\\s*[\"']" + Pattern.quote(expected) + "[\"'][^>]*>", Pattern.CASE_INSENSITIVE)
                .matcher(html);
        return matcher.find() ? attribute(matcher.group(), valueAttribute) : null;
    }

    private static String attribute(String tag, String name) {
        Matcher matcher = ATTRIBUTE.matcher(tag);
        while (matcher.find()) {
            if (matcher.group(1).equalsIgnoreCase(name)) {
                return firstNonEmpty(matcher.group(2), matcher.group(3), matcher.group(4));
            }
        }
        return null;
    }

    private static String structuredData(String html) {
        StringBuilder result = new StringBuilder();
        Matcher matcher = SCRIPT.matcher(html);
        while (matcher.find()) {
            result.append(matcher.group(1)).append('\n');
        }
        return result.toString();
    }

    private static String structuredValue(String source, String expression) {
        return regexCapture(source, expression);
    }

    private static String htmlCapture(String source, String expression) {
        return regexCapture(source, expression);
    }

    private static String feedbackRating(String html) {
        Matcher matcher = Pattern.compile(
                "([0-9][0-9,]*)\\s*\\(\\s*([0-9]{1,3}(?:\\.[0-9]+)?)\\s*%\\s*\\)")
                .matcher(cleanText(html));
        return matcher.find()
                ? matcher.group(1) + " feedback, " + matcher.group(2) + "% positive"
                : null;
    }

    private static String htmlValue(String source, String expression) {
        return regexCapture(source, expression);
    }

    private static String regexCapture(String source, String expression) {
        Matcher matcher = Pattern.compile(expression, Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(source);
        return matcher.find() ? Listing.htmlUnescape(matcher.group(1)) : null;
    }

    private static String cleanText(String value) {
        if (value == null) {
            return null;
        }
        return Listing.htmlUnescape(value.replaceAll("<[^>]+>", " "))
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return Listing.htmlUnescape(value.trim());
            }
        }
        return null;
    }
}
