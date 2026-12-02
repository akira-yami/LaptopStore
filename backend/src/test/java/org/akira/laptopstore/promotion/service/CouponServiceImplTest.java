package org.akira.laptopstore.promotion.service;

import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.exception.ValidationException;
import org.akira.laptopstore.promotion.dto.request.CreateCouponRequest;
import org.akira.laptopstore.promotion.dto.request.UpdateCouponRequest;
import org.akira.laptopstore.promotion.dto.response.AvailableCouponResponse;
import org.akira.laptopstore.promotion.dto.response.CouponEvaluation;
import org.akira.laptopstore.promotion.entity.Coupon;
import org.akira.laptopstore.promotion.entity.CouponUsage;
import org.akira.laptopstore.promotion.enums.CouponUsageStatus;
import org.akira.laptopstore.promotion.enums.DiscountType;
import org.akira.laptopstore.promotion.exception.CouponCodeConflictException;
import org.akira.laptopstore.promotion.exception.CouponNotApplicableException;
import org.akira.laptopstore.promotion.repository.CouponRepository;
import org.akira.laptopstore.promotion.repository.CouponUsageRepository;
import org.akira.laptopstore.promotion.service.Impl.CouponServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CouponServiceImplTest {
    @Mock private CouponRepository coupons;
    @Mock private CouponUsageRepository usages;
    private CouponServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CouponServiceImpl(coupons, usages);
    }

    // ---------- CRUD ----------

    @Test
    void createRejectsDuplicateCodeIgnoringCaseAndWhitespace() {
        when(coupons.existsByCodeIgnoreCase("SALE10")).thenReturn(true);

        assertThrows(CouponCodeConflictException.class,
                () -> service.createCoupon(createRequest("  sale10 ")));
        verify(coupons, never()).save(any());
    }

    @Test
    void createNormalizesCodeToUpperCase() {
        when(coupons.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var created = service.createCoupon(createRequest(" sale10 "));
        assertEquals("SALE10", created.getCode());
        assertTrue(created.isActive());
        assertFalse(created.isFeatured());
    }

    @Test
    void createCanSaveFeaturedAndPausedTogether() {
        when(coupons.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        CreateCouponRequest request = createRequest("SALE10");
        request.setFeatured(true);
        request.setActive(false);

        var created = service.createCoupon(request);
        assertTrue(created.isFeatured());
        assertFalse(created.isActive());
    }

    @Test
    void createRejectsPercentOver100() {
        CreateCouponRequest request = createRequest("SALE10");
        request.setDiscountValue(new BigDecimal("101"));

        assertThrows(ValidationException.class, () -> service.createCoupon(request));
    }

    @Test
    void getByIdThrowsNotFound() {
        when(coupons.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.getCouponById(99L));
    }

    @Test
    void updateKeepsActiveAndFeaturedWhenNotSent() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        coupon.setFeatured(true);
        when(coupons.findById(1L)).thenReturn(Optional.of(coupon));
        when(coupons.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        UpdateCouponRequest request = new UpdateCouponRequest();
        request.setCode("SALE10");
        request.setDiscountType(DiscountType.PERCENT);
        request.setDiscountValue(new BigDecimal("15"));

        var updated = service.updateCoupon(1L, request);
        assertTrue(updated.isActive());
        assertTrue(updated.isFeatured());
    }

    @Test
    void updateRejectsFeaturingPersonalCoupon() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        coupon.setOwnerUserId(42L);
        when(coupons.findById(1L)).thenReturn(Optional.of(coupon));
        UpdateCouponRequest request = new UpdateCouponRequest();
        request.setCode("SALE10");
        request.setDiscountType(DiscountType.PERCENT);
        request.setDiscountValue(new BigDecimal("10"));
        request.setFeatured(true);

        assertThrows(ValidationException.class, () -> service.updateCoupon(1L, request));
        assertFalse(coupon.isFeatured());
        verify(coupons, never()).save(any());
    }

    @Test
    void deleteUsedCouponOnlyDeactivates() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        when(coupons.findById(1L)).thenReturn(Optional.of(coupon));
        when(usages.existsByCouponId(1L)).thenReturn(true);

        service.deleteCoupon(1L);

        assertFalse(coupon.isActive());
        verify(coupons, never()).delete(any());
    }

    @Test
    void deleteUnusedCouponRemovesIt() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        when(coupons.findById(1L)).thenReturn(Optional.of(coupon));
        when(usages.existsByCouponId(1L)).thenReturn(false);

        service.deleteCoupon(1L);

        verify(coupons).delete(coupon);
    }

    // ---------- Điều kiện áp dụng ----------

    @Test
    void expiredCouponIsNotApplicable() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        coupon.setEndsAt(Instant.now().minus(Duration.ofMinutes(1)));
        when(coupons.findByCodeIgnoreCase("SALE10")).thenReturn(Optional.of(coupon));

        assertThrows(CouponNotApplicableException.class,
                () -> service.evaluateForCheckout("sale10", 42L, new BigDecimal("1000000")));
    }

    @Test
    void notStartedCouponIsNotApplicable() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        coupon.setStartsAt(Instant.now().plus(Duration.ofDays(1)));
        when(coupons.findByCodeIgnoreCase("SALE10")).thenReturn(Optional.of(coupon));

        assertThrows(CouponNotApplicableException.class,
                () -> service.evaluateForCheckout("SALE10", 42L, new BigDecimal("1000000")));
    }

    @Test
    void inactiveCouponIsNotApplicable() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        coupon.setActive(false);
        when(coupons.findByCodeIgnoreCase("SALE10")).thenReturn(Optional.of(coupon));

        assertThrows(CouponNotApplicableException.class,
                () -> service.evaluateForCheckout("SALE10", 42L, new BigDecimal("1000000")));
    }

    @Test
    void subtotalBelowMinimumIsNotApplicable() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        coupon.setMinOrderAmount(new BigDecimal("5000000"));
        when(coupons.findByCodeIgnoreCase("SALE10")).thenReturn(Optional.of(coupon));

        assertThrows(CouponNotApplicableException.class,
                () -> service.evaluateForCheckout("SALE10", 42L, new BigDecimal("1000000")));
    }

    @Test
    void totalUsageLimitReachedIsNotApplicable() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        coupon.setUsageLimit(5);
        when(coupons.findByCodeIgnoreCase("SALE10")).thenReturn(Optional.of(coupon));
        when(usages.countByCouponIdAndStatus(1L, CouponUsageStatus.ACTIVE)).thenReturn(5L);

        assertThrows(CouponNotApplicableException.class,
                () -> service.evaluateForCheckout("SALE10", 42L, new BigDecimal("1000000")));
    }

    @Test
    void perUserLimitReachedIsNotApplicable() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        coupon.setUsagePerUser(1);
        when(coupons.findByCodeIgnoreCase("SALE10")).thenReturn(Optional.of(coupon));
        when(usages.countByCouponIdAndUserIdAndStatus(1L, 42L, CouponUsageStatus.ACTIVE)).thenReturn(1L);

        assertThrows(CouponNotApplicableException.class,
                () -> service.evaluateForCheckout("SALE10", 42L, new BigDecimal("1000000")));
    }

    // ---------- Tính tiền giảm ----------

    @Test
    void percentDiscountIsCappedByMaxDiscount() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        coupon.setMaxDiscount(new BigDecimal("200000"));
        when(coupons.findByCodeIgnoreCase("SALE10")).thenReturn(Optional.of(coupon));

        CouponEvaluation result = service.evaluateForCheckout("SALE10", 42L, new BigDecimal("5000000"));

        assertEquals(new BigDecimal("200000.00"), result.discountAmount());
    }

    @Test
    void fixedDiscountNeverExceedsSubtotal() {
        Coupon coupon = coupon(DiscountType.FIXED, "500000");
        when(coupons.findByCodeIgnoreCase("SALE10")).thenReturn(Optional.of(coupon));

        CouponEvaluation result = service.evaluateForCheckout("SALE10", 42L, new BigDecimal("300000"));

        assertEquals(new BigDecimal("300000.00"), result.discountAmount());
    }

    // ---------- Reserve / release ----------

    @Test
    void reserveSavesActiveUsageWithDiscount() {
        Coupon coupon = coupon(DiscountType.PERCENT, "10");
        when(coupons.findByCodeForUpdate("SALE10")).thenReturn(Optional.of(coupon));

        service.reserveForOrder("sale10", 42L, 100L, new BigDecimal("1000000"));

        ArgumentCaptor<CouponUsage> captor = ArgumentCaptor.forClass(CouponUsage.class);
        verify(usages).save(captor.capture());
        assertEquals(100L, captor.getValue().getOrderId());
        assertEquals(CouponUsageStatus.ACTIVE, captor.getValue().getStatus());
        assertEquals(new BigDecimal("100000.00"), captor.getValue().getDiscountAmount());
    }

    @Test
    void reserveRejectsOrderThatAlreadyHasCoupon() {
        when(usages.existsByOrderId(100L)).thenReturn(true);

        assertThrows(ValidationException.class,
                () -> service.reserveForOrder("SALE10", 42L, 100L, new BigDecimal("1000000")));
        verify(usages, never()).save(any());
    }

    @Test
    void releaseIsIdempotent() {
        CouponUsage usage = CouponUsage.builder()
                .id(5L).orderId(100L).status(CouponUsageStatus.ACTIVE).build();
        when(usages.findByOrderId(100L)).thenReturn(Optional.of(usage));

        service.releaseForOrder(100L);
        service.releaseForOrder(100L);

        assertEquals(CouponUsageStatus.RELEASED, usage.getStatus());
        verify(usages, times(1)).save(usage);
    }

    @Test
    void releaseWithoutUsageDoesNothing() {
        when(usages.findByOrderId(100L)).thenReturn(Optional.empty());

        service.releaseForOrder(100L);

        verify(usages, never()).save(any());
    }

    @Test
    void personalLoyaltyCouponCannotBeUsedByAnotherUser() {
        Coupon personal = coupon(DiscountType.FIXED, "120000");
        personal.setCode("LYL100-XYZ");
        personal.setOwnerUserId(42L);
        when(coupons.findByCodeIgnoreCase("LYL100-XYZ")).thenReturn(Optional.of(personal));

        assertThrows(CouponNotApplicableException.class,
                () -> service.evaluateForCheckout("LYL100-XYZ", 99L, new BigDecimal("2000000")));
    }

    @Test
    void personalLoyaltyCouponCanBeUsedByOwner() {
        Coupon personal = coupon(DiscountType.FIXED, "120000");
        personal.setCode("LYL100-XYZ");
        personal.setOwnerUserId(42L);
        when(coupons.findByCodeIgnoreCase("LYL100-XYZ")).thenReturn(Optional.of(personal));

        CouponEvaluation eval = service.evaluateForCheckout("LYL100-XYZ", 42L, new BigDecimal("2000000"));
        assertEquals(new BigDecimal("120000.00"), eval.discountAmount());
    }

    @Test
    void getAvailableCouponsForUserReturnsActivePublicAndOwnPersonalCouponsWithRemainingQuota() {
        Instant now = Instant.now();
        Coupon personalAvailable = Coupon.builder()
                .id(10L)
                .code("LYL50-OWN")
                .ownerUserId(42L)
                .discountType(DiscountType.FIXED)
                .discountValue(new BigDecimal("50000"))
                .minOrderAmount(new BigDecimal("500000"))
                .usageLimit(1)
                .usagePerUser(1)
                .startsAt(now.minus(Duration.ofHours(1)))
                .endsAt(now.plus(Duration.ofDays(15)))
                .active(true)
                .build();
        Coupon publicAvailable = Coupon.builder()
                .id(11L)
                .code("WELCOME10")
                .ownerUserId(null)
                .discountType(DiscountType.PERCENT)
                .discountValue(new BigDecimal("10"))
                .maxDiscount(new BigDecimal("300000"))
                .usageLimit(100)
                .usagePerUser(2)
                .startsAt(now.minus(Duration.ofDays(1)))
                .endsAt(now.plus(Duration.ofDays(7)))
                .active(true)
                .build();
        Coupon exhaustedCoupon = Coupon.builder()
                .id(12L)
                .code("USEDUP")
                .ownerUserId(42L)
                .discountType(DiscountType.FIXED)
                .discountValue(new BigDecimal("50000"))
                .usageLimit(1)
                .usagePerUser(1)
                .active(true)
                .build();

        when(coupons.findActiveCandidatesForUser(42L))
                .thenReturn(List.of(personalAvailable, publicAvailable, exhaustedCoupon));
        when(usages.countByCouponIdAndStatus(10L, CouponUsageStatus.ACTIVE)).thenReturn(0L);
        when(usages.countByCouponIdAndUserIdAndStatus(10L, 42L, CouponUsageStatus.ACTIVE)).thenReturn(0L);
        when(usages.countByCouponIdAndStatus(11L, CouponUsageStatus.ACTIVE)).thenReturn(20L);
        when(usages.countByCouponIdAndUserIdAndStatus(11L, 42L, CouponUsageStatus.ACTIVE)).thenReturn(1L);
        when(usages.countByCouponIdAndStatus(12L, CouponUsageStatus.ACTIVE)).thenReturn(1L);

        List<AvailableCouponResponse> available = service.getAvailableCouponsForUser(42L);

        assertEquals(2, available.size());
        assertEquals("LYL50-OWN", available.get(0).getCode());
        assertTrue(available.get(0).isPersonal());
        assertEquals(1, available.get(0).getRemainingUserUses());
        assertEquals("WELCOME10", available.get(1).getCode());
        assertFalse(available.get(1).isPersonal());
        assertEquals(80, available.get(1).getRemainingTotalUses());
        assertEquals(1, available.get(1).getRemainingUserUses());
    }

    @Test
    void getPublicActiveCouponsReturnsOnlyValidPublicCoupons() {
        Instant now = Instant.now();
        Coupon validPublic = Coupon.builder()
                .id(20L)
                .code("SUMMER20")
                .ownerUserId(null)
                .discountType(DiscountType.PERCENT)
                .discountValue(new BigDecimal("20"))
                .maxDiscount(new BigDecimal("500000"))
                .usageLimit(50)
                .usagePerUser(1)
                .startsAt(now.minus(Duration.ofDays(1)))
                .endsAt(now.plus(Duration.ofDays(5)))
                .active(true)
                .build();
        Coupon expiredPublic = Coupon.builder()
                .id(21L)
                .code("OLD10")
                .ownerUserId(null)
                .discountType(DiscountType.FIXED)
                .discountValue(new BigDecimal("100000"))
                .endsAt(now.minus(Duration.ofHours(1)))
                .active(true)
                .build();
        Coupon exhaustedPublic = Coupon.builder()
                .id(22L)
                .code("FULL10")
                .ownerUserId(null)
                .discountType(DiscountType.FIXED)
                .discountValue(new BigDecimal("100000"))
                .usageLimit(5)
                .active(true)
                .build();
        Coupon personalLeaked = Coupon.builder()
                .id(23L)
                .code("VIP-PERSONAL")
                .ownerUserId(99L)
                .discountType(DiscountType.FIXED)
                .discountValue(new BigDecimal("200000"))
                .active(true)
                .build();

        when(coupons.findActivePublicCoupons())
                .thenReturn(List.of(validPublic, expiredPublic, exhaustedPublic, personalLeaked));
        when(usages.countByCouponIdAndStatus(20L, CouponUsageStatus.ACTIVE)).thenReturn(12L);
        when(usages.countByCouponIdAndStatus(22L, CouponUsageStatus.ACTIVE)).thenReturn(5L);

        List<AvailableCouponResponse> result = service.getPublicActiveCoupons();

        assertEquals(1, result.size());
        assertEquals("SUMMER20", result.get(0).getCode());
        assertFalse(result.get(0).isPersonal());
        assertEquals(38, result.get(0).getRemainingTotalUses());
    }

    private CreateCouponRequest createRequest(String code) {
        CreateCouponRequest request = new CreateCouponRequest();
        request.setCode(code);
        request.setDiscountType(DiscountType.PERCENT);
        request.setDiscountValue(new BigDecimal("10"));
        return request;
    }

    private Coupon coupon(DiscountType type, String value) {
        return Coupon.builder()
                .id(1L)
                .code("SALE10")
                .discountType(type)
                .discountValue(new BigDecimal(value))
                .active(true)
                .build();
    }
}
