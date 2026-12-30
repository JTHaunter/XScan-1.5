import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PriceValueAssessment {
    private static final Pattern AMOUNT = Pattern.compile("\\d[\\d.,]*");
    private static final Pattern CURRENCY_CODE = Pattern.compile("\\b(USD|CAD|AUD|NZD|GBP|EUR|JPY|CHF)\\b");
    private static final int MIN_COMPARABLES = 3;

    private PriceValueAssessment() {
    }

    static boolean isValidReference(String value) {
        Money money = parseMoney(value, null);
        return money != null && money.amount.signum() > 0;
    }

    static String evaluate(
            String listingPrice,
            List<String> comparablePrices,
            String manualReference,
            Exception searchError) {
        Money asking = parseMoney(listingPrice, null);
        if (asking == null || asking.amount.signum() <= 0) {
            return "Cannot assess value: the listing price was not available in a recognizable format.";
        }

        List<Money> comparable = new ArrayList<>();
        if (comparablePrices != null) {
            for (String value : comparablePrices) {
                Money parsed = parseMoney(value, asking.currency);
                if (parsed != null
                        && parsed.amount.signum() > 0
                        && sameCurrency(asking.currency, parsed.currency)) {
                    comparable.add(parsed);
                }
            }
        }
        if (comparable.size() >= MIN_COMPARABLES) {
            List<BigDecimal> values = new ArrayList<>();
            for (Money money : comparable) {
                values.add(money.amount);
            }
            Collections.sort(values);
            int middle = values.size() / 2;
            BigDecimal median = values.size() % 2 == 0
                    ? values.get(middle - 1).add(values.get(middle))
                            .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP)
                    : values.get(middle);
            return compare(asking, median, comparable.size(), "median active eBay asking price");
        }

        Money manual = parseMoney(manualReference, asking.currency);
        if (manual != null
                && manual.amount.signum() > 0
                && sameCurrency(asking.currency, manual.currency)) {
            String detail = searchError == null
                    ? "Fewer than " + MIN_COMPARABLES + " usable active eBay listings were found."
                    : "Public eBay search was unavailable: " + searchError.getMessage();
            return detail + "\n" + compare(asking, manual.amount, 1, "your manual market reference");
        }

        if (searchError != null) {
            return "Could not assess value because public eBay search failed: "
                    + searchError.getMessage()
                    + "\nEnter a manual market reference to compare against.";
        }
        return "Could not assess value: only " + comparable.size()
                + " usable active eBay price(s) were found; at least " + MIN_COMPARABLES
                + " are needed. Enter a manual market reference to compare against.";
    }

    private static String compare(Money asking, BigDecimal reference, int count, String source) {
        BigDecimal differencePercent = asking.amount.subtract(reference)
                .multiply(BigDecimal.valueOf(100))
                .divide(reference, 1, RoundingMode.HALF_UP);
        String verdict;
        if (differencePercent.compareTo(BigDecimal.valueOf(-15)) <= 0) {
            verdict = "Likely below typical asking price";
        } else if (differencePercent.compareTo(BigDecimal.valueOf(15)) >= 0) {
            verdict = "Likely above typical asking price";
        } else {
            verdict = "Around the typical asking price";
        }
        String referenceLabel = formatMoney(reference, asking.currency);
        String difference = differencePercent.abs().stripTrailingZeros().toPlainString() + "%";
        String direction = differencePercent.signum() > 0 ? "above" : "below";
        String sample = count == 1
                ? ""
                : " from " + count + " active listings";
        return verdict + ": asking price is " + formatMoney(asking.amount, asking.currency)
                + ", " + difference + " " + direction + " " + referenceLabel
                + " (" + source + sample + ").";
    }

    private static boolean sameCurrency(String left, String right) {
        return left == null || right == null || left.equals(right);
    }

    private static Money parseMoney(String value, String defaultCurrency) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.matches(".*\\bTO\\b.*")
                || normalized.matches(".*\\s[-–—]\\s.*")) {
            return null;
        }
        Matcher amountMatcher = AMOUNT.matcher(normalized);
        if (!amountMatcher.find()) {
            return null;
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(normalizeAmount(amountMatcher.group()));
        } catch (NumberFormatException exception) {
            return null;
        }
        Matcher currencyMatcher = CURRENCY_CODE.matcher(normalized);
        String currency = currencyMatcher.find() ? currencyMatcher.group(1) : symbolCurrency(normalized);
        if (currency == null) {
            currency = defaultCurrency;
        }
        return new Money(currency, amount);
    }

    private static String normalizeAmount(String value) {
        int comma = value.lastIndexOf(',');
        int dot = value.lastIndexOf('.');
        if (comma >= 0 && dot >= 0) {
            if (comma > dot) {
                return value.replace(".", "").replace(',', '.');
            }
            return value.replace(",", "");
        }
        if (comma >= 0) {
            int decimalDigits = value.length() - comma - 1;
            return decimalDigits == 3
                    ? value.replace(",", "")
                    : value.replace(',', '.');
        }
        if (dot >= 0 && value.length() - dot - 1 == 3) {
            return value.replace(".", "");
        }
        return value;
    }

    private static String symbolCurrency(String value) {
        if (value.contains("£")) {
            return "GBP";
        }
        if (value.contains("€")) {
            return "EUR";
        }
        if (value.contains("¥")) {
            return "JPY";
        }
        if (value.contains("CHF")) {
            return "CHF";
        }
        return value.contains("$") ? "USD" : null;
    }

    private static String formatMoney(BigDecimal amount, String currency) {
        String formatted = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
        return currency == null ? formatted : currency + " " + formatted;
    }

    private static final class Money {
        private final String currency;
        private final BigDecimal amount;

        private Money(String currency, BigDecimal amount) {
            this.currency = currency;
            this.amount = amount;
        }
    }
}
