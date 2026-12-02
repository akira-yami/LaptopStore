package org.akira.laptopstore.integration;

import org.akira.laptopstore.user.dto.AddressResponse;
import org.akira.laptopstore.user.dto.CreateAddressRequest;
import org.akira.laptopstore.user.dto.UpdateAddressRequest;
import org.akira.laptopstore.user.service.AddressService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class Sprint2DataIntegrityIT extends AbstractPostgresIT {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private AddressService addressService;

    @Test
    void failedGalleryRollsBackProductAndCanBeRetried() throws Exception {
        String sku = "SPRINT2-" + UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
        Long brand = jdbc.queryForObject("insert into brands (name) values (?) returning id", Long.class, sku);
        Long category = jdbc.queryForObject("insert into categories (name) values (?) returning id", Long.class, sku);
        String request = """
                {
                  "product": {"name":"%s","description":"Laptop","sku":"%s","price":20000000,"brandId":%d,"categoryId":%d},
                  "initialVariant": {"ram":"16GB","storage":"512GB","color":"Bạc","discountPrice":18000000},
                  "specification": {"cpu":"%s"},
                  "images": [{"imageUrl":"%s","isPrimary":true}]
                }
                """;
        String route = "/api/v1/admin/products/with-variant";

        mvc.perform(post(route).with(user("catalog-admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.formatted(sku, sku, brand, category, sku, "/invalid/cover.png")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IMAGE_URL"));

        assertThat(jdbc.queryForObject("select count(*) from products where name = ?", Long.class, sku)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from product_variants where sku = ?", Long.class, sku)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from product_specifications where cpu = ?", Long.class, sku)).isZero();

        String image = "https://example.test/" + sku + ".png";
        mvc.perform(post(route).with(user("catalog-admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.formatted(sku, sku, brand, category, sku, image)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.variants[0].sku").value(sku))
                .andExpect(jsonPath("$.variants[0].quantity").value(0))
                .andExpect(jsonPath("$.specification.cpu").value(sku))
                .andExpect(jsonPath("$.images[0].imageUrl").value(image));

        assertThat(jdbc.queryForObject("""
                select count(*) from products p
                join product_variants v on v.product_id = p.id
                join product_specifications s on s.product_id = p.id
                join product_images i on i.product_id = p.id
                where p.name = ? and v.sku = ? and s.cpu = ? and i.image_url = ?
                """, Long.class, sku, sku, sku, image)).isEqualTo(1);
    }

    @Test
    void concurrentRequestsLeaveOneDefaultAndDatabaseRejectsBypasses() throws Exception {
        Long userId = jdbc.queryForObject("insert into users (email, password_hash, username) values (?, ?, ?) returning id",
                Long.class, UUID.randomUUID() + "@example.test", "hash", "s2_" + UUID.randomUUID().toString().substring(0, 8));
        AddressResponse first = addressService.createAddress(userId, address("Địa chỉ đầu", false));
        addressService.createAddress(userId, address("Mặc định cũ", true));

        UpdateAddressRequest promote = new UpdateAddressRequest();
        promote.setRecipientName(first.getRecipientName());
        promote.setPhone(first.getPhone());
        promote.setCity(first.getCity());
        promote.setStreet(first.getStreet());
        promote.setIsDefault(true);

        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var updating = pool.submit(() -> {
                start.await();
                return addressService.updateAddress(userId, first.getId(), promote);
            });
            var creating = pool.submit(() -> {
                start.await();
                return addressService.createAddress(userId, address("Mặc định mới", true));
            });
            start.countDown();
            assertThat(updating.get(10, TimeUnit.SECONDS).getIsDefault()).isTrue();
            assertThat(creating.get(10, TimeUnit.SECONDS).getIsDefault()).isTrue();
        }

        List<AddressResponse> addresses = addressService.getUserAddresses(userId);
        assertThat(addresses).hasSize(3);
        assertThat(addresses).filteredOn(AddressResponse::getIsDefault).hasSize(1);
        Long otherAddress = addresses.stream().filter(a -> !a.getIsDefault()).findFirst().orElseThrow().getId();
        assertThatThrownBy(() -> jdbc.update("update addresses set is_default = true where id = ?", otherAddress))
                .isInstanceOf(DuplicateKeyException.class);
    }

    private static CreateAddressRequest address(String name, boolean isDefault) {
        CreateAddressRequest request = new CreateAddressRequest();
        request.setRecipientName(name);
        request.setPhone("0901234567");
        request.setCity("Hà Nội");
        request.setStreet("123 Nguyễn Trãi");
        request.setIsDefault(isDefault);
        return request;
    }
}
