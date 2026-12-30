package com.socialhub.media.storage;

import com.socialhub.media.config.StorageProperties;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * S3-compatible object storage client for MinIO using path-style requests and
 * AWS Signature Version 4 (presigned PUT/GET URLs and signed server-side
 * download/delete). Kept dependency-free so the service builds quickly.
 */
@Component
public class MinioObjectStorage implements ObjectStorage {

    private static final DateTimeFormatter AMZ_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);
    private static final String ALGORITHM = "AWS4-HMAC-SHA256";
    private static final String UNSIGNED_PAYLOAD = "UNSIGNED-PAYLOAD";

    private final StorageProperties properties;
    private final HttpClient httpClient;

    public MinioObjectStorage(StorageProperties properties) {
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    @Override
    public String presignPut(String objectKey, Duration ttl) {
        return presign("PUT", objectKey, ttl);
    }

    @Override
    public String presignGet(String objectKey, Duration ttl) {
        return presign("GET", objectKey, ttl);
    }

    @Override
    public byte[] download(String objectKey) {
        URI uri = objectUri(properties.endpoint(), objectKey);
        HttpRequest request = signedRequest("GET", uri, objectKey, new byte[0]);
        try {
            HttpResponse<byte[]> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 404) {
                return null;
            }
            if (response.statusCode() / 100 != 2) {
                throw new StorageException("Object storage GET failed with status " + response.statusCode());
            }
            return response.body();
        } catch (IOException ex) {
            throw new StorageException("Object storage GET failed", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new StorageException("Object storage GET interrupted", ex);
        }
    }

    @Override
    public void delete(String objectKey) {
        URI uri = objectUri(properties.endpoint(), objectKey);
        HttpRequest request = signedRequest("DELETE", uri, objectKey, new byte[0]);
        try {
            HttpResponse<byte[]> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 204 && response.statusCode() != 404 && response.statusCode() / 100 != 2) {
                throw new StorageException("Object storage DELETE failed with status " + response.statusCode());
            }
        } catch (IOException ex) {
            throw new StorageException("Object storage DELETE failed", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new StorageException("Object storage DELETE interrupted", ex);
        }
    }

    private URI objectUri(String endpoint, String objectKey) {
        String base = trimTrailingSlash(endpoint);
        return URI.create(base + canonicalUri(objectKey));
    }

    private String canonicalUri(String objectKey) {
        StringBuilder builder = new StringBuilder("/").append(properties.bucket());
        for (String segment : objectKey.split("/")) {
            if (!segment.isEmpty()) {
                builder.append('/').append(encode(segment));
            }
        }
        return builder.toString();
    }

    private HttpRequest signedRequest(String method, URI uri, String objectKey, byte[] payload) {
        Instant now = Instant.now();
        String amzDate = AMZ_DATE.format(now);
        String dateStamp = DATE_STAMP.format(now);
        String payloadHash = sha256Hex(payload);
        String host = uri.getAuthority();
        String canonicalUri = canonicalUri(objectKey);
        String canonicalHeaders =
                "host:" + host + "\n" + "x-amz-content-sha256:" + payloadHash + "\n" + "x-amz-date:" + amzDate + "\n";
        String signedHeaders = "host;x-amz-content-sha256;x-amz-date";
        String canonicalRequest =
                method + "\n" + canonicalUri + "\n" + "\n" + canonicalHeaders + "\n" + signedHeaders + "\n" + payloadHash;
        String credentialScope = dateStamp + "/" + properties.region() + "/s3/aws4_request";
        String stringToSign =
                ALGORITHM + "\n" + amzDate + "\n" + credentialScope + "\n" + sha256Hex(canonicalRequest);
        String signature = hex(hmac(signingKey(dateStamp), stringToSign));
        String authorization = ALGORITHM + " Credential=" + properties.accessKey() + "/" + credentialScope
                + ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;

        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(15))
                .header("x-amz-date", amzDate)
                .header("x-amz-content-sha256", payloadHash)
                .header("Authorization", authorization);
        if (method.equals("GET") || method.equals("DELETE")) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.method(method, HttpRequest.BodyPublishers.ofByteArray(payload));
        }
        return builder.build();
    }

    private String presign(String method, String objectKey, Duration ttl) {
        Instant now = Instant.now();
        String amzDate = AMZ_DATE.format(now);
        String dateStamp = DATE_STAMP.format(now);
        String credentialScope = dateStamp + "/" + properties.region() + "/s3/aws4_request";
        URI base = URI.create(trimTrailingSlash(properties.publicEndpoint()));
        String host = base.getAuthority();
        String canonicalUri = canonicalUri(objectKey);

        Map<String, String> query = new TreeMap<>();
        query.put("X-Amz-Algorithm", ALGORITHM);
        query.put("X-Amz-Credential", properties.accessKey() + "/" + credentialScope);
        query.put("X-Amz-Date", amzDate);
        query.put("X-Amz-Expires", Long.toString(ttl.toSeconds() <= 0 ? 60 : ttl.toSeconds()));
        query.put("X-Amz-SignedHeaders", "host");
        StringBuilder canonicalQuery = new StringBuilder();
        for (Map.Entry<String, String> entry : query.entrySet()) {
            if (!canonicalQuery.isEmpty()) {
                canonicalQuery.append('&');
            }
            canonicalQuery.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
        }

        String canonicalRequest = method + "\n" + canonicalUri + "\n" + canonicalQuery + "\n"
                + "host:" + host + "\n" + "\n" + "host" + "\n" + UNSIGNED_PAYLOAD;
        String stringToSign =
                ALGORITHM + "\n" + amzDate + "\n" + credentialScope + "\n" + sha256Hex(canonicalRequest);
        String signature = hex(hmac(signingKey(dateStamp), stringToSign));
        return base.getScheme() + "://" + host + canonicalUri + "?" + canonicalQuery + "&X-Amz-Signature="
                + signature;
    }

    private byte[] signingKey(String dateStamp) {
        byte[] kDate = hmac(("AWS4" + properties.secretKey()).getBytes(StandardCharsets.UTF_8), dateStamp);
        byte[] kRegion = hmac(kDate, properties.region());
        byte[] kService = hmac(kRegion, "s3");
        return hmac(kService, "aws4_request");
    }

    private static byte[] hmac(byte[] key, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("Could not compute HMAC", ex);
        }
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static String sha256Hex(String value) {
        return sha256Hex(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
