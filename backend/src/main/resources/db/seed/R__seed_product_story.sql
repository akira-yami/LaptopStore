-- Editorial descriptions for the demo catalog. Preserve text edited separately.
UPDATE products AS product
SET description = story.full_description
FROM (VALUES
    ('Dell Inspiron 14 5430',
     'Thiết kế gọn, màn hình 16:10 dễ chịu cho học tập và làm việc cả ngày.',
     'Một chiếc 14 inch cho ngày làm việc bắt đầu ở bàn họp và kết thúc trên bàn học. Inspiron 5430 dành thêm chiều cao cho trang tài liệu nhờ màn hình 1920 × 1200 tỷ lệ 16:10. Khi đọc hợp đồng, xem bảng tính hoặc sửa mã, bạn có thêm khoảng nhìn theo chiều dọc mà vẫn mang theo một thân máy gọn.

Core i5-1340P và Intel Iris Xe phù hợp với công việc xoay quanh Office, nhiều tab trình duyệt và chỉnh ảnh cơ bản. Bản 16 GB RAM, SSD 512 GB là cấu hình đang bán. Máy nặng 1,54 kg và có pin 54 Wh. Nếu công việc thường xuyên là dựng 3D hoặc chơi game nặng, nên ưu tiên cấu hình có GPU rời.'),
    ('Dell Latitude 5440',
     'Laptop doanh nghiệp bền bỉ, bảo mật tốt và bàn phím gõ thoải mái.',
     'Latitude 5440 hợp với người đem máy từ bàn làm việc sang phòng họp nhiều lần mỗi ngày. Màn hình Full HD 14 inch đủ gọn cho bàn nhỏ, còn trọng lượng 1,39 kg giúp bộ đồ mang theo nhẹ hơn khi di chuyển giữa các địa điểm.

Core i7-1355U cùng Intel Iris Xe phục vụ các buổi họp video, bảng tính và trình duyệt chạy song song. Máy đi cùng Windows 11 Pro và pin 54 Wh. Điểm đáng cân nhắc là màn hình 60 Hz và đồ họa tích hợp, phù hợp hơn với công việc doanh nghiệp hằng ngày so với thiết kế 3D hoặc game tốc độ cao.'),
    ('Dell G15 5530',
     'Hiệu năng mạnh cho game và sáng tạo, tản nhiệt lớn, màn hình 165Hz.',
     'G15 5530 là lựa chọn cho một góc chơi game có thể mang đi khi cần. Core i7-13650HX đi cùng GeForce RTX 4060 8 GB, phù hợp để nhắm tới game Full HD và các ứng dụng sáng tạo tận dụng GPU. Màn hình 15,6 inch 165 Hz đáng chú ý trong các trò chơi có chuyển động nhanh.

Bạn có thể chọn bản 16 GB với SSD 512 GB hoặc bản 32 GB với SSD 1 TB tùy số lượng game, dự án và ứng dụng cần mở cùng lúc. Máy nặng 2,65 kg và có pin 86 Wh. Đây là cấu hình hợp với sử dụng trên bàn thường xuyên hơn là đeo máy theo cả ngày.'),
    ('Dell XPS 15 9530',
     'Vỏ nhôm cao cấp, màn hình OLED 3.5K chuẩn màu cho dựng phim và thiết kế.',
     'XPS 15 9530 đặt phần nhìn lên trước. Màn hình OLED 15,6 inch, độ phân giải 3456 × 2160, cho nhiều không gian để sắp xếp khung xem ảnh, bảng công cụ và timeline trong cùng một cửa sổ. Thân nhôm và trọng lượng 1,86 kg giúp chiếc máy vẫn dễ bố trí ở một góc làm việc nhỏ.

Core i7-13700H kết hợp GeForce RTX 4050 6 GB để xử lý những phần việc có tăng tốc đồ họa, từ chỉnh ảnh đến dựng video. Pin 86 Wh đi cùng tấm nền 60 Hz. Nếu ưu tiên chuyển động nhanh khi chơi game, một máy có màn hình tần số quét cao sẽ phù hợp hơn.'),
    ('Dell Vostro 14 3430',
     'Lựa chọn tiết kiệm cho văn phòng và sinh viên, đủ cổng kết nối.',
     'Vostro 3430 hướng đến những việc cần làm gọn mỗi ngày: viết báo cáo, học trực tuyến, theo dõi bảng tính và quản lý công việc trên web. Màn hình Full HD 14 inch dễ đặt cạnh sổ tay, còn thân máy 1,48 kg tiện mang giữa lớp học, văn phòng và nhà.

Cấu hình Core i5-1335U, Intel Iris Xe, RAM 8 GB và SSD 512 GB phù hợp khi khối lượng công việc ở mức cơ bản. Pin có dung lượng 41 Wh. Nếu thường giữ nhiều ứng dụng nặng mở đồng thời hoặc làm tệp thiết kế lớn, hãy cân nhắc máy có bộ nhớ lớn hơn.'),
    ('HP Pavilion 14',
     'Nhỏ gọn, sạc nhanh, phù hợp mang theo mỗi ngày.',
     'Pavilion 14 hợp với những ngày bạn liên tục chuyển giữa việc học, làm tài liệu và giải trí. Màn hình Full HD 14 inch giữ thân máy ở kích thước dễ mang theo, còn trọng lượng 1,41 kg giúp máy không chiếm quá nhiều phần trong ba lô.

Core i5-1335U và Intel Iris Xe phục vụ duyệt web, họp video và chỉnh sửa hình ảnh nhẹ. Bản bán kèm RAM 16 GB, SSD 512 GB và pin 43 Wh. Đây là lựa chọn thiên về tính linh hoạt, còn nhu cầu chơi game nặng hoặc dựng video phức tạp cần cân nhắc GPU rời.'),
    ('HP ProBook 440 G10',
     'Độ bền chuẩn doanh nghiệp, webcam sắc nét cho họp trực tuyến.',
     'ProBook 440 G10 dành cho môi trường làm việc cần một chiếc máy gọn, có thể theo bạn từ bàn cá nhân sang phòng họp. Màn hình Full HD 14 inch còn đủ chỗ đọc tài liệu, đối chiếu bảng tính hoặc theo dõi nội dung chia sẻ trong cuộc họp.

Core i5-1335U, Intel Iris Xe và Windows 11 Pro phù hợp với bộ ứng dụng văn phòng. Máy nặng 1,38 kg, pin 51 Wh. Khi chọn ProBook, lợi thế là tính cơ động trong công việc thường ngày, còn màn hình 60 Hz và đồ họa tích hợp là những giới hạn nên cân nhắc cho tác vụ hình ảnh nặng.'),
    ('HP Victus 16',
     'Màn hình lớn 144Hz, cấu hình cân bằng cho game thủ mới.',
     'Victus 16 dành phần lớn diện tích cho màn hình 16,1 inch Full HD. Tần số quét 144 Hz phù hợp với game chuyển động nhanh, đồng thời kích thước lớn cũng tiện khi đặt tài liệu tham khảo cạnh cửa sổ làm việc hoặc mở timeline video.

Core i5-13500H và GeForce RTX 4050 6 GB là cấu hình để bắt đầu với game Full HD và công việc sáng tạo có tăng tốc GPU. Máy nặng 2,29 kg và có pin 70 Wh. Nếu thường xuyên di chuyển, hãy tính cả khối lượng bộ sạc khi so với laptop mỏng nhẹ.'),
    ('HP Envy 16',
     'Màn hình OLED 2.8K 120Hz và GPU rời cho người làm sáng tạo.',
     'Envy 16 hợp với người dành nhiều thời gian nhìn vào hình ảnh. Tấm nền OLED 16 inch, 2880 × 1800, giúp bạn dành một phần màn hình cho bản xem trước và vẫn còn chỗ cho các bảng công cụ. Tần số quét 120 Hz làm cuộn trang và chuyển động trên màn hình mượt hơn.

Core i7-13700H phối hợp GeForce RTX 4060 8 GB cho ứng dụng dựng video và đồ họa hỗ trợ tăng tốc GPU. Pin 83 Wh và trọng lượng 2,30 kg là hai dữ kiện nên cân nhắc nếu mang máy đi thường xuyên. Máy hợp với việc ưu tiên màn hình và hiệu năng hơn là đi nhẹ.'),
    ('HP Laptop 15s',
     'Máy cơ bản giá tốt cho học online và tác vụ văn phòng.',
     'HP 15s phù hợp khi nhu cầu xoay quanh bài giảng, tài liệu và công việc trên trình duyệt. Màn hình Full HD 15,6 inch dành nhiều chỗ cho bài viết và cửa sổ học trực tuyến, hữu ích nếu bạn thường làm việc trực tiếp trên máy mà không dùng màn hình rời.

Core i3-1215U và Intel UHD Graphics phục vụ các tác vụ cơ bản. Máy nặng 1,69 kg và có pin 41 Wh. Nếu dự định biên tập video dài, chơi game 3D hoặc chạy nhiều phần mềm chuyên môn cùng lúc, hãy cân nhắc cấu hình cao hơn.'),
    ('Lenovo ThinkPad E14 Gen 5',
     'Bàn phím ThinkPad nổi tiếng, bền bỉ cho công việc chuyên nghiệp.',
     'ThinkPad E14 Gen 5 phù hợp với nhịp làm việc nhiều văn bản, bảng tính và mã nguồn. Màn hình 14 inch 1920 × 1200 tỷ lệ 16:10 dành thêm chiều cao cho những dòng cuối của tài liệu, một khác biệt dễ nhận ra khi làm việc trên màn hình máy suốt ngày.

Core i5-1335U, Intel Iris Xe và Windows 11 Pro là bộ cấu hình hướng tới công việc văn phòng và lập trình thông thường. Máy nặng 1,41 kg, pin 47 Wh. Nếu thường xuyên chạy máy ảo hoặc dự án biên dịch lớn, nên cân nhắc kỹ bộ nhớ của biến thể đang chọn.'),
    ('Lenovo IdeaPad Slim 5 14',
     'Mỏng nhẹ, màn hình OLED rực rỡ, pin dùng trọn ngày.',
     'IdeaPad Slim 5 14 lấy màn hình OLED làm điểm nhấn mà vẫn giữ kích thước gọn cho người di chuyển. Tấm nền 1920 × 1200 cho thêm không gian theo chiều dọc khi đọc tài liệu hoặc viết, đồng thời phù hợp xem ảnh và video sau giờ làm.

Ryzen 7 7730U với đồ họa Radeon tích hợp phù hợp cho việc đa nhiệm hằng ngày và nội dung nhẹ. Máy nặng 1,46 kg, pin 57 Wh. Nếu phần việc chính là dựng 3D hoặc game nặng, một cấu hình GPU rời sẽ phù hợp hơn với mục đích đó.'),
    ('Lenovo LOQ 15',
     'Cấu hình cân bằng cho học lập trình, sáng tạo và chơi game.',
     'Lenovo LOQ 15 dành cho người muốn một máy học lập trình ban ngày và chơi game Full HD buổi tối. Màn hình 15,6 inch 144 Hz hỗ trợ chuyển động mượt khi tốc độ khung hình của trò chơi theo kịp.

Core i5-12450HX và GeForce RTX 4050 6 GB cho phép dùng những ứng dụng có tăng tốc GPU mà vẫn giữ độ phân giải Full HD. Máy nặng 2,38 kg, pin 60 Wh. Nếu ưu tiên làm việc xa ổ điện hoặc mang máy hằng ngày, nên đặt yếu tố trọng lượng lên bàn cân.'),
    ('Lenovo Legion 5 16',
     'Màn hình 2.5K 165Hz, tản nhiệt Legion Coldfront cho hiệu năng ổn định.',
     'Legion 5 16 mở rộng không gian chơi và làm việc với màn hình 2560 × 1600, tần số quét 165 Hz. Phần chiều cao bổ sung thuận tiện khi chuyển từ game sang timeline dựng phim, tài liệu hoặc bảng công cụ nhiều tầng.

Ryzen 7 7840HS đi cùng GeForce RTX 4060 8 GB, phù hợp với game và phần mềm dựng nội dung tận dụng đồ họa rời. Chạy game ở độ phân giải gốc có thể cần điều chỉnh thiết lập tùy tựa game. Máy có pin 80 Wh và nặng 2,40 kg, phù hợp hơn với một góc làm việc cố định.'),
    ('Lenovo Yoga Pro 7',
     'Màn hình 3K 120Hz sắc nét trong thân máy gọn nhẹ.',
     'Yoga Pro 7 dành cho người cần màn hình sắc nét trong một máy dễ mang. Màn hình 14,5 inch 3072 × 1920, 120 Hz tạo thêm chỗ cho bảng công cụ khi chỉnh ảnh hoặc đọc bản vẽ, trong thân máy nặng 1,49 kg.

Ryzen 7 7840HS và Radeon 780M tích hợp có thể phục vụ chỉnh ảnh, thiết kế 2D và các công việc đa nhiệm. Pin có dung lượng 73 Wh. Với cảnh 3D phức tạp, hiệu ứng dựng phim nặng hoặc dự án cần nhiều bộ nhớ đồ họa chuyên dụng, hãy cân nhắc máy có GPU rời.'),
    ('ASUS Vivobook 15 OLED',
     'Màn hình OLED 15.6 inch rộng rãi, bàn phím số tiện lợi.',
     'Vivobook 15 OLED hợp với người thích màn hình lớn để học và làm việc nhưng vẫn muốn chất hình của OLED. Tấm nền Full HD 15,6 inch cho đủ chỗ đặt tài liệu cạnh video, còn bàn phím số thuận tiện khi nhập số liệu thường xuyên.

Core i5-1335U và Intel Iris Xe dành cho tác vụ hằng ngày và chỉnh nội dung nhẹ. Máy có pin 50 Wh, nặng 1,70 kg. Nếu thường chỉnh ảnh ở độ phân giải lớn, hãy cân nhắc liệu màn hình Full HD có đủ không gian cho cách bố trí công cụ của bạn.'),
    ('ASUS Zenbook 14 OLED',
     'Siêu nhẹ 1.2kg, OLED 3K 120Hz và pin 75Wh cho cả ngày dài.',
     'Zenbook 14 OLED hợp với người làm việc trên đường. Thân máy nặng 1,20 kg vẫn có màn hình OLED 14 inch, 2880 × 1800 và 120 Hz, đáng chú ý nếu bạn thường đọc nhiều văn bản hoặc muốn xem ảnh rõ chi tiết trên một máy nhỏ.

Core Ultra 7 155H kết hợp Intel Arc tích hợp cho nhu cầu đa nhiệm và sáng tạo nội dung nhẹ. Pin 75 Wh là dung lượng danh định, thời lượng thực tế còn tùy độ sáng và tác vụ. Nếu cần dựng hình 3D dài giờ, hãy cân nhắc khả năng tản nhiệt và cấu hình GPU theo phần mềm bạn dùng.'),
    ('ASUS TUF Gaming A15',
     'Bền chuẩn quân đội, pin lớn, sẵn sàng cho những trận game dài.',
     'TUF Gaming A15 là lựa chọn cho người chơi ở độ phân giải Full HD muốn màn hình tần số quét cao. Tấm nền 15,6 inch 144 Hz cho chuyển động mượt khi trò chơi đạt tốc độ khung hình phù hợp, đồng thời vẫn đủ rộng cho bài tập và công việc trên bàn.

Ryzen 7 7735HS và GeForce RTX 4050 6 GB phục vụ chơi game và các ứng dụng có tăng tốc GPU. Máy có pin 90 Wh và nặng 2,20 kg. Khi chơi game lâu, hãy dùng nguồn điện và chọn thiết lập đồ họa theo từng tựa game thay vì chỉ nhìn vào thông số pin.'),
    ('ASUS ROG Strix G16',
     'Hiệu năng bứt phá, màn hình 165Hz và hệ thống tản nhiệt tối ưu.',
     'ROG Strix G16 cho người muốn một màn hình gaming 16 inch có thêm chiều cao. Với độ phân giải 1920 × 1200 và tần số quét 165 Hz, bạn có thêm không gian khi mở bản đồ, chỉnh video hoặc đặt nhiều khung công cụ cạnh nhau.

Core i7-13650HX và GeForce RTX 4060 8 GB là cặp linh kiện chính cho game và ứng dụng dựng nội dung. Pin 90 Wh đi cùng thân máy nặng 2,50 kg. Đây là cấu hình đáng cân nhắc khi phần lớn thời gian chơi và làm việc diễn ra trên bàn có ổ cắm gần.'),
    ('ASUS ProArt Studiobook 16',
     'Máy trạm sáng tạo với OLED 3.2K và núm xoay ASUS Dial.',
     'ProArt Studiobook 16 đặt nội dung đang làm vào trung tâm. Tấm nền OLED 16 inch 3200 × 2000, 120 Hz dành chỗ cho bản xem trước, bảng lớp và timeline. Núm ASUS Dial là một điều khiển vật lý đáng xem khi quy trình của bạn có các thao tác chỉnh thông số lặp lại.

Core i7-13700H và GeForce RTX 4060 8 GB hướng đến dựng video, chỉnh ảnh và thiết kế có tăng tốc GPU. Máy nặng 2,40 kg, pin 90 Wh. Với công việc cần màu sắc chuẩn, nên đối chiếu yêu cầu hiệu chuẩn và không gian màu của dự án với cấu hình màn hình cụ thể.'),
    ('Acer Aspire 5 15',
     'Laptop đa dụng giá hợp lý cho gia đình và văn phòng.',
     'Aspire 5 15 phù hợp cho một chiếc máy dùng chung để làm việc, học và giải trí trong nhà. Màn hình Full HD 15,6 inch thuận tiện khi tham khảo tài liệu trong lúc viết bài hoặc theo dõi họp trực tuyến cùng cửa sổ ghi chú.

Core i5-1335U và Intel Iris Xe cân đối cho các tác vụ phổ biến. Máy có pin 50 Wh và trọng lượng 1,76 kg. Nếu tiêu chí quan trọng nhất là mang đi mỗi ngày, hãy so thân máy 15,6 inch với một mẫu 14 inch trước khi chọn.'),
    ('Acer Swift Go 14 OLED',
     'Vỏ nhôm mỏng nhẹ, màn hình OLED 2.8K cho người hay di chuyển.',
     'Swift Go 14 OLED phù hợp khi bạn cần một chiếc máy nhẹ để mang đi mà vẫn coi trọng chất lượng màn hình. Tấm nền OLED 2880 × 1800, 90 Hz giữ chi tiết sắc nét khi xem ảnh, đọc và cuộn tài liệu trên màn hình 14 inch.

Core Ultra 5 125H với Intel Arc tích hợp phục vụ công việc văn phòng, trình duyệt và nội dung nhẹ. Pin 65 Wh đi cùng trọng lượng 1,32 kg. Nếu ứng dụng chuyên môn của bạn yêu cầu GPU rời hoặc lượng bộ nhớ đồ họa riêng, nên đối chiếu yêu cầu đó trước khi chọn.'),
    ('Acer Nitro V 15',
     'Laptop gaming dễ tiếp cận, màn hình 144Hz mượt mà.',
     'Nitro V 15 đưa màn hình Full HD 144 Hz và GPU rời vào một cấu hình dành cho game. Màn hình 15,6 inch đủ rộng cho người hay chuyển qua lại giữa chơi game, học và làm bài trên cùng một máy.

Core i5-13420H bắt cặp với RTX 4050 6 GB. Khi chơi game mới, bạn có thể cân đối mức chi tiết theo tốc độ khung hình muốn đạt. Máy nặng 2,10 kg, pin 57 Wh. Đây là cấu hình phù hợp hơn khi chơi game lúc cắm điện so với ưu tiên thời lượng pin.'),
    ('Acer Predator Helios Neo 16',
     'Cấu hình mạnh, màn hình 16 inch 165Hz cho game thủ chuyên nghiệp.',
     'Predator Helios Neo 16 dành cho người dùng coi trọng hiệu năng trên bàn làm việc. Màn hình 16 inch 1920 × 1200, 165 Hz cho thêm chiều cao so với Full HD thường, thuận tiện cả lúc chơi game lẫn làm việc trên timeline.

Core i7-13700HX đi cùng GeForce RTX 4060 8 GB, phù hợp cho game và phần mềm có tăng tốc GPU. Pin 90 Wh đi cùng trọng lượng 2,60 kg. Nếu thường xuyên đi học hoặc di chuyển, hãy cân nhắc kích thước máy và cả khối lượng phụ kiện trước khi chọn.'),
    ('Acer TravelMate P2',
     'Laptop doanh nghiệp gọn nhẹ, bảo mật vân tay.',
     'TravelMate P2 hợp với những chuyến đi làm cần mang theo máy và tài liệu. Màn hình Full HD 14 inch dễ bố trí ở bàn họp, còn trọng lượng 1,50 kg giúp chủ động mang máy giữa nhiều địa điểm.

Core i5-1335U, Intel Iris Xe và Windows 11 Pro phù hợp với bảng tính, xử lý hồ sơ và làm việc trên trình duyệt. Pin có dung lượng 50 Wh. Nếu dùng phần mềm đồ họa nặng hoặc cần một màn hình lớn để xem nhiều bảng dữ liệu cùng lúc, nên cân nhắc những cấu hình chuyên biệt hơn.'),
    ('MacBook Air 13 M2',
     'Thiết kế mỏng không quạt, pin bền bỉ cho học tập và công việc.',
     'MacBook Air 13 M2 phù hợp với những người viết, học và làm việc cơ động. Thiết kế không quạt giữ máy yên khi vận hành, còn màn hình 13,6 inch 2560 × 1664 cho đủ chỗ để đọc bài, xem hình và chỉnh sửa tài liệu trong thân máy 1,24 kg.

Chip M2 với CPU 8 nhân và GPU 8 nhân phù hợp với tác vụ văn phòng và chỉnh sửa nội dung nhẹ trên macOS. Pin danh định 52,6 Wh. Nếu công việc thường xuyên là dựng 3D, xuất video dài hoặc chạy phần mềm chỉ có trên Windows, hãy đối chiếu yêu cầu công việc trước khi chọn máy.'),
    ('MacBook Air 15 M3',
     'Màn hình 15 inch rộng rãi trong thân máy siêu mỏng.',
     'MacBook Air 15 M3 dành cho người muốn giữ thiết kế Air nhưng cần một màn hình lớn hơn để làm việc. Màn hình 15,3 inch 2880 × 1864 hữu ích khi đặt tài liệu cạnh cửa sổ ghi chú hoặc làm việc với nhiều cột trong bảng tính.

Chip M3 có CPU 8 nhân và GPU 10 nhân. Máy nặng 1,51 kg và dùng pin 66,5 Wh. Đây là lựa chọn có lý khi kích thước màn hình quan trọng hơn mức gọn nhẹ của Air 13 inch, trong khi công việc hằng ngày vẫn phù hợp với thiết kế không quạt.'),
    ('MacBook Pro 14 M3 Pro',
     'Màn hình Liquid Retina XDR 120Hz, hiệu năng chuyên nghiệp.',
     'MacBook Pro 14 M3 Pro dành cho dự án cần hiệu năng cao trong một chiếc máy vẫn dễ mang đi. Màn hình Liquid Retina XDR 14,2 inch, 3024 × 1964 và 120 Hz giúp theo dõi bản xem trước, footage và các bảng công cụ mà không phải ghép thêm màn hình ở mọi chỗ làm.

Bản này dùng M3 Pro với CPU 11 nhân và GPU 14 nhân, nặng 1,61 kg, pin 72,4 Wh. Cấu hình phù hợp với người chỉnh ảnh, dựng video và phát triển phần mềm trên macOS. Khi chọn, hãy tính bộ nhớ theo kích thước dự án và số ứng dụng dự định mở song song.'),
    ('MacBook Pro 16 M3 Pro',
     'Màn hình lớn 16 inch và pin 100Wh cho dự án nặng.',
     'MacBook Pro 16 M3 Pro mở rộng không gian cho các dự án dài. Màn hình 16,2 inch 3456 × 2234, 120 Hz giúp theo dõi timeline, bản xem trước và công cụ song song, đặc biệt hữu ích nếu bạn thường làm việc trực tiếp trên màn hình máy.

M3 Pro với CPU 12 nhân và GPU 18 nhân hướng tới dựng phim, chỉnh ảnh và công việc phát triển phần mềm trên macOS. Pin có dung lượng 100 Wh và thân máy nặng 2,14 kg. So với bản 14 inch, đây là lựa chọn dành cho người chấp nhận mang thêm trọng lượng để có màn hình làm việc rộng hơn.'),
    ('MacBook Air 13 M3',
     'Chip M3 mạnh mẽ, nhẹ 1.24kg, sẵn sàng cho mọi hành trình.',
     'MacBook Air 13 M3 dành cho người muốn một máy macOS gọn, dễ mang theo mà vẫn có màn hình sắc nét để làm việc hằng ngày. Màn hình 13,6 inch 2560 × 1664 thích hợp cho tài liệu, thiết kế nhẹ và xem video trong thân máy nặng 1,24 kg.

Chip M3 với CPU 8 nhân và GPU 8 nhân dùng thiết kế không quạt, phù hợp với nhịp làm việc nhiều ứng dụng nhẹ thay phiên nhau. Máy có pin 52,6 Wh. Nếu thường chạy những tác vụ nặng liên tục hoặc cần màn hình rộng hơn, hãy so theo nhu cầu thực tế với Air 15 inch hoặc MacBook Pro.')
) AS story(product_name, initial_description, full_description)
WHERE product.name = story.product_name
  AND product.description = story.initial_description;
