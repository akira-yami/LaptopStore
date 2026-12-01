package org.akira.laptopstore.payment.service;

import java.util.Map;

import org.akira.laptopstore.payment.dto.response.VnPayIpnResponse;
import org.akira.laptopstore.payment.dto.response.VnPayReturnResponse;

public interface VnPayCallbackService {

        /**
         * Xử lý IPN do server VNPay gửi về.
         *
         * Kiểm tra chữ ký, merchant, transaction reference và số tiền.
         * Sau đó cập nhật trạng thái PaymentTransaction và Payment.
         *
         * Đây là nguồn xác nhận chính thức trạng thái thanh toán VNPay.
         */
        VnPayIpnResponse handleIpn(Map<String, String> params);

        /**
         * Xác minh và chốt kết quả khi VNPay redirect trình duyệt người dùng về hệ thống.
         *
         * Xác thực đầy đủ chữ ký HMAC-SHA512, TMN code, số tiền khớp Payment và cập nhật
         * trạng thái Payment/Order idempotent (hữu ích cả khi IPN không tới được localhost
         * hoặc đến chậm hơn redirect).
         */
        VnPayReturnResponse inspectReturn(Map<String, String> params);
}