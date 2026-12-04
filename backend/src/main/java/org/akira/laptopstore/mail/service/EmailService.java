package org.akira.laptopstore.mail.service;

import org.akira.laptopstore.mail.dto.EmailRequest;

/**
 * Dịch vụ gửi email qua nhà cung cấp được cấu hình.
 */
public interface EmailService {

    /**
     * Gửi email theo thông tin đóng gói trong EmailRequest.
     *
     * @param request Thông tin yêu cầu gửi email (to, subject, content, isHtml).
     * @return true nếu nhà cung cấp chấp nhận email, false nếu gửi thất bại.
     */
    boolean sendEmail(EmailRequest request);

    /**
     * Phương thức tiện ích gửi email văn bản thuần túy (Plain Text).
     *
     * @param to Địa chỉ người nhận (nếu null/rỗng sẽ fallback về địa chỉ mặc định).
     * @param subject Tiêu đề thư.
     * @param content Nội dung văn bản.
     * @return true nếu thành công; false nếu thất bại.
     */
    boolean sendSimpleEmail(String to, String subject, String content);

    /**
     * Phương thức tiện ích gửi email định dạng HTML.
     *
     * @param to Địa chỉ người nhận (nếu null/rỗng sẽ fallback về địa chỉ mặc định).
     * @param subject Tiêu đề thư.
     * @param htmlContent Nội dung mã HTML.
     * @return true nếu thành công; false nếu thất bại.
     */
    boolean sendHtmlEmail(String to, String subject, String htmlContent);
}
