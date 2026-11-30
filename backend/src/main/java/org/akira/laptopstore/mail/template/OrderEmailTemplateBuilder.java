package org.akira.laptopstore.mail.template;

import org.akira.laptopstore.order.entity.enums.CheckoutPaymentMethod;
import org.akira.laptopstore.order.entity.enums.OrderStatus;
import org.akira.laptopstore.order.event.OrderCreatedEvent;
import org.akira.laptopstore.order.event.OrderStatusChangedEvent;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Map;

/**
 * Bộ dựng nội dung Email HTML chuẩn hóa cho thông báo đơn hàng và tài khoản.
 * - Mọi dữ liệu đầu vào từ người dùng/đơn hàng đều được escape qua {@link HtmlUtils#htmlEscape(String)}
 *   để ngăn chặn chèn mã HTML/Script độc hại (XSS in Email).
 */
public final class OrderEmailTemplateBuilder {

    private static final Locale VI_VN = Locale.forLanguageTag("vi-VN");

    private static final Map<OrderStatus, StatusCopy> STATUS_COPY_MAP = Map.ofEntries(
            Map.entry(OrderStatus.CREATED, new StatusCopy(
                    "Đã khởi tạo",
                    "#475569",
                    "Đơn hàng của bạn đã được khởi tạo trên hệ thống LaptopStore."
            )),
            Map.entry(OrderStatus.PENDING_PAYMENT, new StatusCopy(
                    "Chờ thanh toán online",
                    "#D97706",
                    "Vui lòng hoàn tất thanh toán trực tuyến trong vòng 15 phút để đơn hàng được xác nhận tự động."
            )),
            Map.entry(OrderStatus.WAITING_CONFIRMATION, new StatusCopy(
                    "Chờ xác nhận (COD)",
                    "#D97706",
                    "Đơn hàng thanh toán khi nhận hàng (COD) đã được tiếp nhận và đang chờ nhân viên xác nhận."
            )),
            Map.entry(OrderStatus.CONFIRMED, new StatusCopy(
                    "Đã xác nhận",
                    "#2563EB",
                    "Đơn hàng của bạn đã được xác nhận thành công và sẽ sớm chuyển sang bộ phận kho để đóng gói."
            )),
            Map.entry(OrderStatus.PACKING, new StatusCopy(
                    "Đang đóng gói",
                    "#7C3AED",
                    "Laptop và phụ kiện trong đơn hàng đang được kiểm tra kỹ thuật và đóng gói cẩn thận tại kho."
            )),
            Map.entry(OrderStatus.SHIPPING, new StatusCopy(
                    "Đang giao hàng",
                    "#0284C7",
                    "Đơn hàng đã được bàn giao cho đơn vị vận chuyển và đang trên đường giao đến bạn."
            )),
            Map.entry(OrderStatus.DELIVERED, new StatusCopy(
                    "Giao hàng thành công",
                    "#16A34A",
                    "Đơn hàng đã được giao thành công. Bạn có thể đánh giá sản phẩm và kiểm tra điểm thưởng Loyalty trong tài khoản."
            )),
            Map.entry(OrderStatus.DELIVERY_FAILED, new StatusCopy(
                    "Giao hàng không thành công",
                    "#EA580C",
                    "Đơn vị vận chuyển chưa thể liên hệ giao hàng thành công. Nhân viên của chúng tôi sẽ liên hệ lại với bạn sớm nhất."
            )),
            Map.entry(OrderStatus.CANCELLED, new StatusCopy(
                    "Đã hủy",
                    "#DC2626",
                    "Đơn hàng đã được hủy. Nếu bạn đã thanh toán trước hoặc dùng mã giảm giá, hệ thống sẽ xử lý hoàn lại theo chính sách."
            )),
            Map.entry(OrderStatus.RETURNED, new StatusCopy(
                    "Đã trả hàng / Hoàn tiền",
                    "#0F766E",
                    "Yêu cầu trả hàng và hoàn tiền của bạn đã được phê duyệt. Số tiền hoàn đã được cập nhật vào ví StoreCredit."
            ))
    );

