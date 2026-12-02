package org.akira.laptopstore.catalog.integration;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import org.akira.laptopstore.catalog.service.impl.ProductMediaServiceImpl;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfSystemProperty(named = "cart.test.jdbc-url", matches = ".+")
@SpringBootTest(properties = {
        "app.ai.enabled=false", "APP_SEED_DEMO_DATA=false",
        "app.media.r2.enabled=true", "app.media.r2.bucket=catalog-test",
        "app.media.r2.access-key-id=test-key", "app.media.r2.secret-access-key=test-secret",
        "app.media-base-url=https://media.example.test"
})
@AutoConfigureMockMvc
class CatalogR2MediaIntegrationTest {
    private static final String ADMIN = "/api/v1/admin";
    private static final String BUCKET = "/catalog-test";
    private static final Map<String, byte[]> OBJECTS = new ConcurrentHashMap<>();
    private static final AtomicInteger FAIL_ON_PUT = new AtomicInteger();
    private static final AtomicInteger PUT_COUNT = new AtomicInteger();
    private static final HttpServer S3 = startS3();

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ProductMediaServiceImpl mediaService;

    @DynamicPropertySource
    static void connection(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("cart.test.jdbc-url"));
        registry.add("spring.datasource.username", () -> System.getProperty("cart.test.username", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("cart.test.password", "postgres"));
        registry.add("app.media.r2.endpoint", () -> "http://127.0.0.1:" + S3.getAddress().getPort());
    }

    @AfterAll
    static void stopS3() {
        S3.stop(0);
    }

