# XScan

XScan is a small Java desktop prototype for inspecting an eBay listing. Paste a listing URL to fetch its page, extract available listing information and eBay-hosted product images, compare its price with current public eBay search results (or a manual reference), and ask a local Ollama vision model to estimate visible condition.

## Requirements

- Java 17 or newer
- [Ollama](https://ollama.com/) running on this computer
- An Ollama vision model, for example `qwen2.5vl:3b`

Install the example model once:

```text
ollama pull qwen2.5vl:3b
```

## Run

From the project folder in PowerShell:

```powershell
New-Item -ItemType Directory -Force bin | Out-Null
javac -encoding UTF-8 -d bin src\*.java
java -cp bin App
```

The app defaults to `http://localhost:11434` and the `qwen2.5vl:3b` model. Change either in the app if your local setup differs.
To test Ollama without eBay access, click **Analyze local photos**, select up to five JPG, PNG, or WEBP product photos (up to 3 MB each), and wait for the visual estimate. This analyzes photos only; it does not extract listing fields.

Run the focused extraction smoke test with:

```powershell
javac -encoding UTF-8 -cp bin -d bin test\*.java
java -cp bin EbayListingProviderTest
java -cp bin OllamaClientTest
java -cp bin EbayPriceComparerTest
```

## What it reads

The current listing provider fetches the public eBay page and extracts fields exposed in its HTML, such as title, price, seller, seller feedback, listed condition, product rating, and product images. eBay may deny direct app requests with HTTP 403; if that happens, listing extraction cannot proceed until an eBay API or browser-backed integration is added. Some fields may also be unavailable when eBay does not include them in the page response. The page preview uses Java's built-in HTML renderer; pages that rely on JavaScript may not look or behave exactly as they do in a full browser.

For a price check, XScan searches eBay's public active listings using the listing title and compares the asking price with the median when at least three prices can be read. If eBay blocks search or there are too few results, enter a manual market value in **Manual market value (fallback)**. Comparisons are approximate: active asking prices are not completed-sale prices, search matches may not be identical items, and shipping, taxes, seller differences, and condition differences are not normalized. The below/around/above labels use a 15% comparison band.

**Disclaimer:** XScan's price and condition results are informational estimates only. They are not an appraisal, financial advice, or a guarantee, and may be inaccurate or incomplete. Independently verify the item, condition, price, shipping, taxes, and seller before buying. You are responsible for purchase decisions. This notice does not guarantee legal protection; consult a qualified lawyer about legal requirements for your use of the app.

The condition result is an AI estimate based only on the selected or downloaded listing images. It cannot verify functionality, authenticity, or hidden damage. Consider that estimate alongside the price comparison.

No eBay API credentials are required. eBay can block public page requests, so the manual market-value field is available as a fallback.
