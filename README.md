# XScan

XScan is a small Java desktop prototype for inspecting an eBay listing. Paste a listing URL to fetch its page, extract available listing information and eBay-hosted product images, and ask a local Ollama vision model to estimate visible condition.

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
```

## What it reads

The current listing provider fetches the public eBay page and extracts fields exposed in its HTML, such as title, price, seller, seller feedback, listed condition, product rating, and product images. eBay may deny direct app requests with HTTP 403; if that happens, listing extraction cannot proceed until an eBay API or browser-backed integration is added. Some fields may also be unavailable when eBay does not include them in the page response. The page preview uses Java's built-in HTML renderer; pages that rely on JavaScript may not look or behave exactly as they do in a full browser.

The condition result is an AI estimate based only on the selected or downloaded listing images. It cannot verify functionality, authenticity, or hidden damage, and should not be treated as a guarantee.

`ListingProvider` is the integration point for a future eBay API-backed provider. No eBay API credentials are required for this prototype.
