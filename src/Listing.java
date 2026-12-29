import java.net.URI;
import java.util.List;

final class Listing {
    final URI url;
    final String title;
    final String price;
    final String seller;
    final String sellerRating;
    final String condition;
    final String productRating;
    final List<URI> imageUrls;
    final String html;

    Listing(
            URI url,
            String title,
            String price,
            String seller,
            String sellerRating,
            String condition,
            String productRating,
            List<URI> imageUrls,
            String html) {
        this.url = url;
        this.title = title;
        this.price = price;
        this.seller = seller;
        this.sellerRating = sellerRating;
        this.condition = condition;
        this.productRating = productRating;
        this.imageUrls = imageUrls;
        this.html = html;
    }

    String valueOrUnknown(String value) {
        return value == null || value.trim().isEmpty() ? "Not found in listing" : value;
    }

    static String htmlEscape(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    static String htmlUnescape(String value) {
        return value.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
                .replace("&#x27;", "'");
    }
}
