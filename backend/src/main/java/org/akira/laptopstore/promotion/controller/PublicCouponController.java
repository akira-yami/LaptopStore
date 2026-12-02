package org.akira.laptopstore.promotion.controller;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.promotion.dto.response.AvailableCouponResponse;
import org.akira.laptopstore.promotion.service.CouponService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/coupons")
@RequiredArgsConstructor
public class PublicCouponController {

    private final CouponService couponService;

    @GetMapping("/featured")
    public List<AvailableCouponResponse> getFeaturedCoupons() {
        return couponService.getFeaturedCoupons();
    }
}
