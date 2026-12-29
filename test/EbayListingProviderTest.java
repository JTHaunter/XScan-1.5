import java.net.URI;

public final class EbayListingProviderTest {
    public static void main(String[] args) {
        String html = "<html><head>"
                + "<meta property=\"og:title\" content=\"Camera &amp; lens\">"
                + "<meta property=\"product:price:amount\" content=\"124.99\">"
                + "<meta property=\"product:price:currency\" content=\"USD\">"
                + "<meta property=\"og:image\" content=\"https://i.ebayimg.com/images/item.jpg\">"
                + "<script type=\"application/ld+json\">"
                + "{\"@type\":\"Product\",\"aggregateRating\":{\"ratingValue\":\"4.7\","
                + "\"reviewCount\":\"12\"},\"offers\":{\"itemCondition\":"
                + "\"https://schema.org/UsedCondition\",\"seller\":{\"name\":\"Example Seller\"},"
                + "\"feedbackScore\":\"420\"}}"
                + "</script></head><body></body></html>";

        Listing listing = EbayListingProvider.parse(
                URI.create("https://www.ebay.com/itm/123"), html);

        expect("Camera & lens", listing.title);
        expect("USD 124.99", listing.price);
        expect("Example Seller", listing.seller);
        expect("420 feedback", listing.sellerRating);
        expect("UsedCondition", listing.condition);
        expect("4.7/5 (12 reviews)", listing.productRating);
        if (listing.imageUrls.size() != 1
                || !listing.imageUrls.get(0).toString().equals("https://i.ebayimg.com/images/item.jpg")) {
            throw new AssertionError("Expected the eBay product image to be extracted.");
        }
    }

    private static void expect(String expected, String actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected \"" + expected + "\" but got \"" + actual + "\".");
        }
    }
}