    private OrderEmailTemplateBuilder() {
    }

    public static EmailContent buildOrderCreatedEmail(String fullName, OrderCreatedEvent event) {
        String orderLabel = formatOrderLabel(event.orderCode(), event.orderId());
        String safeName = safeCustomerName(fullName);
        String paymentLabel = formatPaymentMethod(event.paymentMethod());
        String amountText = formatVnd(event.totalAmount());

        String guidance = event.paymentMethod() == CheckoutPaymentMethod.VNPAY
                ? "Vui lòng hoàn tất thanh toán qua cổng VNPay trong vòng 15 phút để tránh đơn bị hủy tự động."
                : "Đơn hàng của bạn đã được ghi nhận. Chúng tôi sẽ gửi email cập nhật ngay khi trạng thái đơn thay đổi.";

        String subject = "[LaptopStore] Xác nhận đặt hàng " + orderLabel;
        String body = wrapLayout(
                "Xác nhận đặt hàng thành công",
                "#2563EB",
                "<p>Xin chào <strong>" + safeName + "</strong>,</p>"
                        + "<p>Cảm ơn bạn đã tin tưởng đặt mua sản phẩm tại <strong>LaptopStore</strong>.</p>"
                        + "<div style=\"background:#F8FAFC;border:1px solid #E2E8F0;border-radius:8px;padding:16px;margin:16px 0;\">"
                        + "<p style=\"margin:4px 0;\"><strong>Mã đơn hàng:</strong> " + escapeHtml(orderLabel) + "</p>"
                        + "<p style=\"margin:4px 0;\"><strong>Phương thức thanh toán:</strong> " + escapeHtml(paymentLabel) + "</p>"
                        + "<p style=\"margin:4px 0;\"><strong>Tổng thanh toán:</strong> <span style=\"color:#DC2626;font-weight:bold;\">" + escapeHtml(amountText) + "</span></p>"
                        + "</div>"
                        + "<p>" + escapeHtml(guidance) + "</p>"
        );
        return new EmailContent(subject, body);
    }

    public static EmailContent buildOrderStatusChangedEmail(String fullName, OrderStatusChangedEvent event) {
        String orderLabel = formatOrderLabel(event.orderCode(), event.orderId());
        String safeName = safeCustomerName(fullName);
        StatusCopy targetCopy = STATUS_COPY_MAP.getOrDefault(
                event.toStatus(),
                new StatusCopy(event.toStatus().name(), "#334155", "Trạng thái đơn hàng của bạn vừa được cập nhật.")
        );
        String fromLabel = event.fromStatus() != null
                ? STATUS_COPY_MAP.getOrDefault(event.fromStatus(), new StatusCopy(event.fromStatus().name(), "#64748B", "")).label()
                : null;
        String amountText = formatVnd(event.totalAmount());

        StringBuilder details = new StringBuilder();
        details.append("<div style=\"background:#F8FAFC;border:1px solid #E2E8F0;border-radius:8px;padding:16px;margin:16px 0;\">");
        details.append("<p style=\"margin:4px 0;\"><strong>Mã đơn hàng:</strong> ").append(escapeHtml(orderLabel)).append("</p>");
        if (fromLabel != null) {
            details.append("<p style=\"margin:4px 0;\"><strong>Trạng thái trước đó:</strong> ").append(escapeHtml(fromLabel)).append("</p>");
        }
        details.append("<p style=\"margin:4px 0;\"><strong>Trạng thái hiện tại:</strong> ")
                .append("<span style=\"display:inline-block;padding:2px 10px;border-radius:12px;color:#FFFFFF;background:")
                .append(targetCopy.colorHex()).append(";font-weight:bold;\">")
                .append(escapeHtml(targetCopy.label())).append("</span></p>");
        if (event.totalAmount() != null) {
            details.append("<p style=\"margin:4px 0;\"><strong>Tổng giá trị đơn:</strong> ").append(escapeHtml(amountText)).append("</p>");
        }
        if (StringUtils.hasText(event.note())) {
            details.append("<p style=\"margin:4px 0;\"><strong>Ghi chú:</strong> ").append(escapeHtml(event.note().trim())).append("</p>");
        }
        details.append("</div>");

        String subject = "[LaptopStore] Đơn hàng " + orderLabel + " - " + targetCopy.label();
        String body = wrapLayout(
                "Cập nhật trạng thái đơn hàng",
                targetCopy.colorHex(),
                "<p>Xin chào <strong>" + safeName + "</strong>,</p>"
                        + "<p>Đơn hàng <strong>" + escapeHtml(orderLabel) + "</strong> của bạn vừa được cập nhật trạng thái mới:</p>"
                        + details
                        + "<p>" + escapeHtml(targetCopy.guidance()) + "</p>"
        );
        return new EmailContent(subject, body);
    }

