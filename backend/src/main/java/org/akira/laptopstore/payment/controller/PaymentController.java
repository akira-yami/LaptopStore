package org.akira.laptopstore.payment.controller;

import org.akira.laptopstore.payment.dto.request.RecordCodPaymentRequest;
import org.akira.laptopstore.payment.dto.request.StartPaymentRequest;
import org.akira.laptopstore.payment.dto.response.PaymentResponse;
import org.akira.laptopstore.payment.dto.response.PaymentSessionResponse;
import org.akira.laptopstore.payment.service.PaymentService;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

        private final PaymentService paymentService;

        /**
         * Khởi tạo thanh toán cho một đơn hàng của user hiện tại.
         *
         * User gửi orderId và phương thức thanh toán.
         * Controller lấy userId từ tài khoản đang đăng nhập
         * và chuyển dữ liệu cho PaymentService xử lý.
         *
         * @return Payment vừa được tạo với HTTP 201.
         */
        @PostMapping
        @PreAuthorize("hasRole('USER')")
        public ResponseEntity<PaymentResponse> startPayment(
                        @AuthenticationPrincipal CustomUserDetails userDetails,
                        @Valid @RequestBody StartPaymentRequest request) {

                PaymentResponse response = paymentService.startPayment(
                                userDetails.getId(),
                                request);

                return ResponseEntity.status(201).body(response);
        }

        /**
         * Lấy thông tin một Payment theo paymentId.
         *
         * Chỉ USER sở hữu đơn hàng liên quan mới được xem.
         */
        @GetMapping("/{id}")
        @PreAuthorize("hasRole('USER')")
        public ResponseEntity<PaymentResponse> getById(
                        @AuthenticationPrincipal CustomUserDetails userDetails,
                        @PathVariable Long id) {

                return ResponseEntity.ok(
                                paymentService.getById(
                                                userDetails.getId(),
                                                id));
        }

        /**
         * Lấy thông tin thanh toán của một đơn hàng theo orderId.
         *
         * Dùng khi frontend cần kiểm tra đơn hàng đã thanh toán
         * hay đang chờ thanh toán.
         */
        @GetMapping("/order/{orderId}")
        @PreAuthorize("hasRole('USER')")
        public ResponseEntity<PaymentResponse> getByOrder(
                        @AuthenticationPrincipal CustomUserDetails userDetails,
                        @PathVariable Long orderId) {

                return ResponseEntity.ok(
                                paymentService.getByOrderId(
                                                userDetails.getId(),
                                                orderId));
        }

        /**
         * Tra cứu hàng loạt trạng thái thanh toán theo danh sách orderId cho STAFF/ADMIN.
         */
        @GetMapping("/staff/by-orders")
        @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
        public ResponseEntity<List<PaymentResponse>> getByOrderIdsForStaff(
                        @RequestParam(name = "orderIds", required = false) List<Long> orderIds) {

                return ResponseEntity.ok(
                                paymentService.getByOrderIdsForStaff(orderIds));
        }

        /**
         * Xác nhận đã thu tiền đối với thanh toán COD.
         *
         * Chỉ STAFF hoặc ADMIN được thực hiện,
         * thường được gọi sau khi đơn hàng đã giao thành công.
         */
        @PutMapping("/cod")
        @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
        public ResponseEntity<PaymentResponse> recordCod(
                        @AuthenticationPrincipal CustomUserDetails userDetails,
                        @Valid @RequestBody RecordCodPaymentRequest request) {

                return ResponseEntity.ok(
                                paymentService.recordCodPayment(userDetails.getId(), request));
        }

        /**
         * Tạo phiên thanh toán VNPay cho Payment.
         *
         * Backend tạo PaymentTransaction và URL thanh toán,
         * sau đó frontend dùng URL này để redirect user sang VNPay.
         */
        @PostMapping("/{paymentId}/vnpay-session")
        @PreAuthorize("hasRole('USER')")
        public ResponseEntity<PaymentSessionResponse> createVnpaySession(
                        @AuthenticationPrincipal CustomUserDetails userDetails,
                        @PathVariable Long paymentId,
                        HttpServletRequest request) {

                PaymentSessionResponse response = paymentService.createVnpaySession(
                                userDetails.getId(),
                                paymentId,
                                request.getRemoteAddr(),
                                resolveRequestOrigin(request));

                return ResponseEntity.ok(response);
        }

        private String resolveRequestOrigin(HttpServletRequest request) {
                String origin = request.getHeader("Origin");
                if (origin != null && !origin.isBlank() && !"null".equalsIgnoreCase(origin.trim())) {
                        return origin.trim();
                }
                String referer = request.getHeader("Referer");
                if (referer != null && !referer.isBlank()) {
                        try {
                                java.net.URI uri = java.net.URI.create(referer.trim());
                                if (uri.getScheme() != null && uri.getHost() != null) {
                                        String portSuffix = uri.getPort() > 0 ? ":" + uri.getPort() : "";
                                        return uri.getScheme() + "://" + uri.getHost() + portSuffix;
                                }
                        } catch (IllegalArgumentException ignored) {
                                return null;
                        }
                }
                return null;
        }
}
