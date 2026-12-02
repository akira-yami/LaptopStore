package org.akira.laptopstore.integration.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.akira.laptopstore.integration.AbstractPostgresIT;
import org.akira.laptopstore.order.entity.Order;
import org.akira.laptopstore.order.entity.enums.CheckoutPaymentMethod;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.repository.OrderRepository;
import org.akira.laptopstore.payment.entity.Payment;
import org.akira.laptopstore.payment.entity.PaymentTransaction;
import org.akira.laptopstore.payment.enums.PaymentMethod;
import org.akira.laptopstore.payment.enums.PaymentProvider;
import org.akira.laptopstore.payment.enums.PaymentStatus;
import org.akira.laptopstore.payment.enums.PaymentTransactionStatus;
import org.akira.laptopstore.payment.repository.PaymentRepository;
import org.akira.laptopstore.payment.repository.PaymentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/**
 * Integration test luồng callback VNPay (IPN + Return URL) trên PostgreSQL thật.
 *
 * Không @Transactional: callback chạy trong transaction riêng của service và dùng
 * SELECT ... FOR UPDATE, nên dữ liệu seed phải được commit thật.
 * Mỗi test tự tạo user/order/payment riêng (mã ngẫu nhiên) nên không cần dọn dẹp.
 *
 * Mã RspCode của IPN: 00 ok, 01 không thấy, 02 đã xử lý, 04 sai tiền, 97 sai chữ ký, 99 lỗi.
 */
class VnPayCallbackIT extends AbstractPostgresIT {

    private static final String IPN = "/api/v1/payments/vnpay/ipn";
    private static final String RETURN = "/api/v1/payments/vnpay/return";
    private static final BigDecimal AMOUNT = new BigDecimal("1500000.00");

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    OrderRepository orderRepository;
    @Autowired
    PaymentRepository paymentRepository;
    @Autowired
    PaymentTransactionRepository transactionRepository;

    private Long userId;

