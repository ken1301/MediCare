import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public final class Healthcheck {
    private static final String DEFAULT_URL = "http://127.0.0.1:8080/api/v1/actuator/health/readiness";

    private Healthcheck() {
    }

    public static void main(String[] args) {
        String target = args.length == 0 ? DEFAULT_URL : args[0];
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(target))
                    .timeout(Duration.ofSeconds(4))
                    .GET()
                    .build();
            HttpResponse<Void> response = HttpClient.newHttpClient()
                    .send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() != 200) {
                System.err.println("Readiness probe returned HTTP " + response.statusCode());
                System.exit(1);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            System.exit(1);
        } catch (Exception exception) {
            System.exit(1);
        }
    }
}