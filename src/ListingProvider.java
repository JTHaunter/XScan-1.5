import java.io.IOException;
import java.net.URI;

interface ListingProvider {
    Listing fetch(URI url) throws IOException, InterruptedException;
}