    @BeforeEach
    void createUser() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        userId = jdbc.queryForObject(
                "INSERT INTO users (email, password_hash, username) VALUES (?, 'x', ?) RETURNING id",
                Long.class, "it-" + suffix + "@test.local", "it_" + suffix);
    }

    // ---------------------------------------------------------------- IPN thành công

    @Test
    void ipn_success_marksTransactionSuccess_paymentPaid_orderConfirmed() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);

        ipn(successParams(seed, 1001L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("00"));

        assertThat(payment(seed).getStatus()).isEqualTo(PaymentStatus.PAID);
        PaymentTransaction tx = transaction(seed);
        assertThat(tx.getStatus()).isEqualTo(PaymentTransactionStatus.SUCCESS);
        assertThat(tx.getProviderTransactionId()).isEqualTo(1001L);
        assertThat(order(seed).getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(historyCount(seed, "CONFIRMED")).isEqualTo(1);
    }

    @Test
    void ipn_duplicate_returnsAlreadyProcessed_andDoesNotConfirmTwice() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> params = successParams(seed, 1002L);

        ipn(params).andExpect(jsonPath("$.RspCode").value("00"));
        ipn(params).andExpect(jsonPath("$.RspCode").value("02"));

        assertThat(payment(seed).getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(order(seed).getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(historyCount(seed, "CONFIRMED")).isEqualTo(1);
    }

    // ---------------------------------------------------------------- IPN bị từ chối

    @Test
    void ipn_invalidSignature_rejected_andNothingChanges() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> params = successParams(seed, 1003L);
        String hash = params.get("vnp_SecureHash");
        char last = hash.charAt(hash.length() - 1);
        params.put("vnp_SecureHash", hash.substring(0, hash.length() - 1) + (last == '0' ? '1' : '0'));

        ipn(params).andExpect(jsonPath("$.RspCode").value("97"));

        assertUntouched(seed);
    }

    @Test
    void ipn_tamperedAmountAfterSigning_rejectedAsInvalidSignature() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> params = successParams(seed, 1004L);
        params.put("vnp_Amount", "100"); // đổi sau khi ký

        ipn(params).andExpect(jsonPath("$.RspCode").value("97"));

        assertUntouched(seed);
    }

    @Test
    void ipn_unexpectedTmnCode_rejected() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> params = baseParams(seed, 1005L, "00", "00");
        params.put("vnp_TmnCode", "OTHERTMN");

        ipn(sign(params)).andExpect(jsonPath("$.RspCode").value("97"));

        assertUntouched(seed);
    }

    @Test
    void ipn_amountMismatch_rejected_andPaymentStaysPending() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> params = baseParams(seed, 1006L, "00", "00");
        params.put("vnp_Amount", vnpAmount(AMOUNT.subtract(BigDecimal.valueOf(1000))));

        ipn(sign(params)).andExpect(jsonPath("$.RspCode").value("04"));

        assertUntouched(seed);
    }

    @Test
    void ipn_unknownTransactionRef_returnsNotFound() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> params = baseParams(seed, 1007L, "00", "00");
        params.put("vnp_TxnRef", "NOT-EXIST-" + UUID.randomUUID());

        ipn(sign(params)).andExpect(jsonPath("$.RspCode").value("01"));

        assertUntouched(seed);
    }

    @Test
    void ipn_duplicateProviderTransactionNo_onAnotherTransaction_returnsSystemError() throws Exception {
        Seed first = seed(OrderStatus.PENDING_PAYMENT);
        Seed second = seed(OrderStatus.PENDING_PAYMENT);

        ipn(successParams(first, 2001L)).andExpect(jsonPath("$.RspCode").value("00"));
        ipn(successParams(second, 2001L)).andExpect(jsonPath("$.RspCode").value("99"));

        assertUntouched(second);
        assertThat(payment(first).getStatus()).isEqualTo(PaymentStatus.PAID);
    }

    // ---------------------------------------------------------------- VNPay báo thất bại

    @Test
    void ipn_gatewayFailure_marksTransactionFailed_paymentStaysPending_orderUnchanged() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> params = sign(baseParams(seed, 1008L, "24", "02")); // user hủy tại cổng

        // IPN vẫn phải trả 00 để VNPay ngừng gửi lại
        ipn(params).andExpect(jsonPath("$.RspCode").value("00"));

        assertThat(transaction(seed).getStatus()).isEqualTo(PaymentTransactionStatus.FAILED);
        assertThat(payment(seed).getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(order(seed).getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    @Test
    void ipn_afterGatewayFailure_successCallbackIsRejectedAsAlreadyProcessed() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);

        ipn(sign(baseParams(seed, 1009L, "24", "02"))).andExpect(jsonPath("$.RspCode").value("00"));
        ipn(successParams(seed, 1009L)).andExpect(jsonPath("$.RspCode").value("02"));

        assertThat(transaction(seed).getStatus()).isEqualTo(PaymentTransactionStatus.FAILED);
        assertThat(payment(seed).getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(order(seed).getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    // ---------------------------------------------------------------- thanh toán muộn

    @Test
    void ipn_successAfterOrderCancelled_recordsPaid_butOrderStaysCancelled() throws Exception {
        Seed seed = seed(OrderStatus.CANCELLED);

        ipn(successParams(seed, 1010L)).andExpect(jsonPath("$.RspCode").value("00"));

        assertThat(payment(seed).getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(transaction(seed).getStatus()).isEqualTo(PaymentTransactionStatus.SUCCESS);
        assertThat(order(seed).getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(historyCount(seed, "CONFIRMED")).isZero();

        // GHI NHẬN HÀNH VI HIỆN TẠI (chưa có hoàn tiền tự động): tiền khách đã trả được giữ ở Payment=PAID,
        // không có dòng StoreCredit nào và Payment không chuyển REFUNDED. Khi bổ sung tự động hoàn tiền
        // cho thanh toán muộn, đổi các assert này thành: Payment=REFUNDED, ví được cộng đúng 1 lần.
        assertThat(walletEntriesForOrder(seed)).isZero();
    }

    // ---------------------------------------------------------------- Return URL

    @Test
    void return_validSuccess_reportsSuccess_andConfirmsOrder() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);

        mvc.perform(get(RETURN).params(multi(successParams(seed, 1011L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signatureValid").value(true))
                .andExpect(jsonPath("$.successful").value(true))
                .andExpect(jsonPath("$.orderConfirmed").value(true));

        // Ghi nhận hành vi hiện tại: Return URL dùng chung processVerifiedCallback với IPN.
        // Nếu muốn Return URL chỉ đọc (không chốt PAID), đổi assert này sau khi sửa service.
        assertThat(payment(seed).getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(order(seed).getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void return_invalidSignature_reportsInvalid_andNothingChanges() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> params = successParams(seed, 1012L);
        params.put("vnp_SecureHash", "deadbeef");

        mvc.perform(get(RETURN).params(multi(params)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signatureValid").value(false))
                .andExpect(jsonPath("$.successful").value(false));

        assertUntouched(seed);
    }

    @Test
    void return_thenIpn_isIdempotent() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> params = successParams(seed, 1013L);

        mvc.perform(get(RETURN).params(multi(params))).andExpect(status().isOk());
        ipn(params).andExpect(jsonPath("$.RspCode").value("02"));

        assertThat(payment(seed).getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(historyCount(seed, "CONFIRMED")).isEqualTo(1);
    }

    // ---------------------------------------------------------------- Đồng thời (cần DB thật)

    @Test
    void ipn_concurrentDuplicates_confirmExactlyOnce() throws Exception {
        Seed seed = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> params = successParams(seed, 3001L);
        int threads = 6;

        List<String> codes = runConcurrently(threads, () -> {
            String body = mvc.perform(get(IPN).params(multi(params)))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            return body.contains("\"00\"") ? "00" : body.contains("\"02\"") ? "02" : body;
        });

        assertThat(codes).filteredOn("00"::equals).hasSize(1);
        assertThat(codes).filteredOn("02"::equals).hasSize(threads - 1);
        assertThat(payment(seed).getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(order(seed).getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(historyCount(seed, "CONFIRMED")).isEqualTo(1);
    }

    @Test
    void ipn_concurrentSameProviderTransactionNo_onDifferentPayments_onlyOneWins() throws Exception {
        Seed a = seed(OrderStatus.PENDING_PAYMENT);
        Seed b = seed(OrderStatus.PENDING_PAYMENT);
        Map<String, String> pa = successParams(a, 3002L);
        Map<String, String> pb = successParams(b, 3002L);

        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> fa = pool.submit(() -> { go.await(); return ipn(pa).andReturn(); });
            Future<?> fb = pool.submit(() -> { go.await(); return ipn(pb).andReturn(); });
            go.countDown();
            fa.get();
            fb.get();
        } finally {
            pool.shutdownNow();
        }

        long paid = List.of(payment(a), payment(b)).stream()
                .filter(p -> p.getStatus() == PaymentStatus.PAID).count();
        assertThat(paid).isEqualTo(1);
        Integer withTxNo = jdbc.queryForObject(
                "SELECT count(*) FROM payment_transactions WHERE provider_transaction_id = 3002", Integer.class);
        assertThat(withTxNo).isEqualTo(1);
    }

    // ================================================================ helpers

    private record Seed(Long orderId, Long paymentId, String txnRef) {
    }

    private Seed seed(OrderStatus orderStatus) {
        String code = "IT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Order order = orderRepository.save(Order.builder()
                .userId(userId)
                .orderCode(code)
                .status(orderStatus)
                .paymentMethod(CheckoutPaymentMethod.VNPAY)
                .subtotal(AMOUNT)
                .discountAmount(BigDecimal.ZERO)
                .shippingFee(BigDecimal.ZERO)
                .totalAmount(AMOUNT)
                .recipientName("Nguyen Van A")
                .recipientPhone("0900000000")
                .shippingAddress("1 Test Street")
                .build());

        Payment payment = paymentRepository.save(Payment.builder()
                .orderId(order.getId())
                .method(PaymentMethod.VNPAY)
                .amount(AMOUNT)
                .status(PaymentStatus.PENDING)
                .expiresAt(Instant.now().plusSeconds(900))
                .build());

        String txnRef = "TXN" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        transactionRepository.save(PaymentTransaction.builder()
                .payment(payment)
                .provider(PaymentProvider.VNPAY)
                .providerReference(txnRef)
                .amount(AMOUNT)
                .status(PaymentTransactionStatus.PENDING)
                .build());

        return new Seed(order.getId(), payment.getId(), txnRef);
    }

    private Order order(Seed s) {
        return orderRepository.findById(s.orderId()).orElseThrow();
    }

    private Payment payment(Seed s) {
        return paymentRepository.findById(s.paymentId()).orElseThrow();
    }

    private PaymentTransaction transaction(Seed s) {
        return transactionRepository.findAll().stream()
                .filter(t -> s.txnRef().equals(t.getProviderReference()))
                .findFirst().orElseThrow();
    }

    private int historyCount(Seed s, String toStatus) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM order_status_history WHERE order_id = ? AND to_status = ?",
                Integer.class, s.orderId(), toStatus);
    }

    private int walletEntriesForOrder(Seed s) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM store_credit_entries WHERE order_id = ?", Integer.class, s.orderId());
    }

    /** Callback bị từ chối thì mọi thứ phải còn nguyên như lúc seed. */
    private void assertUntouched(Seed s) {
        assertThat(payment(s).getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(transaction(s).getStatus()).isEqualTo(PaymentTransactionStatus.PENDING);
        assertThat(transaction(s).getProviderTransactionId()).isNull();
        assertThat(order(s).getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(historyCount(s, "CONFIRMED")).isZero();
    }

    private ResultActions ipn(Map<String, String> params) throws Exception {
        return mvc.perform(get(IPN).params(multi(params)));
    }

    private Map<String, String> successParams(Seed s, long providerTxNo) {
        return sign(baseParams(s, providerTxNo, "00", "00"));
    }

    private Map<String, String> baseParams(Seed s, long providerTxNo, String responseCode, String txStatus) {
        Map<String, String> p = new TreeMap<>();
        p.put("vnp_TmnCode", VNPAY_TMN_CODE);
        p.put("vnp_TxnRef", s.txnRef());
        p.put("vnp_Amount", vnpAmount(AMOUNT));
        p.put("vnp_ResponseCode", responseCode);
        p.put("vnp_TransactionStatus", txStatus);
        p.put("vnp_TransactionNo", String.valueOf(providerTxNo));
        p.put("vnp_BankCode", "NCB");
        p.put("vnp_PayDate", "20260101120000");
        return p;
    }

    private static String vnpAmount(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(100)).toBigIntegerExact().toString();
    }

    /** Ký đúng như VnPayGateway.verifySignature: TreeMap, bỏ giá trị rỗng, URL-encode, HMAC-SHA512. */
    private static Map<String, String> sign(Map<String, String> params) {
        Map<String, String> signed = new TreeMap<>(params);
        signed.remove("vnp_SecureHash");
        signed.remove("vnp_SecureHashType");
        StringBuilder data = new StringBuilder();
        signed.forEach((k, v) -> {
            if (v == null || v.isBlank()) {
                return;
            }
            if (data.length() > 0) {
                data.append('&');
            }
            data.append(k).append('=').append(java.net.URLEncoder.encode(v, StandardCharsets.US_ASCII));
        });
        signed.put("vnp_SecureHash", hmacSha512(VNPAY_HASH_SECRET, data.toString()));
        return signed;
    }

    private static String hmacSha512(String key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            StringBuilder hex = new StringBuilder();
            for (byte b : mac.doFinal(data.getBytes(StandardCharsets.UTF_8))) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static MultiValueMap<String, String> multi(Map<String, String> params) {
        MultiValueMap<String, String> m = new LinkedMultiValueMap<>();
        params.forEach(m::add);
        return m;
    }

    private static <T> List<T> runConcurrently(int threads, Callable<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            ready.await();
            go.countDown();
            List<T> results = new java.util.ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
