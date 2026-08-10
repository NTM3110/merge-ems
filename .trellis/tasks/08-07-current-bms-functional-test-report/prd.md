# Báo cáo kiểm thử chức năng hiện tại MaxiEMS BMS

## Mục tiêu

Tạo báo cáo kiểm thử tiếng Việt cho đúng phiên bản ứng dụng hiện tại, chỉ bao
gồm chức năng đã có đường chạy thực tế trong UI, API, Edge hoặc appliance.

## Phạm vi

- Thu thập dữ liệu Huasu TA/TC và xử lý snapshot.
- Tính toán SoC, SoH và các giá trị tổng hợp.
- Quản lý string và readiness diagnostics.
- Dashboard, trang chi tiết, biểu đồ và cảnh báo hiện có.
- Xác thực, session, phân quyền, site, email.
- Serial, Ethernet, Wi-Fi, maintenance, reboot và kiosk.
- BMS Modbus/TCP và triển khai appliance.

## Ngoài phạm vi

- Discharge Calibration.
- Asset Management.
- Chức năng mới đề xuất từ quy trình VRLA nhưng chưa có đường chạy hiện tại.
- Bảng database, mã nguồn hoặc REST endpoint không được triển khai trong
  appliance hiện tại.
- Chứng nhận độ chính xác điện hóa của thuật toán SoC/SoH.

## Nguyên tắc báo cáo

- Có mã test case, điều kiện, bước thử, kết quả mong đợi, kết quả thực tế, trạng
  thái và bằng chứng.
- Mã nguồn tồn tại chỉ được ghi `SOURCE-VERIFIED`, không được ghi `PASS`.
- Chỉ ghi `PASS` sau khi test được thực thi trong môi trường đã mô tả.
- Chức năng phụ thuộc thiết bị hoặc cấu hình phải được đánh dấu rõ.
- Không dùng dữ liệu RRD, file sinh tự động hoặc schema-only làm bằng chứng chức
  năng người dùng.
