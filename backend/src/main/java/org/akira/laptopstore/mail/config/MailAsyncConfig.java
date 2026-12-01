package org.akira.laptopstore.mail.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Cấu hình ThreadPool bất đồng bộ riêng cho tác vụ gửi Email.
 * - Tại sao thay đổi: Gửi email SMTP qua mạng mất từ 500ms - 3000ms. Nếu gửi đồng bộ trong
 *   luồng HTTP request hoặc trong Transaction DB, khách hàng phải chờ lâu và giữ khóa kết nối DB.
 * - Giữ theo cách cũ thì ảnh hưởng xấu gì: Tăng độ trễ API đặt hàng/cập nhật trạng thái,
 *   dễ gây timeout hoặc cạn kiệt connection pool khi SMTP phản hồi chậm.
 * - Xử lý theo cách mới được lợi gì: Tách I/O mạng sang pool riêng chạy sau khi DB đã commit,
 *   API phản hồi tức thì và bảo toàn tuyệt đối tính toàn vẹn dữ liệu đơn hàng.
 */
@Configuration
@EnableAsync
public class MailAsyncConfig {

    @Bean(name = "mailTaskExecutor")
    public Executor mailTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(5);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("mail-async-");
        executor.initialize();
        return executor;
    }
}