    public static EmailContent buildWelcomeEmail(String fullName) {
        String safeName = safeCustomerName(fullName);
        String subject = "[LaptopStore] Chào mừng bạn đến với LaptopStore!";
        String body = wrapLayout(
                "Chào mừng thành viên mới",
                "#16A34A",
                "<p>Xin chào <strong>" + safeName + "</strong>,</p>"
                        + "<p>Tài khoản của bạn tại <strong>LaptopStore</strong> đã được đăng ký thành công.</p>"
                        + "<p>Bạn có thể đăng nhập để khám phá các mẫu laptop mới nhất, lưu địa chỉ giao hàng và tích lũy điểm thưởng Loyalty cho mỗi đơn hàng.</p>"
        );
        return new EmailContent(subject, body);
    }

    private static String wrapLayout(String title, String accentColor, String innerHtml) {
        return "<!DOCTYPE html><html lang=\"vi\"><head><meta charset=\"UTF-8\"></head>"
                + "<body style=\"margin:0;padding:24px;background:#F1F5F9;font-family:Arial,Helvetica,sans-serif;color:#0F172A;\">"
                + "<div style=\"max-width:600px;margin:0 auto;background:#FFFFFF;border-radius:10px;overflow:hidden;border:1px solid #E2E8F0;\">"
                + "<div style=\"background:" + accentColor + ";padding:18px 24px;color:#FFFFFF;\">"
                + "<h2 style=\"margin:0;font-size:18px;\">LaptopStore - " + escapeHtml(title) + "</h2>"
                + "</div>"
                + "<div style=\"padding:24px;line-height:1.6;font-size:14px;\">"
                + innerHtml
                + "<hr style=\"border:none;border-top:1px solid #E2E8F0;margin:20px 0;\"/>"
                + "<p style=\"font-size:12px;color:#64748B;margin:0;\">Email này được gửi tự động từ hệ thống LaptopStore. Vui lòng không trả lời trực tiếp email này.</p>"
                + "</div></div></body></html>";
    }

    private static String formatOrderLabel(String orderCode, Long orderId) {
        if (StringUtils.hasText(orderCode)) {
            return orderCode.trim();
        }
        return orderId != null ? "#" + orderId : "#N/A";
    }

    private static String safeCustomerName(String fullName) {
        return StringUtils.hasText(fullName)
                ? escapeHtml(fullName.trim())
                : "Quý khách";
    }

    private static String escapeHtml(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value, StandardCharsets.UTF_8.name());
    }

    private static String formatPaymentMethod(CheckoutPaymentMethod method) {
        if (method == null) {
            return "Không xác định";
        }
        return switch (method) {
            case COD -> "Thanh toán khi nhận hàng (COD)";
            case VNPAY -> "Thanh toán trực tuyến VNPay";
            case STORE_CREDIT -> "Ví StoreCredit";
        };
    }

    private static String formatVnd(BigDecimal amount) {
        if (amount == null) {
            return "0 ₫";
        }
        NumberFormat formatter = NumberFormat.getNumberInstance(VI_VN);
        formatter.setMaximumFractionDigits(0);
        return formatter.format(amount) + " ₫";
    }

    public record EmailContent(String subject, String htmlBody) {
    }

    private record StatusCopy(String label, String colorHex, String guidance) {
    }
}
