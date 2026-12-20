package uk.appsthatmatter.atm.agents.attachments;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;

/**
 * Fetches attachments from the portal's signed URLs, and from nowhere else: a URL on any other
 * origin is refused before any request is made, and redirects aren't followed. So a URL in a
 * request can't be used to reach the web or the agent's own network.
 */
public final class PortalAttachments implements AttachmentSource {

    /** The portal's own upload limit is 4 MB. */
    static final int MAX_BYTES = 4 * 1024 * 1024;
    static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final URI origin;
    private final HttpClient http;

    /** @param origin the portal's origin, such as https://support.example.com */
    public PortalAttachments(String origin) {
        this.origin = origin(origin);
        if (!this.origin.getScheme().equals("https") && !isLocal(this.origin)) {
            throw new IllegalStateException("PORTAL_ORIGIN must use https, except on localhost: " + origin);
        }
        this.http = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(TIMEOUT)
                .build();
    }

    @Override
    public Fetched fetch(AssistRequest.Attachment attachment) throws AttachmentException {
        URI url = allowed(attachment.url());
        HttpRequest request = HttpRequest.newBuilder(url).timeout(TIMEOUT).GET().build();
        try {
            HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                if (response.statusCode() != 200) {
                    throw new AttachmentException("The portal answered " + response.statusCode()
                            + "; the link may have expired.");
                }
                byte[] bytes = body.readNBytes(MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) {
                    throw new AttachmentException("The file is larger than 4 MB.");
                }
                String type = response.headers().firstValue("Content-Type").orElse(attachment.contentType());
                return new Fetched(bytes, type.split(";")[0].strip().toLowerCase(Locale.ROOT));
            }
        } catch (IOException e) {
            throw new AttachmentException("The file couldn't be downloaded.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AttachmentException("The download was interrupted.");
        }
    }

    /** The URL, if it's on the portal's origin; refused otherwise. */
    URI allowed(String url) throws AttachmentException {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new AttachmentException("The attachment's link isn't valid.");
        }
        if (uri.getUserInfo() != null || !origin.equals(origin(uri))) {
            throw new AttachmentException("Attachments are read only from the support portal.");
        }
        return uri;
    }

    private static URI origin(String url) {
        try {
            return origin(new URI(url.strip()));
        } catch (URISyntaxException | IllegalArgumentException e) {
            throw new IllegalStateException("PORTAL_ORIGIN isn't a URL: " + url);
        }
    }

    private static URI origin(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        int port = uri.getPort() != -1 ? uri.getPort() : scheme.equals("https") ? 443 : 80;
        return URI.create(scheme + "://" + host + ":" + port);
    }

    private static boolean isLocal(URI origin) {
        return origin.getScheme().equals("http")
                && (origin.getHost().equals("localhost") || origin.getHost().equals("127.0.0.1"));
    }
}