    @Test
    void savesProductAndBrandFilesUnderTheirIdsAndPreservesPreviewUrls() throws Exception {
        long productId = product();
        byte[] png = png();
        String preview = upload(ADMIN + "/products/images/upload", "files", png, "$[0].url");
        mvc.perform(get(preview)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(png));

        int oldPutCount = PUT_COUNT.get();
        String productUrl = value(saveImages(productId, image(preview)), "$[0].imageUrl");
        assertTrue(productUrl.matches("/uploads/products/" + productId + "/[a-f0-9-]+\\.png"));
        assertArrayEquals(png, OBJECTS.get(BUCKET + productUrl));
        assertEquals(oldPutCount + 1, PUT_COUNT.get());
        mvc.perform(get(preview)).andExpect(status().isTemporaryRedirect())
                .andExpect(redirectedUrl("https://media.example.test" + productUrl));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from product_media where storage_key = ? and content is null",
                Integer.class, productUrl.substring(1)));

        saveImages(productId, image(productUrl));
        assertEquals(oldPutCount + 1, PUT_COUNT.get());
        saveImages(productId, "");
        assertTrue(OBJECTS.containsKey(BUCKET + productUrl));

        String logoDraft = upload(ADMIN + "/brands/logo/upload", "file", png, "$.url");
        var brand = mvc.perform(post(ADMIN + "/brands").with(user("media-admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"R2 " + UUID.randomUUID() + "\",\"logoUrl\":\"" + logoDraft + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String logo = value(brand, "$.logoUrl");
        Number brandId = JsonPath.read(brand.getResponse().getContentAsString(), "$.id");
        assertTrue(logo.matches("/images/brands/" + brandId + "/[a-f0-9-]+\\.png"));
        assertArrayEquals(png, OBJECTS.get(BUCKET + logo));
    }

    @Test
    void failedBatchKeepsCatalogAndDraftsIntactAndRemovesNewObjects() throws Exception {
        long productId = product();
        String oldImage = "/uploads/products/existing/cover.webp";
        saveImages(productId, image(oldImage));
        byte[] png = png();
        String first = upload(ADMIN + "/products/images/upload", "files", png, "$[0].url");
        String second = upload(ADMIN + "/products/images/upload", "files", png, "$[0].url");
        var keysBefore = Map.copyOf(OBJECTS).keySet();

        FAIL_ON_PUT.set(2);
        mvc.perform(put(ADMIN + "/products/" + productId + "/images").with(user("media-admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[" + image(first) + "," + image(second) + "]"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("MEDIA_STORAGE_UNAVAILABLE"));

        assertEquals(keysBefore, OBJECTS.keySet());
        assertEquals(oldImage, jdbc.queryForObject(
                "select image_url from product_images where product_id = ?", String.class, productId));
        mvc.perform(get(first)).andExpect(status().isOk()).andExpect(content().bytes(png));
        mvc.perform(get(second)).andExpect(status().isOk()).andExpect(content().bytes(png));
    }

    @Test
    void expiresOnlyOldUnlinkedDraftsAndKeepsDatabaseMedia() throws Exception {
        byte[] png = png();
        String expired = upload(ADMIN + "/products/images/upload", "files", png, "$[0].url");
        String linked = upload(ADMIN + "/products/images/upload", "files", png, "$[0].url");
        String legacy = upload(ADMIN + "/products/images/upload", "files", png, "$[0].url");
        jdbc.update("update product_media set created_at = now() - interval '8 days' where id in (?, ?, ?)",
                mediaId(expired), mediaId(linked), mediaId(legacy));
        jdbc.update("update product_media set staged_for_r2 = false where id = ?", mediaId(legacy));
        jdbc.update("insert into product_images (product_id, image_url, is_primary) values (?, ?, true)", product(), linked);

        mediaService.expireR2Drafts();

        mvc.perform(get(expired)).andExpect(status().isNotFound());
        mvc.perform(get(linked)).andExpect(status().isOk());
        mvc.perform(get(legacy)).andExpect(status().isOk()).andExpect(content().bytes(png));
    }

    private MvcResult saveImages(long productId, String images) throws Exception {
        return mvc.perform(put(ADMIN + "/products/" + productId + "/images").with(user("media-admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("[" + images + "]"))
                .andExpect(status().isOk()).andReturn();
    }

    private String upload(String route, String field, byte[] png, String path) throws Exception {
        var result = mvc.perform(multipart(route).file(new MockMultipartFile(field, "photo.png", "image/png", png))
                        .with(user("media-admin").roles("ADMIN")))
                .andExpect(status().isCreated()).andReturn();
        return value(result, path);
    }

    private long product() {
        String id = UUID.randomUUID().toString();
        Long brand = jdbc.queryForObject("insert into brands (name) values (?) returning id", Long.class, id);
        Long category = jdbc.queryForObject("insert into categories (name) values (?) returning id", Long.class, id);
        return jdbc.queryForObject(
                "insert into products (brand_id, category_id, name) values (?, ?, ?) returning id",
                Long.class, brand, category, id);
    }

    private static String value(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private static String image(String url) {
        return "{\"imageUrl\":\"" + url + "\",\"isPrimary\":true}";
    }

    private static long mediaId(String url) {
        return Long.parseLong(url.substring(url.lastIndexOf('/') + 1));
    }

    private static byte[] png() throws IOException {
        try (var out = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(3, 3, BufferedImage.TYPE_INT_RGB), "png", out);
            return out.toByteArray();
        }
    }

    private static HttpServer startS3() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext(BUCKET, exchange -> {
                try (exchange) {
                    String path = exchange.getRequestURI().getPath();
                    if (exchange.getRequestMethod().equals("DELETE")) {
                        OBJECTS.remove(path);
                        exchange.sendResponseHeaders(204, -1);
                        return;
                    }
                    byte[] body = exchange.getRequestBody().readAllBytes();
                    PUT_COUNT.incrementAndGet();
                    if (FAIL_ON_PUT.getAndUpdate(count -> Math.max(0, count - 1)) == 1) {
                        byte[] failure = "<Error><Code>AccessDenied</Code></Error>".getBytes(StandardCharsets.UTF_8);
                        exchange.getResponseHeaders().set("Content-Type", "application/xml");
                        exchange.sendResponseHeaders(403, failure.length);
                        exchange.getResponseBody().write(failure);
                        return;
                    }
                    OBJECTS.put(path, body);
                    exchange.getResponseHeaders().set("ETag", "\"test-etag\"");
                    exchange.sendResponseHeaders(200, -1);
                }
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException("Could not start the S3 test endpoint", ex);
        }
    }
}
