package com.socialhub.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.socialhub.media.client.ContentAccessClient;
import com.socialhub.media.client.StoryAccessClient;
import com.socialhub.media.storage.ObjectStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:media_api_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false",
    "socialhub.media.max-size-bytes=100000",
    "socialhub.media.max-dimension=100"
})
class MediaApiTests {

    private static final String PRESIGN_BASE = "https://storage.test/";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ObjectStorage objectStorage;

    @MockitoBean
    private ContentAccessClient contentAccessClient;

    @MockitoBean
    private StoryAccessClient storyAccessClient;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(objectStorage.presignPut(anyString(), any()))
                .thenAnswer(invocation -> PRESIGN_BASE + invocation.getArgument(0) + "?X-Amz-Signature=test");
        when(objectStorage.presignGet(anyString(), any()))
                .thenAnswer(invocation -> PRESIGN_BASE + invocation.getArgument(0) + "?X-Amz-Signature=read");
    }

    @Test
    void uploadWorkflowMarksImageReadyAndEnforcesOwnership() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        byte[] png = pngImage(10, 20);

        MvcResult initResult = mockMvc.perform(post("/api/v1/media/uploads")
                        .with(jwtUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentType":"image/png","sizeBytes":%d}
                                """.formatted(png.length)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uploadId").isNotEmpty())
                .andExpect(jsonPath("$.mediaId").isNotEmpty())
                .andExpect(jsonPath("$.method").value("PUT"))
                .andExpect(jsonPath("$.headers['Content-Type']").value("image/png"))
                .andExpect(jsonPath("$.uploadUrl").value(org.hamcrest.Matchers.startsWith(PRESIGN_BASE)))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn();
        JsonNode init = json(initResult);
        String uploadId = init.get("uploadId").asString();
        String mediaId = init.get("mediaId").asString();
        String uploadUrl = init.get("uploadUrl").asString();
        String objectKey = uploadUrl.substring(PRESIGN_BASE.length(), uploadUrl.indexOf('?'));
        assertThat(objectKey).startsWith(owner + "/" + mediaId + "/");

        // Pending asset is visible to its owner without a URL.
        mockMvc.perform(get("/api/v1/media/{mediaId}", mediaId).with(jwtUser(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.url").doesNotExist());

        // Another user cannot complete the upload.
        mockMvc.perform(post("/api/v1/media/uploads/{uploadId}/complete", uploadId).with(jwtUser(other)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("UPLOAD_NOT_OWNED"));

        // Completing before the file exists is rejected.
        when(objectStorage.download(objectKey)).thenReturn(null);
        mockMvc.perform(post("/api/v1/media/uploads/{uploadId}/complete", uploadId).with(jwtUser(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UPLOAD_NOT_RECEIVED"));

        when(objectStorage.download(objectKey)).thenReturn(png);
        mockMvc.perform(post("/api/v1/media/uploads/{uploadId}/complete", uploadId).with(jwtUser(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(mediaId))
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.mimeType").value("image/png"))
                .andExpect(jsonPath("$.width").value(10))
                .andExpect(jsonPath("$.height").value(20))
                .andExpect(jsonPath("$.sizeBytes").value(png.length))
                .andExpect(jsonPath("$.checksum").isNotEmpty())
                .andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.startsWith(PRESIGN_BASE)));
        assertThat(eventCount("MediaReady", UUID.fromString(mediaId))).isEqualTo(1);

        // Completing twice is idempotent and does not duplicate the event.
        mockMvc.perform(post("/api/v1/media/uploads/{uploadId}/complete", uploadId).with(jwtUser(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));
        assertThat(eventCount("MediaReady", UUID.fromString(mediaId))).isEqualTo(1);

        // Non-owner access depends on Content Service visibility.
        mockMvc.perform(get("/api/v1/media/{mediaId}", mediaId).with(jwtUser(other)))
                .andExpect(status().isNotFound());
        when(contentAccessClient.canViewMedia(UUID.fromString(mediaId), other)).thenReturn(true);
        mockMvc.perform(get("/api/v1/media/{mediaId}", mediaId).with(jwtUser(other)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.startsWith(PRESIGN_BASE)));
    }

    @Test
    void rejectedUploadsArePersistedAndEmitted() throws Exception {
        UUID owner = UUID.randomUUID();
        byte[] notAnImage = "this is not an image".getBytes(StandardCharsets.UTF_8);

        JsonNode init = initUpload(owner, "image/png", notAnImage.length);
        String uploadId = init.get("uploadId").asString();
        String mediaId = init.get("mediaId").asString();
        String objectKey = objectKey(init);
        when(objectStorage.download(objectKey)).thenReturn(notAnImage);

        mockMvc.perform(post("/api/v1/media/uploads/{uploadId}/complete", uploadId).with(jwtUser(owner)))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
        verify(objectStorage).delete(objectKey);
        assertThat(eventCount("MediaRejected", UUID.fromString(mediaId))).isEqualTo(1);

        mockMvc.perform(get("/api/v1/media/{mediaId}", mediaId).with(jwtUser(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mockMvc.perform(post("/api/v1/media/uploads/{uploadId}/complete", uploadId).with(jwtUser(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UPLOAD_REJECTED"));
    }

    @Test
    void contentMustMatchDeclaredTypeAndLimits() throws Exception {
        UUID owner = UUID.randomUUID();
        byte[] png = pngImage(10, 10);

        // Actual PNG declared as JPEG is rejected.
        JsonNode mismatch = initUpload(owner, "image/jpeg", png.length);
        when(objectStorage.download(objectKey(mismatch))).thenReturn(png);
        mockMvc.perform(post("/api/v1/media/uploads/{uploadId}/complete", mismatch.get("uploadId").asString())
                        .with(jwtUser(owner)))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));

        // Dimensions above the configured limit are rejected.
        byte[] wide = pngImage(200, 10);
        JsonNode tooWide = initUpload(owner, "image/png", wide.length);
        when(objectStorage.download(objectKey(tooWide))).thenReturn(wide);
        mockMvc.perform(post("/api/v1/media/uploads/{uploadId}/complete", tooWide.get("uploadId").asString())
                        .with(jwtUser(owner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEDIA_DIMENSIONS_EXCEEDED"));

        // Unsupported declared type is refused before creating an upload.
        mockMvc.perform(post("/api/v1/media/uploads")
                        .with(jwtUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentType":"image/svg+xml","sizeBytes":100}
                                """))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));

        // Declared size over the configured limit is refused.
        mockMvc.perform(post("/api/v1/media/uploads")
                        .with(jwtUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentType":"image/png","sizeBytes":100001}
                                """))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("MEDIA_TOO_LARGE"));

        // Invalid payload shapes are validation errors.
        mockMvc.perform(post("/api/v1/media/uploads")
                        .with(jwtUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentType":"","sizeBytes":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void expiredUploadCannotBeCompleted() throws Exception {
        UUID owner = UUID.randomUUID();
        byte[] png = pngImage(10, 10);
        JsonNode init = initUpload(owner, "image/png", png.length);
        String uploadId = init.get("uploadId").asString();

        jdbcTemplate.update(
                "update media_upload set upload_expires_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)),
                UUID.fromString(uploadId));

        mockMvc.perform(post("/api/v1/media/uploads/{uploadId}/complete", uploadId).with(jwtUser(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UPLOAD_EXPIRED"));
        verify(objectStorage, never()).download(anyString());
        assertThat(jdbcTemplate.queryForObject(
                        "select status from media_upload where id = ?", String.class, UUID.fromString(uploadId)))
                .isEqualTo("EXPIRED");
    }

    @Test
    void unauthenticatedAndUnknownResourcesAreRejected() throws Exception {
        UUID user = UUID.randomUUID();
        mockMvc.perform(post("/api/v1/media/uploads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"image/png\",\"sizeBytes\":10}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/v1/media/{mediaId}", UUID.randomUUID()).with(jwtUser(user)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEDIA_NOT_FOUND"));
        mockMvc.perform(post("/api/v1/media/uploads/{uploadId}/complete", UUID.randomUUID()).with(jwtUser(user)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("UPLOAD_NOT_FOUND"));
    }

    private JsonNode initUpload(UUID owner, String contentType, int sizeBytes) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/media/uploads")
                        .with(jwtUser(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentType":"%s","sizeBytes":%d}
                                """.formatted(contentType, sizeBytes)))
                .andExpect(status().isCreated())
                .andReturn();
        return json(result);
    }

    private static String objectKey(JsonNode init) {
        String url = init.get("uploadUrl").asString();
        return url.substring(PRESIGN_BASE.length(), url.indexOf('?'));
    }

    private int eventCount(String eventType, UUID aggregateId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from outbox_event where event_type = ? and aggregate_id = ?",
                Integer.class,
                eventType,
                aggregateId);
        return count == null ? 0 : count;
    }

    private static byte[] pngImage(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static RequestPostProcessor jwtUser(UUID userId) {
        return jwt().jwt(jwt -> jwt.subject(userId.toString()).claim("username", "user-" + userId));
    }
}
