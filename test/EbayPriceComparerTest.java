import java.util.List;

public final class EbayPriceComparerTest {
    public static void main(String[] args) {
        String html = "<ul>"
                + item("Camera model", "US $90.00")
                + item("Camera model", "US $100.00")
                + item("Camera model", "US $110.00")
                + item("Camera model", "US $90.00 to US $120.00")
                + "<li class=\"s-item\"><span class=\"s-item__price\">$8</span></li>"
                + "</ul>";
        List<String> prices = EbayPriceComparer.parseSearchResults(html);
        expect(4, prices.size());
        expect("Likely below typical asking price", PriceValueAssessment.evaluate(
                "USD 70.00", prices, "", null).split(":")[0]);
        expect("Around the typical asking price", PriceValueAssessment.evaluate(
                "USD 105.00", prices, "", null).split(":")[0]);
        expect("Likely above typical asking price", PriceValueAssessment.evaluate(
                "USD 120.00", prices, "", null).split(":")[0]);

        String fallback = PriceValueAssessment.evaluate(
                "USD 120.00",
                java.util.Collections.singletonList("USD 99.00"),
                "100",
                null);
        if (!fallback.contains("your manual market reference")
                || !fallback.contains("Likely above typical asking price")) {
            throw new AssertionError("Expected a manual-reference verdict when too few comparables exist.");
        }

        String europeanPrices = PriceValueAssessment.evaluate(
                "EUR 1.234,50",
                java.util.Arrays.asList("EUR 1.200,00", "EUR 1.234,50", "EUR 1.300,00"),
                "",
                null);
        expect("Around the typical asking price", europeanPrices.split(":")[0]);
    }

    private static String item(String title, String price) {
        return "<li class=\"s-item\"><h3 class=\"s-item__title\">" + title
                + "</h3><span class=\"s-item__price\">" + price + "</span></li>";
    }

    private static void expect(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected \"" + expected + "\" but got \"" + actual + "\".");
        }
    }
}
